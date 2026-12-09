package de.keckskruemmel.atmos.client;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.net.StormPayload;
import de.keckskruemmel.atmos.sim.Blizzard;
import de.keckskruemmel.atmos.sim.Hurricane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

public final class StormClient {
	static final String FOG = "atmos:blizzard";
	static final int MAX_FLAKES = 16, FLAKE_RANGE = 12;
	private static List<StormPayload.HurricaneInfo> hurricanes = List.of();
	private static List<StormPayload.BlizzardInfo> blizzards = List.of();
	private static int mode, since;
	public static float blizzard;

	private StormClient() {
	}

	static void accept(StormPayload p) {
		hurricanes = p.hurricanes();
		blizzards = p.blizzards();
		mode = p.blizzardMode();
		since = 0;
	}

	static void reset() {
		hurricanes = List.of();
		blizzards = List.of();
		blizzard = 0;
		AtmosFog.clear(FOG);
	}

	public static List<Hurricane> hurricanes(float partial) {
		List<Hurricane> out = new ArrayList<>(hurricanes.size());
		for (StormPayload.HurricaneInfo i : hurricanes) {
			Hurricane h = new Hurricane();
			h.id = i.id();
			h.x = i.x() + i.vx() * (since + partial);
			h.z = i.z() + i.vz() * (since + partial);
			h.vx = i.vx();
			h.vz = i.vz();
			h.wind = i.wind();
			h.eye = i.eye();
			out.add(h);
		}
		return out;
	}

	static List<StormPayload.BlizzardInfo> blizzards() {
		return blizzards;
	}

	static int since() {
		return since;
	}

	public static double blizzardAt(double x, double z) {
		double b = 0;
		for (StormPayload.BlizzardInfo i : blizzards) {
			double bx = i.x() + i.vx() * since, bz = i.z() + i.vz() * since;
			b = Math.max(b, i.strength() * Blizzard.profile(Math.hypot(x - bx, z - bz), i.radius()));
		}
		return b;
	}

	public static float visibility(float strength, int mode, boolean roofed) {
		if (strength < 0.05f) {
			return AtmosFog.CLEAR;
		}
		float clear = 1 - strength, v = (mode >= 2 ? 8 : 32) + 320 * clear * clear;
		return roofed ? Math.min(AtmosFog.CLEAR, v * 4) : v;
	}

	static void tick(Minecraft mc, ClientLevel level) {
		since++;
		float target = (float) blizzardAt(mc.player.getX(), mc.player.getZ());
		blizzard += (target - blizzard) * 0.05f;
		boolean roofed = !level.canSeeSky(BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ()));
		AtmosFog.set(FOG, visibility(blizzard, mode, roofed));
		AtmosFog.glow = blizzard;
		if (blizzard > 0.15f && !roofed) {
			flakes(mc, level);
		}
	}

	private static void flakes(Minecraft mc, ClientLevel level) {
		RandomSource rnd = level.random;
		double speed = Math.hypot(ClientWeather.windX, ClientWeather.windZ) + 1e-3;
		double ux = ClientWeather.windX / speed, uz = ClientWeather.windZ / speed, v = Math.min(1.2, speed / 70);
		int n = Math.min(MAX_FLAKES, (int) (blizzard * MAX_FLAKES) + 1);
		for (int i = 0; i < n; i++) {
			double x = mc.player.getX() + (rnd.nextDouble() * 2 - 1) * FLAKE_RANGE - ux * 6, z = mc.player.getZ() + (rnd.nextDouble() * 2 - 1) * FLAKE_RANGE - uz * 6;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			double y = Math.max(ground + 0.2, mc.player.getY() + rnd.nextDouble() * 6 - 1);
			level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, ux * v, -0.05 - rnd.nextDouble() * 0.05, uz * v);
		}
	}
}
