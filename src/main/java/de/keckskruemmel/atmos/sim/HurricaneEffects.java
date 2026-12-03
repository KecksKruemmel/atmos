package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class HurricaneEffects {
	static final int SAMPLES = 8, RADIUS = 48, TREE_GAP = 20, MAX_TREE = 200;
	static final double DAMAGE_WIND = 100, DAMAGE_RANGE = 150;
	private static long lastTree;

	private HurricaneEffects() {
	}

	static boolean near(Snapshot snap, double x, double z, double range) {
		for (Hurricane h : snap.hurricanes) {
			if (Math.hypot(h.x - x, h.z - z) < range) {
				return true;
			}
		}
		return false;
	}

	public static void tick(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, long now, RandomSource rnd) {
		if (!st.on(Setting.DESTRUCTION) || snap.hurricanes.isEmpty()) {
			return;
		}
		for (ServerPlayer p : players) {
			if (!near(snap, p.getX(), p.getZ(), Hurricane.RADIUS * 0.6 + RADIUS)) {
				continue;
			}
			for (int i = 0; i < SAMPLES; i++) {
				int x = (int) Math.floor(p.getX() + (rnd.nextDouble() * 2 - 1) * RADIUS), z = (int) Math.floor(p.getZ() + (rnd.nextDouble() * 2 - 1) * RADIUS);
				double[] w = snap.hurricaneWind(x + 0.5, z + 0.5);
				double speed = Math.hypot(w[0], w[1]);
				if (speed < DAMAGE_WIND || !level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
					continue;
				}
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
				BlockPos pos = new BlockPos(x, top - (rnd.nextInt(3) == 0 ? rnd.nextInt(6) : 0), z);
				if (pos.getY() < top && !level.getBlockState(pos.offset(-(int) Math.round(w[0] / speed), 0, -(int) Math.round(w[1] / speed))).isAir()) {
					continue;
				}
				hit(st, level, pos, speed, w[0] / speed, w[1] / speed, now, rnd);
			}
		}
	}

	static double chance(BlockState s, double speed) {
		double f = Math.max(0, Math.min(1, (speed - DAMAGE_WIND) / DAMAGE_RANGE));
		if (s.is(BlockTags.LEAVES)) {
			return 0.35 * f;
		}
		if (s.is(ConventionalBlockTags.GLASS_PANES)) {
			return 0.3 * f;
		}
		if (s.is(ConventionalBlockTags.GLASS_BLOCKS)) {
			return speed >= Hurricane.CATEGORY[1] ? 0.2 * f : 0;
		}
		if (s.canBeReplaced() && !s.is(Blocks.SNOW) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.CROPS)) {
			return 0.5 * f;
		}
		if (speed >= Hurricane.CATEGORY[3] && (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS) || s.is(Blocks.HAY_BLOCK))) {
			return 0.08 * f;
		}
		return 0;
	}

	private static void hit(WeatherState st, ServerLevel level, BlockPos pos, double speed, double ux, double uz, long now, RandomSource rnd) {
		BlockState s = level.getBlockState(pos);
		if (s.isAir() || !s.getFluidState().isEmpty() || s.hasBlockEntity() || s.getDestroySpeed(level, pos) < 0 || s.hasProperty(DoublePlantBlock.HALF)) {
			return;
		}
		if (s.is(BlockTags.LOGS)) {
			double f = Math.max(0, Math.min(1, (speed - DAMAGE_WIND) / DAMAGE_RANGE));
			if (speed >= Hurricane.CATEGORY[2] && now - lastTree >= TREE_GAP && rnd.nextDouble() < 0.2 * f) {
				fell(st, level, pos, ux, uz, now, rnd);
			}
			return;
		}
		if (rnd.nextDouble() < chance(s, speed)) {
			if (rnd.nextDouble() < 0.3) {
				level.levelEvent(2001, pos, Block.getId(s));
			}
			if (st.on(Setting.REPAIR)) {
				WeatherManager.takeForRepair(st, level, pos, s, now);
			} else {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}

	private static void fell(WeatherState st, ServerLevel level, BlockPos hit, double ux, double uz, long now, RandomSource rnd) {
		BlockPos base = hit;
		while (level.getBlockState(base.below()).is(BlockTags.LOGS) && hit.getY() - base.getY() < 24) {
			base = base.below();
		}
		if (!level.getBlockState(base.below()).is(BlockTags.DIRT)) {
			return;
		}
		List<BlockPos> parts = new ArrayList<>();
		BlockPos top = base;
		for (BlockPos p = base.above(); level.getBlockState(p).is(BlockTags.LOGS) && parts.size() < 24; p = p.above()) {
			parts.add(p);
			top = p;
		}
		int leaves = 0;
		for (BlockPos p : BlockPos.betweenClosed(base.offset(-3, 1, -3), top.offset(3, 3, 3))) {
			BlockState s = level.getBlockState(p);
			if (parts.size() < MAX_TREE && s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT)) {
				parts.add(p.immutable());
				leaves++;
			}
		}
		if (leaves < 4) {
			return;
		}
		lastTree = now;
		level.levelEvent(2001, top, Block.getId(level.getBlockState(top)));
		boolean repair = st.on(Setting.REPAIR);
		for (BlockPos p : parts) {
			BlockState s = level.getBlockState(p);
			if (repair) {
				st.remember(p, s, now);
				level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			} else if (s.is(BlockTags.LOGS)) {
				FallingBlockEntity log = FallingBlockEntity.fall(level, p, s);
				double up = (p.getY() - base.getY()) * 0.08;
				log.setDeltaMovement(ux * (0.3 + up), 0.1, uz * (0.3 + up));
				log.hurtMarked = true;
			} else {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
	}
}
