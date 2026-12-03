package de.keckskruemmel.atmos.block;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.world.ShelterAlarm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SirenBlock extends Block implements EntityBlock {
	public enum Kind implements StringRepresentable {
		GERMAN("german", () -> Atmos.SIREN_DE_ALERT, () -> Atmos.SIREN_DE_ALL_CLEAR, 1570, 8f, () -> Atmos.SIREN_HEAD, 12f),
		US("us", () -> Atmos.SIREN_US_SOUND, () -> null, 1460, 10f, () -> Atmos.SIREN_US_HEAD, 0.75f),
		PNEUMATIC("pneumatic", () -> Atmos.SIREN_PNEUMATIC_ALERT, () -> Atmos.SIREN_DE_ALL_CLEAR, 1210, 9f, () -> Atmos.SIREN_PNEUMATIC_HEAD, 1.5f);

		public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
		private final String name;
		public final Supplier<SoundEvent> alert;
		final Supplier<SoundEvent> allClear;
		final int period;
		public final float volume;
		public final Supplier<Block> head;
		public final float spin;

		Kind(String name, Supplier<SoundEvent> alert, Supplier<SoundEvent> allClear, int period, float volume, Supplier<Block> head, float spin) {
			this.name = name;
			this.alert = alert;
			this.allClear = allClear;
			this.period = period;
			this.volume = volume;
			this.head = head;
			this.spin = spin;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	public static final MapCodec<SirenBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Kind.CODEC.fieldOf("kind").forGetter(b -> b.kind), propertiesCodec()).apply(i, SirenBlock::new));
	public static final BooleanProperty ACTIVE = BlockStateProperties.POWERED;
	static final int RANGE = 300, CHECK = 20;
	private static final Map<BlockPos, Long> TEST = new HashMap<>();
	private static final Set<BlockPos> QUIET = new HashSet<>();

	private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);

	public final Kind kind;

	public SirenBlock(Kind kind, Properties props) {
		super(props);
		this.kind = kind;
		registerDefaultState(stateDefinition.any().setValue(ACTIVE, false));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SirenBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() && type == Atmos.SIREN_ENTITY ? (l, p, s, be) -> SirenBlockEntity.clientTick.accept((SirenBlockEntity) be) : null;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ACTIVE);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		if (!old.is(this)) {
			level.scheduleTick(pos, this, CHECK);
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		long now = level.getGameTime();
		Long test = TEST.get(pos);
		if (test != null && test < now) {
			TEST.remove(pos);
			test = null;
		}
		boolean alarm = test != null || level.dimension() == Level.OVERWORLD && WeatherManager.alarm(level, pos, RANGE);
		boolean was = state.getValue(ACTIVE);
		if (alarm != was) {
			level.setBlock(pos, state.setValue(ACTIVE, alarm), Block.UPDATE_ALL);
			SoundEvent clear = kind.allClear.get();
			if (alarm) {
				stop(level, pos, clear);
			} else if (!QUIET.remove(pos) && clear != null) {
				level.playSound(null, pos, clear, SoundSource.BLOCKS, kind.volume, 1f);
			}
		}
		QUIET.remove(pos);
		ShelterAlarm.siren(level, pos, alarm);
		level.scheduleTick(pos, this, CHECK);
	}

	private void stop(ServerLevel level, BlockPos pos, SoundEvent sound) {
		if (sound == null) {
			return;
		}
		double range = kind.volume * 16;
		var packet = new ClientboundStopSoundPacket(sound.location(), SoundSource.BLOCKS);
		for (ServerPlayer p : level.players()) {
			if (p.blockPosition().distSqr(pos) < range * range) {
				p.connection.send(packet);
			}
		}
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(state, level, pos, moved);
		TEST.remove(pos);
		QUIET.remove(pos);
		ShelterAlarm.siren(level, pos, false);
		stop(level, pos, kind.allClear.get());
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel server) {
			if (TEST.remove(pos) != null) {
				QUIET.add(pos.immutable());
				player.displayClientMessage(Component.translatable("atmos.siren.test_off"), true);
			} else {
				TEST.put(pos.immutable(), server.getGameTime() + kind.period);
				player.displayClientMessage(Component.translatable("atmos.siren.test_on"), true);
			}
			level.scheduleTick(pos, this, 1);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected boolean isSignalSource(BlockState state) {
		return true;
	}

	@Override
	protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
		return state.getValue(ACTIVE) ? 15 : 0;
	}
}
