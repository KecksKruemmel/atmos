package de.keckskruemmel.atmos.sim;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The force of a hurricane on everything that stands outside. Roofs and walls on the windward side protect. */
public final class HurricaneWind {
	public static final double FROM = 90, FULL = 250;
	static final double PUSH = 0.06, AIR = 0.5, LEE = 0.15, SNEAK = 0.45, WATER = 0.35;
	static final int RANGE = 48, EVERY = 2, WALL = 4;

	private HurricaneWind() {
	}

	/** Gusts that travel through the storm, around 1. Client and server see the same ones. */
	public static double gust(double x, double z, double time) {
		return 0.75 + 0.55 * Noise.value(x / 70 - time / 45, z / 70 + time / 60, 31);
	}

	public static double exposure(Level level, Entity e, double ux, double uz) {
		if (!level.canSeeSky(BlockPos.containing(e.getX(), e.getEyeY(), e.getZ()))) {
			return 0;
		}
		for (int k = 1; k <= WALL; k++) {
			BlockPos p = BlockPos.containing(e.getX() - ux * k, e.getEyeY(), e.getZ() - uz * k);
			if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
				return LEE;
			}
		}
		return (e.isShiftKeyDown() ? SNEAK : 1) * (e.isInWater() ? WATER : 1);
	}

	/** Change of speed per tick. */
	public static Vec3 push(Level level, Entity e, double wx, double wz, double time) {
		double speed = Math.hypot(wx, wz), blow = speed * gust(e.getX(), e.getZ(), time);
		if (blow <= FROM) {
			return Vec3.ZERO;
		}
		double ux = wx / speed, uz = wz / speed;
		double f = PUSH * Math.min(1.15, (blow - FROM) / (FULL - FROM)) * exposure(level, e, ux, uz) * (e.onGround() ? 1 : AIR);
		return new Vec3(ux * f, 0, uz * f);
	}

	static void tick(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, long now) {
		if (!st.on(Setting.HURRICANE_WIND) || now % EVERY != 0) {
			return;
		}
		Set<Entity> seen = new HashSet<>();
		for (ServerPlayer p : players) {
			if (!HurricaneEffects.near(snap, p.getX(), p.getZ(), Hurricane.RADIUS * 0.6 + RANGE)) {
				continue;
			}
			for (Entity e : level.getEntities((Entity) null, p.getBoundingBox().inflate(RANGE), HurricaneWind::light)) {
				if (!seen.add(e)) {
					continue;
				}
				double[] w = snap.hurricaneWind(e.getX(), e.getZ());
				Vec3 push = push(level, e, w[0], w[1], now);
				if (push != Vec3.ZERO) {
					e.setDeltaMovement(e.getDeltaMovement().add(push.scale(EVERY)));
				}
			}
		}
	}

	private static boolean light(Entity e) {
		return (e instanceof Mob || e instanceof ItemEntity || e instanceof AbstractBoat) && !e.isPassenger() && !(e.getControllingPassenger() instanceof Player);
	}
}
