package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.net.CloudPayload;
import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class WeatherManager {
	static final double KMH_TO_BPT = 0.35 / 50;
	static final int SYNC_RANGE = 800, CLOUD_SYNC = 100;
	static final int RADAR_SIZE = 128;
	static final double[] EF_WEIGHTS = {40, 30, 15, 9, 4, 2};
	static final double[] MAX_RESISTANCE = {0.5, 1.0, 3.0, 3.0, 6.0, 6.0};
	static final double[] BREAK_CHANCE = {0.15, 0.25, 0.4, 0.6, 0.55, 0.8};

	private WeatherManager() {
	}

	public static void tick(MinecraftServer server) {
		Config.tick(server);
		ServerLevel level = server.overworld();
		WeatherState st = WeatherState.get(level);
		Season.serverThread = server.getRunningThread();
		Season.serverYear = Season.year(st, level.getDayTime());
		List<ServerPlayer> players = level.players();
		if (players.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		RandomSource rnd = level.random;
		if (!st.on(Setting.OVERWORLD_WEATHER)) {
			vanilla(st, level, players, now, rnd);
			return;
		}
		st.anchor(players);
		if (!st.started || now % 100 == 0) {
			seed(st, players, now, rnd);
		}
		Snapshot snap = st.now(now);
		move(st, snap);
		if (now % 100 == 0) {
			spawn(st, level, players, snap, now, rnd);
		}
		for (Tornado t : st.tornados) {
			tornadoEffects(st, level, t, now, rnd);
		}
		lightning(st, level, players, rnd);
		HailEffects.tick(st, level, players, snap, now, rnd);
		Storms.tick(st, level, now, rnd);
		BlizzardEffects.tick(st, level, players, snap, rnd);
		HurricaneEffects.tick(st, level, players, snap, now, rnd);
		StormSurge.tick(st, level, players, snap, rnd);
		if (st.on(Setting.REPAIR) && now % 2 == 0) {
			repair(st, level, now);
		}
		if (now % 10 == 0) {
			sync(st, level, players, snap);
		}
		if (now % 200 == 0) {
			level.setWeatherParameters(12000, 0, false, false);
		}
		if (now % 100 == 0) {
			st.setDirty();
		}
	}

	/** Overworld weather is switched off: hand the sky back to Minecraft and tidy up what storms left behind. */
	private static void vanilla(WeatherState st, ServerLevel level, List<ServerPlayer> players, long now, RandomSource rnd) {
		if (st.started) {
			st.started = false;
			level.setWeatherParameters(0, 0, false, false);
		}
		clear(st);
		st.quietUntil = 0;
		st.current = null;
		Snapshot empty = st.now(now);
		StormSurge.tick(st, level, players, empty, rnd);
		BlizzardEffects.tick(st, level, players, empty, rnd);
		if (st.on(Setting.REPAIR) && now % 2 == 0) {
			repair(st, level, now);
		}
		if (now % 10 == 0) {
			WeatherSyncPayload off = new WeatherSyncPayload(WeatherSyncPayload.OFF, 0, 0, 0, 0, 0, List.of(), -1);
			players.forEach(p -> ServerPlayNetworking.send(p, off));
		}
	}

	private static void seed(WeatherState st, List<ServerPlayer> players, long now, RandomSource rnd) {
		for (ServerPlayer p : players) {
			if (now < st.quietUntil || count(st, p.getX(), p.getZ(), 8000, null) > 0) {
				continue;
			}
			spawnLow(st, p.getX() - 1600, p.getZ() - 300, 22, rnd);
			PressureSystem high = spawnHigh(st, p.getX() + 2200, p.getZ() + 900, rnd);
			high.age = high.life / 4;
		}
		if (!st.started) {
			st.started = true;
			st.nextLow = now + 16000 + rnd.nextInt(16000);
			st.nextHigh = now + 24000 + rnd.nextInt(20000);
		}
	}

	private static int count(WeatherState st, double x, double z, double r, Boolean low) {
		int n = 0;
		for (PressureSystem p : st.systems) {
			if ((low == null || p.low == low) && Math.hypot(p.x - x, p.z - z) < r) {
				n++;
			}
		}
		return n;
	}

	public static PressureSystem spawnLow(WeatherState st, double x, double z, double strength, RandomSource rnd) {
		PressureSystem p = new PressureSystem();
		p.id = st.id();
		p.low = true;
		p.x = x;
		p.z = z;
		p.vx = 0.25 + 0.15 * rnd.nextDouble();
		p.vz = (rnd.nextDouble() - 0.5) * 0.1;
		p.strength = strength;
		p.radius = 1200 + 800 * rnd.nextDouble();
		p.life = 26000 + rnd.nextInt(14000);
		p.age = p.life / 6;
		p.warm = 0.35;
		p.cold = 1.95;
		st.systems.add(p);
		return p;
	}

	public static PressureSystem spawnHigh(WeatherState st, double x, double z, RandomSource rnd) {
		PressureSystem p = new PressureSystem();
		p.id = st.id();
		p.low = false;
		p.x = x;
		p.z = z;
		p.vx = 0.15 + 0.1 * rnd.nextDouble();
		p.vz = (rnd.nextDouble() - 0.5) * 0.06;
		p.strength = 8 + 12 * rnd.nextDouble();
		p.radius = 1800 + 800 * rnd.nextDouble();
		p.life = 30000 + rnd.nextInt(20000);
		st.systems.add(p);
		return p;
	}

	public static StormCell spawnCell(WeatherState st, Snapshot snap, double x, double z, boolean supercell, RandomSource rnd) {
		StormCell c = new StormCell();
		c.id = st.id();
		c.x = x;
		c.z = z;
		c.supercell = supercell;
		c.peak = supercell ? 0.85 + 0.25 * rnd.nextDouble() : 0.5 + 0.35 * rnd.nextDouble();
		c.radius = supercell ? 110 + 60 * rnd.nextDouble() : 60 + 50 * rnd.nextDouble();
		c.life = supercell ? 9000 + rnd.nextInt(6000) : 4000 + rnd.nextInt(4000);
		double[] w = snap.wind(x, z);
		c.vx = w[0] * KMH_TO_BPT;
		c.vz = w[1] * KMH_TO_BPT;
		st.cells.add(c);
		return c;
	}

	public static Tornado spawnTornado(WeatherState st, StormCell c, int ef, RandomSource rnd) {
		Tornado t = new Tornado();
		t.id = st.id();
		t.cellId = c.id;
		double m = Math.atan2(c.vz, c.vx);
		t.x = c.x + c.radius * 0.55 * Math.cos(m + 2.4);
		t.z = c.z + c.radius * 0.55 * Math.sin(m + 2.4);
		t.vx = c.vx;
		t.vz = c.vz;
		t.ef = Math.max(0, Math.min(5, ef));
		t.life = 1800 + ef * 500L + rnd.nextInt(2400);
		c.tornadoChecked = true;
		c.age = Math.max(c.age, (long) (c.life * 0.3));
		c.life = Math.max(c.life, c.age + t.life + 600);
		st.tornados.add(t);
		return t;
	}

	public static int randomEf(RandomSource rnd) {
		double sum = 0;
		for (double w : EF_WEIGHTS) {
			sum += w;
		}
		double r = rnd.nextDouble() * sum;
		for (int i = 0; i < EF_WEIGHTS.length; i++) {
			r -= EF_WEIGHTS[i];
			if (r <= 0) {
				return i;
			}
		}
		return 0;
	}

	private static void move(WeatherState st, Snapshot snap) {
		st.systems.removeIf(p -> {
			p.step();
			return p.age >= p.life || st.far(p.x, p.z, 8000);
		});
		st.cells.removeIf(c -> {
			double[] w = snap.wind(c.x, c.z);
			c.vx = c.vx * 0.995 + w[0] * KMH_TO_BPT * 0.005;
			c.vz = c.vz * 0.995 + w[1] * KMH_TO_BPT * 0.005;
			c.x += c.vx;
			c.z += c.vz;
			c.age++;
			return c.age >= c.life || st.far(c.x, c.z, 6000);
		});
		st.tornados.removeIf(t -> {
			StormCell c = st.cell(t.cellId);
			double wob = Math.sin(t.age * 0.02 + t.id) * 0.12;
			if (c != null) {
				double m = Math.atan2(c.vz, c.vx);
				double tx = c.x + c.radius * 0.55 * Math.cos(m + 2.4), tz = c.z + c.radius * 0.55 * Math.sin(m + 2.4);
				t.vx = c.vx + (tx - t.x) * 0.01 - Math.sin(m) * wob;
				t.vz = c.vz + (tz - t.z) * 0.01 + Math.cos(m) * wob;
			} else if (t.life > t.age + 200) {
				t.life = t.age + 200;
			}
			t.x += t.vx;
			t.z += t.vz;
			t.age++;
			return t.age >= t.life;
		});
	}

	private static Biome biome(ServerLevel level, double x, double z) {
		return level.getBiome(BlockPos.containing(x, level.getSeaLevel(), z)).value();
	}

	private static void spawn(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, long now, RandomSource rnd) {
		ServerPlayer at = players.get(rnd.nextInt(players.size()));
		double ax = at.getX(), az = at.getZ();
		int cap = 14 * st.regions;
		if (now >= st.nextLow && count(st, ax, az, 6000, true) < 3) {
			spawnLow(st, ax - 3200, az + (rnd.nextDouble() - 0.5) * 4000, 14 + 22 * rnd.nextDouble(), rnd).age = 0;
			st.nextLow = now + (14000 + rnd.nextInt(20000)) / st.regions;
		}
		if (now >= st.nextHigh && count(st, ax, az, 6000, false) < 2) {
			spawnHigh(st, ax - 3000, az + (rnd.nextDouble() - 0.5) * 4000, rnd);
			st.nextHigh = now + (20000 + rnd.nextInt(25000)) / st.regions;
		}
		for (int i = 0; i < snap.systems.size() && st.cells.size() < cap; i++) {
			PressureSystem p = snap.systems.get(i);
			if (!p.low || p.envelope() < 0.4) {
				continue;
			}
			for (Front f : snap.fronts.get(i)) {
				if (f.type() != Front.COLD || rnd.nextDouble() > 0.35 * p.s() * p.envelope()) {
					continue;
				}
				int k = 1 + rnd.nextInt(6);
				double x = f.xs()[k] + 70 * Math.cos(p.warm), z = f.zs()[k] + 70 * Math.sin(p.warm);
				Biome b = biome(level, x, z);
				double instability = Math.max(0, Math.min(1, (Season.temperature(b) - 0.3) / 0.6));
				if (b.hasPrecipitation() && rnd.nextDouble() < instability) {
					spawnCell(st, snap, x, z, rnd.nextDouble() < 0.12 + 0.25 * p.s(), rnd);
				}
			}
		}
		long time = level.getDayTime() % 24000;
		double summer = Math.max(0, Season.warmth(snap.year));
		if (time > 4000 && time < 11000 && st.cells.size() < cap && rnd.nextDouble() < 0.05 * (snap.year < 0 ? 1 : 0.4 + 1.2 * summer)) {
			double a = rnd.nextDouble() * Math.PI * 2, d = 500 + rnd.nextDouble() * 700;
			double x = ax + Math.cos(a) * d, z = az + Math.sin(a) * d;
			Biome b = biome(level, x, z);
			if (b.hasPrecipitation() && Season.temperature(b) > 0.75 && snap.pressure(x, z) < 1018) {
				spawnCell(st, snap, x, z, rnd.nextDouble() < 0.05, rnd);
			}
		}
		for (StormCell c : List.copyOf(st.cells)) {
			if (c.supercell && !c.tornadoChecked && c.mature() && c.intensity() > 0.6) {
				c.tornadoChecked = true;
				if (rnd.nextDouble() < 0.4 && st.on(Setting.TORNADOS)) {
					spawnTornado(st, c, randomEf(rnd), rnd);
				}
			}
		}
	}

	private static void tornadoEffects(WeatherState st, ServerLevel level, Tornado t, long now, RandomSource rnd) {
		int bx = (int) Math.floor(t.x), bz = (int) Math.floor(t.z);
		if (!level.hasChunkAt(new BlockPos(bx, level.getSeaLevel(), bz))) {
			return;
		}
		int ef = t.currentEf();
		double r = t.width();
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
		pull(level, t, r, ground, ef, now);
		if (!st.on(Setting.DESTRUCTION)) {
			return;
		}
		int budget = 6 + ef * 10;
		for (int i = 0; i < budget; i++) {
			double a = rnd.nextDouble() * Math.PI * 2, d = r * Math.sqrt(rnd.nextDouble());
			int x = (int) Math.floor(t.x + Math.cos(a) * d), z = (int) Math.floor(t.z + Math.sin(a) * d);
			BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
			if (!level.hasChunkAt(top)) {
				continue;
			}
			double core = 1 - d / r;
			tryBreak(st, level, top, ef, core, a, now, rnd);
			if (ef >= 3 && rnd.nextDouble() < 0.3) {
				tryBreak(st, level, top.below(), ef, core * 0.7, a, now, rnd);
			}
		}
	}

	private static void pull(ServerLevel level, Tornado t, double r, int ground, int ef, long now) {
		double reach = r * 3;
		AABB box = new AABB(t.x - reach, ground - 8, t.z - reach, t.x + reach, ground + 90, t.z + reach);
		double f0 = 0.5 + ef * 0.3;
		for (Entity e : level.getEntities((Entity) null, box, e -> !e.isSpectator() && !(e instanceof Player p && p.isCreative()))) {
			double dx = e.getX() - t.x, dz = e.getZ() - t.z, d = Math.sqrt(dx * dx + dz * dz) + 0.1;
			if (d > reach) {
				continue;
			}
			double f = f0 * (1 - d / reach);
			double ax = -dx / d * f * 0.06 + dz / d * f * 0.1;
			double az = -dz / d * f * 0.06 - dx / d * f * 0.1;
			double ay = d < r ? f * 0.11 : f * 0.025;
			if (e.getY() > ground + 30 + ef * 12) {
				ay = 0;
			}
			Vec3 v = e.getDeltaMovement().add(ax, ay, az);
			if (v.length() > 2.2) {
				v = v.normalize().scale(2.2);
			}
			e.setDeltaMovement(v);
			e.hurtMarked = true;
			if (e instanceof LivingEntity && d < r * 0.6 && now % 20 == 0) {
				e.hurtServer(level, level.damageSources().generic(), 1 + ef);
			}
		}
	}

	private static void tryBreak(WeatherState st, ServerLevel level, BlockPos pos, int ef, double core, double angle, long now, RandomSource rnd) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) {
			return;
		}
		double chance;
		if (state.canBeReplaced()) {
			chance = 0.9;
		} else if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)) {
			chance = ef >= 4 ? 0.1 * core : 0;
		} else {
			double res = state.getBlock().getExplosionResistance();
			if (res > MAX_RESISTANCE[ef]) {
				return;
			}
			chance = BREAK_CHANCE[ef] * (0.3 + 0.7 * core) * (res > 3 ? 0.35 : 1);
		}
		if (rnd.nextDouble() >= chance) {
			return;
		}
		if (rnd.nextDouble() < 0.3) {
			level.levelEvent(2001, pos, Block.getId(state));
		}
		if (st.on(Setting.REPAIR)) {
			takeForRepair(st, level, pos, state, now);
		} else if (rnd.nextDouble() < 0.3 && state.isCollisionShapeFullBlock(level, pos)) {
			FallingBlockEntity debris = FallingBlockEntity.fall(level, pos, state);
			debris.setDeltaMovement(-Math.sin(angle) * 0.8, 0.6 + rnd.nextDouble() * 0.5, Math.cos(angle) * 0.8);
			debris.hurtMarked = true;
		} else {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	public static void takeForRepair(WeatherState st, ServerLevel level, BlockPos pos, BlockState state, long now) {
		int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), quiet);
		List<BlockPos> removed = new ArrayList<>(List.of(pos));
		List<BlockState> states = new ArrayList<>(List.of(state));
		for (int i = 0; i < removed.size() && removed.size() < 64; i++) {
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
				BlockPos n = removed.get(i).relative(d);
				BlockState ns = level.getBlockState(n);
				if (ns.isAir() || removed.contains(n) || ns.canSurvive(level, n)) {
					continue;
				}
				if (ns.hasBlockEntity()) {
					for (int j = removed.size() - 1; j >= 0; j--) {
						level.setBlock(removed.get(j), states.get(j), quiet);
					}
					return;
				}
				level.setBlock(n, Blocks.AIR.defaultBlockState(), quiet);
				removed.add(n);
				states.add(ns);
			}
		}
		for (int i = 0; i < removed.size(); i++) {
			st.remember(removed.get(i), states.get(i), now);
		}
		for (BlockPos p : removed) {
			Blocks.AIR.defaultBlockState().updateNeighbourShapes(level, p, Block.UPDATE_ALL);
			level.updateNeighborsAt(p, Blocks.AIR);
		}
	}

	private static void lightning(WeatherState st, ServerLevel level, List<ServerPlayer> players, RandomSource rnd) {
		for (StormCell c : st.cells) {
			double in = c.intensity();
			if (in < 0.55 || rnd.nextDouble() > 0.004 * in) {
				continue;
			}
			boolean near = false;
			for (ServerPlayer p : players) {
				double dx = p.getX() - c.x, dz = p.getZ() - c.z, reach = c.radius * 3;
				near |= dx * dx + dz * dz < reach * reach;
			}
			if (!near) {
				continue;
			}
			int x = (int) Math.floor(c.x + rnd.nextGaussian() * c.radius * 0.6), z = (int) Math.floor(c.z + rnd.nextGaussian() * c.radius * 0.6);
			BlockPos pos = new BlockPos(x, level.getSeaLevel(), z);
			if (!level.hasChunkAt(pos)) {
				continue;
			}
			LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
			if (bolt != null) {
				bolt.snapTo(Vec3.atBottomCenterOf(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z)));
				level.addFreshEntity(bolt);
			}
		}
	}

	private static void repair(WeatherState st, ServerLevel level, long now) {
		int restored = 0;
		for (int tries = 0; tries < 40 && restored < 12 && !st.repairs.isEmpty(); tries++) {
			WeatherState.Repair r = st.repairs.peekFirst();
			if (r.time() > now - 1200 || tornadoNear(st, r.pos(), 150)) {
				return;
			}
			st.repairs.pollFirst();
			if (!level.hasChunkAt(r.pos())) {
				st.repairs.addLast(r);
				continue;
			}
			BlockState here = level.getBlockState(r.pos());
			if (here.isAir() || here.canBeReplaced()) {
				level.setBlock(r.pos(), r.state(), Block.UPDATE_ALL);
				restored++;
			}
		}
	}

	private static boolean tornadoNear(WeatherState st, BlockPos pos, double range) {
		for (Tornado t : st.tornados) {
			double dx = t.x - pos.getX(), dz = t.z - pos.getZ();
			if (dx * dx + dz * dz < range * range) {
				return true;
			}
		}
		return false;
	}

	private static void sync(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap) {
		for (ServerPlayer p : players) {
			double x = p.getX(), z = p.getZ();
			double[] w = snap.wind(x, z);
			double g = snap.gust(x, z);
			List<WeatherSyncPayload.TornadoInfo> near = new ArrayList<>();
			for (Tornado t : st.tornados) {
				double dx = t.x - x, dz = t.z - z;
				if (dx * dx + dz * dz < SYNC_RANGE * SYNC_RANGE) {
					near.add(new WeatherSyncPayload.TornadoInfo(t.id, t.x, t.z, (float) t.vx, (float) t.vz, (float) t.width(), t.currentEf()));
				}
			}
			double len = Math.sqrt(w[0] * w[0] + w[1] * w[1]) + 0.01;
			ServerPlayNetworking.send(p, new WeatherSyncPayload((float) snap.precip(x, z), (float) snap.thunder(x, z),
					(float) (w[0] + w[0] / len * g), (float) (w[1] + w[1] / len * g), st.on(Setting.HAIL) ? (float) snap.hail(x, z) : 0,
					(float) FogModel.density(st, level, snap, p), near, Season.serverYear));
			if (level.getGameTime() % CLOUD_SYNC == 0) {
				ServerPlayNetworking.send(p, clouds(snap, x, z));
			}
			if (level.getGameTime() % 20 == 0) {
				ServerPlayNetworking.send(p, Storms.payload(st, x, z));
			}
		}
	}

	public static CloudPayload clouds(Snapshot snap, double x, double z) {
		int n = CloudPayload.SIZE, cell = CloudPayload.CELL;
		int x0 = Math.floorDiv((int) Math.floor(x), cell) - n / 2, z0 = Math.floorDiv((int) Math.floor(z), cell) - n / 2;
		byte[] deck = new byte[n * n], heaps = new byte[n * n];
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				double[] c = snap.clouds((x0 + i + 0.5) * cell, (z0 + j + 0.5) * cell);
				deck[j * n + i] = (byte) Math.round(c[0] * 255);
				heaps[j * n + i] = (byte) Math.round(c[1] * 255);
			}
		}
		List<CloudPayload.Storm> storms = new ArrayList<>();
		double reach = n * cell * 0.75;
		for (StormCell c : snap.cells) {
			double dx = c.x - x, dz = c.z - z;
			if (c.intensity() > 0.05 && dx * dx + dz * dz < reach * reach) {
				storms.add(new CloudPayload.Storm(c.id, (float) c.x, (float) c.z, (float) c.vx, (float) c.vz, (float) c.radius,
						(float) c.intensity(), c.supercell));
			}
		}
		return new CloudPayload(x0, z0, deck, heaps, storms);
	}

	public static boolean rainingAt(ServerLevel level, BlockPos pos, boolean vanilla) {
		if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
			return vanilla;
		}
		WeatherState st = WeatherState.get(level);
		if (!st.on(Setting.OVERWORLD_WEATHER)) {
			return vanilla;
		}
		return st.started && st.now(level.getGameTime()).precip(pos.getX() + 0.5, pos.getZ() + 0.5) >= 0.06;
	}

	/** Hurricane force winds are here or less than a minute away. The eye is no all-clear. */
	static boolean hurricaneAlarm(WeatherState st, double x, double z) {
		if (!st.on(Setting.HURRICANES)) {
			return false;
		}
		for (Hurricane h : st.hurricanes) {
			for (int dt = 0; dt <= 1200; dt += 200) {
				if (h.wind * h.envelope(Math.hypot(h.x + h.vx * dt - x, h.z + h.vz * dt - z)) >= Hurricane.CATEGORY[0]) {
					return true;
				}
			}
		}
		return false;
	}

	public static boolean alarm(ServerLevel level, BlockPos pos, double range) {
		if (hurricaneAlarm(WeatherState.get(level), pos.getX(), pos.getZ())) {
			return true;
		}
		for (Tornado t : WeatherState.get(level).tornados) {
			for (int dt = 0; dt <= 1200; dt += 100) {
				double dx = t.x + t.vx * dt - pos.getX(), dz = t.z + t.vz * dt - pos.getZ(), r = range + t.width();
				if (dx * dx + dz * dz < r * r) {
					return true;
				}
			}
		}
		return false;
	}

	public static RadarPayload radar(ServerLevel level, BlockPos pos, int scale, boolean open, boolean map) {
		WeatherState st = WeatherState.get(level);
		long now = level.getGameTime();
		Snapshot snap = st.snapshot(now, 0);
		int n = RADAR_SIZE, half = n / 2;
		byte[] precip = new byte[n * n], flags = new byte[n * n];
		boolean[] snowBlock = new boolean[(n / 4) * (n / 4)];
		for (int by = 0; by < n / 4; by++) {
			for (int bx = 0; bx < n / 4; bx++) {
				double x = pos.getX() + ((bx * 4 + 2) - half) * scale, z = pos.getZ() + ((by * 4 + 2) - half) * scale;
				snowBlock[by * (n / 4) + bx] = Season.temperature(biome(level, x, z)) < Season.SNOW_BELOW;
			}
		}
		for (int py = 0; py < n; py++) {
			for (int px = 0; px < n; px++) {
				double x = pos.getX() + (px - half + 0.5) * scale, z = pos.getZ() + (py - half + 0.5) * scale;
				double v = snap.precip(x, z);
				int i = py * n + px;
				precip[i] = (byte) Math.max(0, Math.min(255, (int) (v * 210)));
				int f = snowBlock[(py / 4) * (n / 4) + px / 4] || snap.blizzard(x, z) > 0.3 ? RadarPayload.FLAG_SNOW : 0;
				if (v > 0.6 && st.on(Setting.HAIL) && snap.hail(x, z) > 1.5) {
					f |= RadarPayload.FLAG_HAIL;
				}
				flags[i] = (byte) f;
			}
		}
		List<RadarPayload.FrontLine> fronts = new ArrayList<>();
		for (List<Front> list : snap.fronts) {
			for (Front f : list) {
				int[] xs = new int[f.xs().length], zs = new int[f.zs().length];
				for (int i = 0; i < xs.length; i++) {
					xs[i] = (int) f.xs()[i];
					zs[i] = (int) f.zs()[i];
				}
				fronts.add(new RadarPayload.FrontLine(f.type(), xs, zs));
			}
		}
		List<RadarPayload.Marker> markers = new ArrayList<>();
		for (PressureSystem p : snap.systems) {
			int hpa = (int) Math.round(1013 + (p.low ? -1 : 1) * p.strength * p.envelope());
			markers.add(new RadarPayload.Marker(p.low ? RadarPayload.LOW : RadarPayload.HIGH, (int) p.x, (int) p.z,
					(float) (p.vx * 1200), (float) (p.vz * 1200), Component.translatable(p.low ? "atmos.radar.low" : "atmos.radar.high", hpa)));
		}
		for (StormCell c : snap.cells) {
			if (c.supercell && c.intensity() > 0.4) {
				markers.add(new RadarPayload.Marker(RadarPayload.SUPERCELL, (int) c.x, (int) c.z, (float) (c.vx * 1200), (float) (c.vz * 1200), Component.translatable("atmos.radar.supercell")));
			}
		}
		Storms.markers(snap, markers);
		for (Tornado t : st.tornados) {
			markers.add(new RadarPayload.Marker(RadarPayload.TORNADO, (int) t.x, (int) t.z, (float) (t.vx * 1200), (float) (t.vz * 1200), Component.literal("EF" + t.currentEf())));
		}
		byte[] terrain = map ? terrain(level, pos, scale * 2, n / 2) : new byte[0];
		return new RadarPayload(open, pos, pos.getX(), pos.getZ(), scale, n, precip, flags, terrain, fronts, markers, panel(st, level, snap, pos, now, scale * n));
	}

	private static byte[] terrain(ServerLevel level, BlockPos pos, int step, int n) {
		byte[] t = new byte[n * n];
		int qy = net.minecraft.core.QuartPos.fromBlock(level.getSeaLevel());
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				double x = pos.getX() + (i - n / 2 + 0.5) * step, z = pos.getZ() + (j - n / 2 + 0.5) * step;
				var b = level.getUncachedNoiseBiome(net.minecraft.core.QuartPos.fromBlock((int) Math.floor(x)), qy,
						net.minecraft.core.QuartPos.fromBlock((int) Math.floor(z)));
				t[j * n + i] = (byte) terrainClass(b);
			}
		}
		return t;
	}

	private static int terrainClass(net.minecraft.core.Holder<Biome> b) {
		if (b.is(BiomeTags.IS_DEEP_OCEAN)) {
			return RadarPayload.TERRAIN_DEEP;
		}
		if (b.is(BiomeTags.IS_OCEAN)) {
			return RadarPayload.TERRAIN_OCEAN;
		}
		if (b.is(BiomeTags.IS_RIVER)) {
			return RadarPayload.TERRAIN_RIVER;
		}
		if (b.is(BiomeTags.IS_BEACH)) {
			return RadarPayload.TERRAIN_BEACH;
		}
		if (b.is(BiomeTags.IS_JUNGLE)) {
			return RadarPayload.TERRAIN_JUNGLE;
		}
		if (b.is(net.minecraft.world.level.biome.Biomes.SWAMP) || b.is(net.minecraft.world.level.biome.Biomes.MANGROVE_SWAMP)) {
			return RadarPayload.TERRAIN_SWAMP;
		}
		if (b.is(BiomeTags.IS_BADLANDS) || !b.value().hasPrecipitation()) {
			return RadarPayload.TERRAIN_DRY;
		}
		if (b.value().getBaseTemperature() < Season.SNOW_BELOW) {
			return RadarPayload.TERRAIN_SNOW;
		}
		if (b.is(BiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_HILL)) {
			return RadarPayload.TERRAIN_MOUNTAIN;
		}
		if (b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA)) {
			return RadarPayload.TERRAIN_FOREST;
		}
		return RadarPayload.TERRAIN_LAND;
	}

	private static List<RadarPayload.Line> panel(WeatherState st, ServerLevel level, Snapshot snap, BlockPos pos, long now, int span) {
		List<RadarPayload.Line> lines = new ArrayList<>();
		double x = pos.getX(), z = pos.getZ();
		Biome b = biome(level, x, z);
		boolean snow = Season.temperature(b) < Season.SNOW_BELOW;
		double[] w = snap.wind(x, z);
		double speed = Math.sqrt(w[0] * w[0] + w[1] * w[1]) + snap.gust(x, z);
		int white = 0xFFE8E8E8, grey = 0xFFA0A8B8, red = 0xFFFF5050, orange = 0xFFFFA040;
		if (snap.year >= 0) {
			int days = Season.DAYS[st.get(Setting.SEASON_LENGTH)];
			lines.add(new RadarPayload.Line(white, Component.translatable("atmos.radar.season",
					Component.translatable("atmos.season." + Season.NAMES[Season.of(snap.year)]), Season.day(snap.year, days), days)));
		}
		lines.add(new RadarPayload.Line(white, Component.translatable("atmos.radar.temperature", String.format("%.0f", Season.temperature(b) * 25 + snap.tempOffset(x, z)))));
		lines.add(new RadarPayload.Line(white, Component.translatable("atmos.radar.pressure", String.format("%.0f", snap.pressure(x, z)))));
		lines.add(new RadarPayload.Line(white, Component.translatable("atmos.radar.wind", compass(-w[0], -w[1]), String.format("%.0f", speed))));
		lines.add(new RadarPayload.Line(white, Component.translatable("atmos.radar.now", describe(snap.precip(x, z), snow, snap.thunder(x, z)))));
		lines.add(new RadarPayload.Line(0, Component.empty()));
		boolean warned = Storms.warnings(snap, x, z, span, lines);
		for (Tornado t : st.tornados) {
			double dx = t.x - x, dz = t.z - z, d = Math.sqrt(dx * dx + dz * dz);
			if (d > span) {
				continue;
			}
			warned = true;
			Component eta = Component.empty();
			double closing = -(dx * t.vx + dz * t.vz) / Math.max(1, d);
			if (closing > 0.02) {
				eta = Component.translatable("atmos.radar.eta", String.format("%.0f", (d - t.width()) / closing / 20));
			}
			lines.add(new RadarPayload.Line(red, Component.translatable("atmos.radar.tornado_warning",
					t.currentEf(), String.format("%.0f", d), compass(dx, dz), compass(t.vx, t.vz), eta)));
		}
		for (StormCell c : snap.cells) {
			double dx = c.x - x, dz = c.z - z, d = Math.sqrt(dx * dx + dz * dz);
			if (c.supercell && c.intensity() > 0.4 && d < span) {
				warned = true;
				lines.add(new RadarPayload.Line(orange, Component.translatable("atmos.radar.supercell_warning", String.format("%.0f", d), compass(dx, dz))));
			}
		}
		if (!warned) {
			lines.add(new RadarPayload.Line(grey, Component.translatable("atmos.radar.no_warnings")));
		}
		lines.add(new RadarPayload.Line(0, Component.empty()));
		lines.add(new RadarPayload.Line(white, Component.translatable("atmos.radar.forecast")));
		for (int min : new int[]{1, 3, 5, 10, 20}) {
			Snapshot f = st.snapshot(now, min * 1200);
			lines.add(new RadarPayload.Line(grey, Component.translatable("atmos.radar.forecast_line", min, describe(f.precip(x, z), snow, f.thunder(x, z)))));
		}
		return lines;
	}

	public static String compassKey(double east, double south) {
		String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
		double deg = Math.toDegrees(Math.atan2(east, -south));
		return names[(int) Math.floorMod(Math.round(deg / 45), 8)];
	}

	public static Component compass(double east, double south) {
		return Component.translatable("atmos.compass." + compassKey(east, south));
	}

	public static Component describe(double p, boolean snow, double thunder) {
		return Component.translatable("atmos.weather." + describeKey(p, snow, thunder));
	}

	private static String describeKey(double p, boolean snow, double thunder) {
		if (p < 0.06) {
			return "dry";
		}
		if (snow) {
			return p < 0.3 ? "snow_light" : p < 0.6 ? "snow" : "snow_heavy";
		}
		if (thunder > 0.4) {
			return p > 0.75 ? "thunder_severe" : "thunder";
		}
		return p < 0.25 ? "rain_light" : p < 0.5 ? "rain" : p < 0.75 ? "rain_heavy" : "rain_extreme";
	}

	public static void clear(WeatherState st) {
		st.systems.clear();
		st.cells.clear();
		st.tornados.clear();
		st.hurricanes.clear();
		st.blizzards.clear();
		st.quietUntil = st.currentTime + 24000;
		st.setDirty();
	}
}
