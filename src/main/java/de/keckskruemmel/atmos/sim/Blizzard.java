package de.keckskruemmel.atmos.sim;

import net.minecraft.nbt.CompoundTag;

public final class Blizzard {
	public static final double WIND = 60;
	public static final double SNOW = 0.6;

	public long id;
	public double x, z, vx, vz;
	public double radius, peak;
	public long age, life;

	public double envelope() {
		double t = (double) age / Math.max(1, life);
		return Math.max(0, Math.min(1, Math.min(t / 0.1, (1 - t) / 0.2)));
	}

	public double intensity() {
		return peak * envelope();
	}

	public static double profile(double distance, double radius) {
		double v = Math.max(0, Math.min(1, (distance - 0.55 * radius) / (0.45 * radius)));
		return 1 - v * v * (3 - 2 * v);
	}

	public double at(double px, double pz) {
		return intensity() * profile(Math.hypot(px - x, pz - z), radius);
	}

	public Blizzard at(double dt) {
		Blizzard b = copy();
		b.x += vx * dt;
		b.z += vz * dt;
		b.age += (long) dt;
		return b;
	}

	public Blizzard copy() {
		return load(save());
	}

	public CompoundTag save() {
		CompoundTag t = new CompoundTag();
		t.putLong("id", id);
		t.putDouble("x", x);
		t.putDouble("z", z);
		t.putDouble("vx", vx);
		t.putDouble("vz", vz);
		t.putDouble("radius", radius);
		t.putDouble("peak", peak);
		t.putLong("age", age);
		t.putLong("life", life);
		return t;
	}

	public static Blizzard load(CompoundTag t) {
		Blizzard b = new Blizzard();
		b.id = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "id", 0);
		b.x = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "x", 0);
		b.z = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "z", 0);
		b.vx = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vx", 0);
		b.vz = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vz", 0);
		b.radius = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "radius", 500);
		b.peak = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "peak", 1);
		b.age = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "age", 0);
		b.life = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "life", 10000);
		return b;
	}
}
