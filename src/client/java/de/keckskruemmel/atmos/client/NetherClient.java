package de.keckskruemmel.atmos.client;

import de.keckskruemmel.atmos.net.NetherPayload;
import de.keckskruemmel.atmos.sim.NetherWeather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.joml.Vector4f;

public final class NetherClient {
	static final String FOG = "atmos:nether";
	private static final float[][] COLOURS = {{0.36f, 0.34f, 0.33f}, {0.62f, 0.22f, 0.06f}, {0.48f, 0.07f, 0.06f}, {0.05f, 0.34f, 0.33f}, {0.16f, 0.32f, 0.42f}};
	private static final float[] SIGHT = {26, 70, 40, 40, 34};
	private static final int PARTICLES = 60;
	private static final int DEPTH = 25;
	public static int type = -1;
	private static float target;
	public static float strength;
	private static float driftX = 0.08f, driftZ = 0.03f;

	private NetherClient() {
	}

	static void accept(NetherPayload p) {
		if (p.kind() >= 0) {
			type = p.kind();
		}
		target = p.kind() < 0 ? 0 : p.strength();
	}

	static void reset() {
		type = -1;
		target = strength = 0;
		AtmosFog.clear(FOG);
	}

	static boolean inNether(Minecraft mc) {
		return mc.level != null && mc.level.dimension() == Level.NETHER;
	}

	static void tick(Minecraft mc) {
		if (!inNether(mc)) {
			if (type >= 0 || strength > 0) {
				reset();
			}
			return;
		}
		strength += (target - strength) * 0.03f;
		if (type < 0 || strength < 0.01f) {
			AtmosFog.clear(FOG);
			AtmosFog.tick();
			return;
		}
		AtmosFog.set(FOG, Mth.lerp(strength, 400, SIGHT[type]));
		AtmosFog.tick();
		ClientLevel level = mc.level;
		RandomSource rnd = level.random;
		float a = (level.getGameTime() % 2400) / 2400f * Mth.TWO_PI;
		driftX = 0.12f * Mth.cos(a * 0.7f) + 0.06f;
		driftZ = 0.12f * Mth.sin(a);
		int n = Math.round(PARTICLES * strength * strength);
		double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
		boolean deep = type == NetherWeather.EMBERS || type == NetherWeather.SOUL;
		for (int i = 0; i < (deep ? n * 5 / 2 : n); i++) {
			boolean below = i >= n;
			double x = px + (rnd.nextDouble() - 0.5) * 32, z = pz + (rnd.nextDouble() - 0.5) * 32;
			double y = below ? py - 3 - rnd.nextDouble() * DEPTH : py + rnd.nextDouble() * 14 - 3;
			if (below && !level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
				continue;
			}
			switch (type) {
				case NetherWeather.ASH -> add(level, rnd.nextInt(3) == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH, x, y, z, driftX * 3, -0.05, driftZ * 3);
				case NetherWeather.EMBERS -> {
					if (rnd.nextInt(3) == 0) {
						add(level, ParticleTypes.FALLING_LAVA, x, below ? y : py + 10 + rnd.nextDouble() * 6, z, 0, 0, 0);
					} else {
						add(level, ParticleTypes.SMALL_FLAME, x, y, z, driftX, 0.02, driftZ);
					}
				}
				case NetherWeather.CRIMSON_SPORES -> add(level, ParticleTypes.CRIMSON_SPORE, x, y, z, driftX, 0, driftZ);
				case NetherWeather.WARPED_SPORES -> add(level, ParticleTypes.WARPED_SPORE, x, y, z, driftX, 0, driftZ);
				case NetherWeather.SOUL -> add(level, rnd.nextInt(4) == 0 ? ParticleTypes.SOUL : ParticleTypes.SOUL_FIRE_FLAME, x, y, z, driftX * 4, 0.01, driftZ * 4);
				default -> {
				}
			}
		}
	}

	private static void add(ClientLevel level, ParticleOptions p, double x, double y, double z, double vx, double vy, double vz) {
		level.addParticle(p, x, y, z, vx, vy, vz);
	}

	static float howl() {
		return type < 0 ? 0 : strength * (type == NetherWeather.CRIMSON_SPORES || type == NetherWeather.WARPED_SPORES ? 0.5f : 0.9f);
	}

	static float pitch() {
		return type == NetherWeather.SOUL ? 0.7f : type == NetherWeather.EMBERS ? 0.85f : 1f;
	}

	public static void tint(Vector4f color) {
		if (type < 0 || strength < 0.01f) {
			return;
		}
		float[] c = COLOURS[type];
		float k = 0.75f * strength;
		color.set(Mth.lerp(k, color.x, c[0]), Mth.lerp(k, color.y, c[1]), Mth.lerp(k, color.z, c[2]), color.w);
	}
}
