package de.keckskruemmel.atmos.sim;

import java.util.List;

import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.block.HailBlock;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

public final class HailEffects {
	public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Atmos.id("hail"));
	static final int STRIKES = 24;
	static final int RADIUS = 32;
	static final int HURT_INTERVAL = 20;
	static final double HURT_CHANCE = 0.6;
	static final float HELMET_FACTOR = 0.3f;
	static final double PILE_CHANCE = 0.35;

	private HailEffects() {
	}

	public static void tick(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, long now, RandomSource rnd) {
		int mode = st.get(Setting.HAIL);
		if (mode == 0 || snap.cells.isEmpty()) {
			return;
		}
		for (ServerPlayer p : players) {
			if (!near(snap, p.getX(), p.getZ())) {
				continue;
			}
			for (int i = 0; i < STRIKES; i++) {
				int x = (int) Math.floor(p.getX() + (rnd.nextDouble() * 2 - 1) * RADIUS), z = (int) Math.floor(p.getZ() + (rnd.nextDouble() * 2 - 1) * RADIUS);
				double size = snap.hail(x + 0.5, z + 0.5);
				if (size > 0) {
					strike(st, level, x, z, size, mode, now, rnd);
				}
			}
			if (mode >= 2 && now % HURT_INTERVAL == 0) {
				hurt(level, p, snap, rnd);
			}
		}
	}

	private static boolean near(Snapshot snap, double x, double z) {
		for (StormCell c : snap.cells) {
			double dx = x - c.x, dz = z - c.z, r = c.radius + RADIUS;
			if (c.intensity() >= 0.45 && dx * dx + dz * dz < r * r) {
				return true;
			}
		}
		return false;
	}

	public static void strike(WeatherState st, ServerLevel level, int x, int z, double size, int mode, long now, RandomSource rnd) {
		if (!level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
			return;
		}
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		if (top < level.getMinY()) {
			return;
		}
		BlockPos pos = new BlockPos(x, top, z);
		BlockState state = level.getBlockState(pos);
		if (mode >= 2 && breakChance(state, size) > rnd.nextDouble()) {
			shatter(st, level, pos, state, now);
		} else if (rnd.nextDouble() < PILE_CHANCE) {
			pile(level, pos, state, rnd);
		}
	}

	static double breakChance(BlockState state, double size) {
		if (state.is(BlockTags.LEAVES)) {
			return 0.04 * Math.max(0, size - 0.5);
		}
		if (state.is(BlockTags.FLOWERS) || state.is(BlockTags.CROPS)) {
			return 0.12 * size;
		}
		if (state.is(ConventionalBlockTags.GLASS_BLOCKS)) {
			return 0.1 * Math.max(0, size - 1.5);
		}
		if (state.is(ConventionalBlockTags.GLASS_PANES)) {
			return 0.15 * Math.max(0, size - 1.0);
		}
		return 0;
	}

	private static void shatter(WeatherState st, ServerLevel level, BlockPos pos, BlockState state, long now) {
		level.levelEvent(2001, pos, Block.getId(state));
		if (st.on(Setting.REPAIR)) {
			if (state.hasProperty(DoublePlantBlock.HALF)) {
				boolean upper = state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
				BlockPos other = upper ? pos.below() : pos.above();
				BlockState otherState = level.getBlockState(other);
				st.remember(upper ? other : pos, upper ? otherState : state, now);
				st.remember(upper ? pos : other, upper ? state : otherState, now);
			} else {
				WeatherManager.takeForRepair(st, level, pos, state, now);
				return;
			}
		}
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	private static void pile(ServerLevel level, BlockPos pos, BlockState state, RandomSource rnd) {
		if (state.is(Atmos.HAIL)) {
			if (state.getValue(HailBlock.LAYERS) < 2 && rnd.nextDouble() < 0.3) {
				level.setBlock(pos, state.setValue(HailBlock.LAYERS, 2), Block.UPDATE_ALL);
			}
			return;
		}
		BlockPos target = state.canBeReplaced() && state.getFluidState().isEmpty() ? pos : pos.above();
		BlockState hail = Atmos.HAIL.defaultBlockState();
		BlockState there = level.getBlockState(target);
		if ((there.isAir() || there.canBeReplaced() && there.getFluidState().isEmpty()) && hail.canSurvive(level, target)) {
			level.setBlock(target, hail, Block.UPDATE_ALL);
		}
	}

	public static float damage(double size, boolean helmet) {
		float dmg = size < 1 ? 0 : (float) Math.min(6, 0.7 * size);
		return helmet ? dmg * HELMET_FACTOR : dmg;
	}

	private static boolean exposed(ServerLevel level, double x, double eyeY, double z) {
		return level.canSeeSky(BlockPos.containing(x, eyeY, z));
	}

	private static void hurt(ServerLevel level, ServerPlayer p, Snapshot snap, RandomSource rnd) {
		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE));
		double size = snap.hail(p.getX(), p.getZ());
		if (size >= 1 && !p.isSpectator() && exposed(level, p.getX(), p.getEyeY(), p.getZ()) && rnd.nextDouble() < HURT_CHANCE) {
			ItemStack helmet = p.getItemBySlot(EquipmentSlot.HEAD);
			if (!helmet.isEmpty()) {
				helmet.hurtAndBreak(Math.max(1, (int) Math.ceil(size / 2)), p, EquipmentSlot.HEAD);
			}
			p.hurtServer(level, source, damage(size, !p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()));
		}
		int hit = 0;
		for (Animal a : level.getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(RADIUS))) {
			double s = snap.hail(a.getX(), a.getZ());
			if (hit < 16 && s >= 1 && exposed(level, a.getX(), a.getEyeY(), a.getZ()) && rnd.nextDouble() < HURT_CHANCE) {
				a.hurtServer(level, source, damage(s, false));
				hit++;
			}
		}
	}
}
