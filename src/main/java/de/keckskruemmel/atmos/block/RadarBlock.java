package de.keckskruemmel.atmos.block;

import com.mojang.serialization.MapCodec;
import de.keckskruemmel.atmos.sim.WeatherManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class RadarBlock extends Block {
	public static final MapCodec<RadarBlock> CODEC = simpleCodec(RadarBlock::new);
	public static final int DEFAULT_SCALE = 16;

	public RadarBlock(Properties props) {
		super(props);
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel server && player instanceof ServerPlayer sp) {
			if (server.dimension() != Level.OVERWORLD) {
				return InteractionResult.FAIL;
			}
			ServerPlayNetworking.send(sp, WeatherManager.radar(server, pos, DEFAULT_SCALE, true, true));
		}
		return InteractionResult.SUCCESS;
	}
}
