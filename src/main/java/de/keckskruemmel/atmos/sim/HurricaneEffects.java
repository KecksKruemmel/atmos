package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class HurricaneEffects {
	static final int SAMPLES = 8, RADIUS = 48, TREE_GAP = 20, MAX_TREE = 200;
	static final double DAMAGE_WIND = 100, DAMAGE_RANGE = 150;
	static final int WARN_EVERY = 20, WARN_RANGE = 1200, TORNADO_EVERY = 100;
	static final double BOLT_CHANCE = 0.005, BOLT_RAIN = 0.45, TORNADO_CHANCE = 0.04;
	static final int COMING = 1, WALL = 2, EYE = 4, OVER = 8;
	private static long lastTree;

	private record Seen(long storm, UUID player) {
	}

	private static final Map<Seen, Integer> TOLD = new HashMap<>();

	private HurricaneEffects() {
	}

	public static void clear() {
		TOLD.clear();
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
		if (snap.hurricanes.isEmpty()) {
			TOLD.clear();
			return;
		}
		if (now % WARN_EVERY == 0) {
			TOLD.keySet().removeIf(s -> snap.hurricanes.stream().noneMatch(h -> h.id == s.storm()));
			players.forEach(p -> snap.hurricanes.forEach(h -> report(h, p)));
		}
		HurricaneWind.tick(st, level, players, snap, now);
		lightning(level, players, snap, rnd);
		if (now % TORNADO_EVERY == 0 && st.on(Setting.TORNADOS)) {
			tornado(st, level, players, snap, rnd);
		}
		if (!st.on(Setting.DESTRUCTION)) {
			return;
		}
		for (ServerPlayer p : players) {
			if (!near(snap, p.getX(), p.getZ(), Hurricane.RADIUS * 0.6 + RADIUS)) {
				continue;
			}
			for (int i = 0; i < SAMPLES; i++) {
				int x = (int) Math.floor(p.getX() + (rnd.nextDouble() * 2 - 1) * RADIUS), z = (int) Math.floor(p.getZ() + (rnd.nextDouble() * 2 - 1) * RADIUS);
				double[] w = snap.hurricaneWind(x + 0.5, z + 0.5);
				double calm = Math.hypot(w[0], w[1]), speed = calm * HurricaneWind.gust(x, z, now);
				if (speed < DAMAGE_WIND || !level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
					continue;
				}
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
				BlockPos pos = new BlockPos(x, top - (rnd.nextInt(3) == 0 ? rnd.nextInt(6) : 0), z);
				if (pos.getY() < top && !level.getBlockState(pos.offset(-(int) Math.round(w[0] / calm), 0, -(int) Math.round(w[1] / calm))).isAir()) {
					continue;
				}
				hit(st, level, pos, speed, w[0] / calm, w[1] / calm, now, rnd);
			}
		}
	}

	/** Tells a player once per storm that it is coming, that the eyewall is here, about the eye and when it is over. */
	public static Component news(Hurricane h, double x, double z, int told, int[] next) {
		double dx = h.x - x, dz = h.z - z, d = Math.hypot(dx, dz), eta = h.arrival(x, z);
		next[0] = told;
		if (h.presence() < 0.3) {
			return null;
		}
		if ((told & EYE) == 0 && d < h.eye * 0.7 && h.category() > 0) {
			next[0] |= EYE | WALL | COMING;
			double left = h.eyeLeft(x, z);
			return left < 0 ? Component.translatable("atmos.hurricane.eye") : Component.translatable("atmos.hurricane.eye_left", String.format("%.0f", left / 20));
		}
		if ((told & WALL) == 0 && h.wind * h.profile(d) >= Hurricane.CATEGORY[0]) {
			next[0] |= WALL | COMING;
			return Component.translatable("atmos.hurricane.wall", Storms.name(h), String.format("%.0f", h.wind));
		}
		if ((told & (WALL | OVER)) == WALL && d > h.rmw() && h.wind * h.envelope(d) < HurricaneWind.FROM) {
			next[0] |= OVER;
			return Component.translatable("atmos.hurricane.over");
		}
		if (told == 0 && (d < Hurricane.RADIUS * 0.7 || eta >= 0 && d < WARN_RANGE)) {
			next[0] |= COMING;
			String far = String.format("%.0f", d);
			return eta < 0 ? Component.translatable("atmos.hurricane.passing", Storms.name(h), far, WeatherManager.compass(dx, dz))
					: Component.translatable("atmos.hurricane.coming", Storms.name(h), far, WeatherManager.compass(dx, dz), Storms.minutes(eta));
		}
		return null;
	}

	private static void report(Hurricane h, ServerPlayer p) {
		Seen key = new Seen(h.id, p.getUUID());
		int[] next = new int[1];
		Component msg = news(h, p.getX(), p.getZ(), TOLD.getOrDefault(key, 0), next);
		if (msg != null) {
			TOLD.put(key, next[0]);
			p.displayClientMessage(msg.copy().withStyle(next[0] >= EYE ? ChatFormatting.AQUA : next[0] >= WALL ? ChatFormatting.RED : ChatFormatting.GOLD), false);
		}
	}

	private static void lightning(ServerLevel level, List<ServerPlayer> players, Snapshot snap, RandomSource rnd) {
		for (ServerPlayer p : players) {
			if (rnd.nextDouble() > BOLT_CHANCE || !near(snap, p.getX(), p.getZ(), Hurricane.RADIUS)) {
				continue;
			}
			double a = rnd.nextDouble() * Math.PI * 2, d = 30 + rnd.nextDouble() * 110;
			int x = (int) Math.floor(p.getX() + Math.cos(a) * d), z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
			double rain = 0;
			for (Hurricane h : snap.hurricanes) {
				rain = Math.max(rain, h.precip(x, z, snap.time));
			}
			if (rain < BOLT_RAIN || !level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
				continue;
			}
			LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
			if (bolt != null) {
				bolt.snapTo(Vec3.atBottomCenterOf(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z)));
				level.addFreshEntity(bolt);
			}
		}
	}

	/** Short, weak tornadoes in the rain bands, like the ones real hurricanes bring ashore. */
	private static void tornado(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, RandomSource rnd) {
		for (Hurricane h : snap.hurricanes) {
			if (h.category() < 1 || rnd.nextDouble() > TORNADO_CHANCE) {
				continue;
			}
			double r = h.rmw() * (2.6 + 1.6 * rnd.nextDouble()), a = h.bandAngle(rnd.nextInt(2), r, snap.time);
			double x = h.x + Math.cos(a) * r, z = h.z + Math.sin(a) * r;
			if (players.stream().noneMatch(p -> Math.hypot(p.getX() - x, p.getZ() - z) < 500)
					|| st.tornados.stream().anyMatch(t -> Math.hypot(t.x - h.x, t.z - h.z) < Hurricane.RADIUS)) {
				continue;
			}
			spawnTornado(st, snap, x, z, rnd);
		}
	}

	public static Tornado spawnTornado(WeatherState st, Snapshot snap, double x, double z, RandomSource rnd) {
		StormCell c = WeatherManager.spawnCell(st, snap, x, z, true, rnd);
		c.radius = 55;
		c.peak = 0.65;
		c.life = 2400;
		Tornado t = WeatherManager.spawnTornado(st, c, rnd.nextInt(2), rnd);
		t.life = 900 + rnd.nextInt(700);
		c.life = Math.max(2400, c.age + t.life + 600);
		return t;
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
		if (speed >= Hurricane.CATEGORY[3] && (s.is(BlockTags.WOODEN_STAIRS) || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_TRAPDOORS) || s.is(BlockTags.WOODEN_FENCES))) {
			return 0.06 * f;
		}
		if (speed >= Hurricane.CATEGORY[4] && s.is(BlockTags.PLANKS)) {
			return 0.04 * f;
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
			} else if (s.is(BlockTags.PLANKS) && rnd.nextDouble() < 0.4) {
				FallingBlockEntity debris = FallingBlockEntity.fall(level, pos, s);
				debris.setDeltaMovement(ux * 0.9, 0.35 + rnd.nextDouble() * 0.3, uz * 0.9);
				debris.hurtMarked = true;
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
