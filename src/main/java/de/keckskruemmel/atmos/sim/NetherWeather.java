package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.net.NetherPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

public final class NetherWeather {
	public static final int ASH = 0, EMBERS = 1, CRIMSON_SPORES = 2, WARPED_SPORES = 3, SOUL = 4;
	public static final String[] NAMES = {"ash", "embers", "crimson_spores", "warped_spores", "soul"};
	static final int MAX_NEAR = 2;
	static final double NEAR = 700;

	public static final class Storm {
		public int type;
		public double x, z, vx, vz, radius, peak;
		public long age, life;

		public double at(double px, double pz) {
			double t = (double) age / life;
			double env = Math.min(1, Math.min(t * 5, (1 - t) * 3));
			double dx = px - x, dz = pz - z;
			return Math.max(0, peak * env * Math.exp(-(dx * dx + dz * dz) / (radius * radius)));
		}
	}

	public static final List<Storm> STORMS = new ArrayList<>();

	private NetherWeather() {
	}

	public static void clear() {
		STORMS.clear();
	}

	public static void stopping(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		if (nether != null) {
			NetherEffects.burnOut(nether, true);
		}
	}

	public static void tick(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		if (nether == null) {
			return;
		}
		if (nether.getGameTime() % 20 == 0) {
			NetherEffects.burnOut(nether, false);
		}
		List<ServerPlayer> players = nether.players();
		WeatherState st = WeatherState.get(server.overworld());
		int mode = st.get(Setting.NETHER_WEATHER);
		if (mode == 0) {
			STORMS.clear();
			if (nether.getGameTime() % 10 == 0) {
				players.forEach(p -> ServerPlayNetworking.send(p, new NetherPayload(-1, 0)));
			}
			return;
		}
		if (players.isEmpty()) {
			return;
		}
		long now = nether.getGameTime();
		RandomSource rnd = nether.random;
		STORMS.removeIf(s -> {
			s.x += s.vx;
			s.z += s.vz;
			s.age++;
			return s.age >= s.life || players.stream().allMatch(p -> Math.hypot(p.getX() - s.x, p.getZ() - s.z) > 2000);
		});
		if (now % 200 == 0) {
			ServerPlayer p = players.get(rnd.nextInt(players.size()));
			long near = STORMS.stream().filter(s -> Math.hypot(p.getX() - s.x, p.getZ() - s.z) < NEAR).count();
			if (near < MAX_NEAR && rnd.nextDouble() < 0.04) {
				double a = rnd.nextDouble() * Math.PI * 2, d = 100 + rnd.nextDouble() * 300;
				double x = p.getX() + Math.cos(a) * d, z = p.getZ() + Math.sin(a) * d;
				spawn(type(nether.getBiome(BlockPos.containing(x, p.getY(), z))), x, z, rnd);
			}
		}
		for (ServerPlayer p : players) {
			int[] type = new int[1];
			double strength = strongest(p.getX(), p.getZ(), type);
			if (now % 10 == 0) {
				ServerPlayNetworking.send(p, new NetherPayload(strength > 0.02 ? type[0] : -1, (float) strength));
			}
			if (mode == 2 && strength > 0.3 && now % 20 == 0 && !p.isCreative() && !p.isSpectator() && !roofed(nether, BlockPos.containing(p.getX(), p.getEyeY(), p.getZ()))) {
				harm(nether, p, type[0], strength, rnd);
			}
			if (mode == 2 && strength > 0.3 && !p.isSpectator()) {
				if (type[0] == EMBERS && now % 40 == 0) {
					NetherEffects.spreadFire(nether, p.blockPosition(), rnd);
				} else if ((type[0] == CRIMSON_SPORES || type[0] == WARPED_SPORES) && now % 10 == 0) {
					NetherEffects.grow(nether, p.blockPosition(), rnd);
				}
			}
		}
	}

	public static Storm spawn(int type, double x, double z, RandomSource rnd) {
		Storm s = new Storm();
		s.type = type;
		s.x = x;
		s.z = z;
		double a = rnd.nextDouble() * Math.PI * 2, v = 0.02 + rnd.nextDouble() * 0.04;
		s.vx = Math.cos(a) * v;
		s.vz = Math.sin(a) * v;
		s.radius = 160 + rnd.nextDouble() * 220;
		s.peak = 0.6 + 0.4 * rnd.nextDouble();
		s.life = 4000 + rnd.nextInt(6000);
		STORMS.add(s);
		return s;
	}

	public static int type(Holder<Biome> biome) {
		if (biome.is(Biomes.BASALT_DELTAS)) {
			return ASH;
		}
		if (biome.is(Biomes.SOUL_SAND_VALLEY)) {
			return SOUL;
		}
		if (biome.is(Biomes.CRIMSON_FOREST)) {
			return CRIMSON_SPORES;
		}
		if (biome.is(Biomes.WARPED_FOREST)) {
			return WARPED_SPORES;
		}
		return EMBERS;
	}

	public static double strongest(double x, double z, int[] type) {
		double best = 0;
		for (Storm s : STORMS) {
			double v = s.at(x, z);
			if (v > best) {
				best = v;
				type[0] = s.type;
			}
		}
		return best;
	}

	static boolean roofed(ServerLevel level, BlockPos head) {
		for (int i = 1; i <= 6; i++) {
			if (level.getBlockState(head.above(i)).isCollisionShapeFullBlock(level, head.above(i))) {
				return true;
			}
		}
		return false;
	}

	private static void harm(ServerLevel level, ServerPlayer p, int type, double strength, RandomSource rnd) {
		boolean helmet = !p.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
		switch (type) {
			case ASH -> p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0, true, false));
			case EMBERS -> {
				if (!p.fireImmune() && rnd.nextDouble() < 0.2 * strength) {
					p.igniteForSeconds(2);
				}
			}
			case CRIMSON_SPORES -> {
				if (!helmet && rnd.nextDouble() < 0.2 * strength) {
					p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, true, false));
				}
			}
			case WARPED_SPORES -> {
				if (!helmet && rnd.nextDouble() < 0.12 * strength) {
					p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, true, false));
				}
			}
			case SOUL -> p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, true, false));
			default -> {
			}
		}
	}
}
