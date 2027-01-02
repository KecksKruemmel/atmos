package de.keckskruemmel.atmos.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.keckskruemmel.atmos.net.StormPayload;
import de.keckskruemmel.atmos.sim.Blizzard;
import de.keckskruemmel.atmos.sim.Hurricane;
import de.keckskruemmel.atmos.sim.HurricaneWind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class StormClient {
	static final String FOG = "atmos:blizzard";
	static final int MAX_FLAKES = 16, FLAKE_RANGE = 12;
	private static List<StormPayload.HurricaneInfo> hurricanes = List.of();
	private static List<StormPayload.BlizzardInfo> blizzards = List.of();
	static final String EYEWALL_FOG = "atmos:eyewall";
	static final int MAX_SPRAY = 14, SPRAY_RANGE = 18;
	static final double SPRAY_FROM = 75;
	private static final int WIND = 0, EYE = 1, FADE = 2;
	private static final Map<Long, Track> TRACKS = new HashMap<>();
	private static int mode, since;
	private static boolean push;
	/** Speed of the hurricane wind where the player is, gusts included, in km/h. */
	public static float gale;
	/** 0 in clear air, 1 in the worst of the eyewall: also hides distant clouds. */
	static float murk;
	private static final double CLOUDS = 166;
	public static float blizzard;

	private StormClient() {
	}

	static void accept(StormPayload p) {
		hurricanes = p.hurricanes();
		blizzards = p.blizzards();
		mode = p.blizzardMode();
		push = p.push();
		since = 0;
	}

	static void reset() {
		hurricanes = List.of();
		blizzards = List.of();
		TRACKS.clear();
		blizzard = gale = murk = 0;
		AtmosFog.clear(FOG);
		AtmosFog.clear(EYEWALL_FOG);
	}

	public static List<Hurricane> hurricanes(float partial) {
		List<Hurricane> out = new ArrayList<>(hurricanes.size());
		for (StormPayload.HurricaneInfo i : hurricanes) {
			Track t = TRACKS.get(i.id());
			if (t == null) {
				continue;
			}
			Hurricane h = new Hurricane();
			h.id = i.id();
			h.x = t.x(partial);
			h.z = t.z(partial);
			h.vx = i.vx();
			h.vz = i.vz();
			h.wind = t.get(WIND, partial);
			h.eye = t.get(EYE, partial);
			h.fade = t.get(FADE, partial);
			out.add(h);
		}
		return out;
	}

	private static void move() {
		TRACKS.keySet().removeIf(id -> hurricanes.stream().noneMatch(i -> i.id() == id));
		for (StormPayload.HurricaneInfo i : hurricanes) {
			double x = i.x() + i.vx() * since, z = i.z() + i.vz() * since;
			Track t = TRACKS.get(i.id());
			if (t == null) {
				TRACKS.put(i.id(), new Track(x, z, i.wind(), i.eye(), 0));
			} else {
				t.move(x, z, i.vx(), i.vz());
				t.ease(0.04, i.wind(), i.eye(), 1);
			}
		}
	}

	/** Wind, spray and bad sight around the player while a hurricane is overhead. */
	private static void hurricane(Minecraft mc, ClientLevel level) {
		Entity body = mc.player.getControlledVehicle() != null ? mc.player.getControlledVehicle() : mc.player;
		double x = body.getX(), z = body.getZ(), wx = 0, wz = 0, rain = 0, time = level.getGameTime();
		for (Hurricane h : hurricanes(1)) {
			double[] w = h.wind(x, z);
			wx += w[0];
			wz += w[1];
			rain = Math.max(rain, h.precip(x, z, time));
		}
		double speed = Math.hypot(wx, wz);
		gale = (float) (speed * HurricaneWind.gust(x, z, time));
		boolean roofed = !level.canSeeSky(BlockPos.containing(x, mc.player.getEyeY(), z));
		float sight = mc.player.getEyeY() > CLOUDS ? AtmosFog.CLEAR : eyewallSight(speed, rain, false);
		murk += ((sight < AtmosFog.CLEAR ? (150 - sight) / 105 : 0) - murk) * 0.04f;
		AtmosFog.set(EYEWALL_FOG, roofed && sight < AtmosFog.CLEAR ? sight * 4 : sight);
		if (push && !mc.player.isSpectator() && !mc.player.getAbilities().flying && (body == mc.player || body.isPushable())) {
			Vec3 force = HurricaneWind.push(level, body, wx, wz, time);
			if (force != Vec3.ZERO) {
				body.setDeltaMovement(body.getDeltaMovement().add(force));
			}
		}
		if (gale > SPRAY_FROM && !roofed) {
			spray(mc, level, wx / speed, wz / speed);
		}
	}

	public static float eyewallSight(double speed, double rain, boolean roofed) {
		double k = Math.max(0, Math.min(1, (speed - 110) / 130)) * Math.min(1, rain);
		if (k < 0.05) {
			return AtmosFog.CLEAR;
		}
		float v = (float) (150 - 105 * k);
		return roofed ? v * 4 : v;
	}

	/** Water torn off the sea, rain and bits of the ground flying past. */
	private static void spray(Minecraft mc, ClientLevel level, double ux, double uz) {
		RandomSource rnd = level.random;
		double k = Math.min(1, (gale - SPRAY_FROM) / 150), v = 0.5 + 0.9 * k;
		int n = 2 + (int) (k * MAX_SPRAY);
		for (int i = 0; i < n; i++) {
			double x = mc.player.getX() + (rnd.nextDouble() * 2 - 1) * SPRAY_RANGE - ux * 8, z = mc.player.getZ() + (rnd.nextDouble() * 2 - 1) * SPRAY_RANGE - uz * 8;
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			if (Math.abs(top - mc.player.getY()) > 24) {
				continue;
			}
			BlockPos ground = BlockPos.containing(x, top - 1, z);
			BlockState state = level.getBlockState(ground);
			if (state.getFluidState().is(FluidTags.WATER)) {
				level.addParticle(ParticleTypes.CLOUD, x, top + 0.1 + rnd.nextDouble() * 0.8, z, ux * v, 0.02 + rnd.nextDouble() * 0.06, uz * v);
			} else if (!state.isAir() && rnd.nextInt(3) == 0) {
				level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), x, top + 0.3 + rnd.nextDouble() * 2.5, z, ux * v * 8, 1 + rnd.nextDouble(), uz * v * 8);
			}
		}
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
		move();
		hurricane(mc, level);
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
