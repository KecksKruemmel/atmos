package de.keckskruemmel.atmos.sim;

import net.minecraft.nbt.CompoundTag;

public final class Hurricane {
	public static final double RADIUS = 720;
	public static final double[] CATEGORY = {119, 154, 178, 209, 252};
	public static final double[] TYPICAL = {100, 135, 165, 192, 230, 268};
	static final double BAND_WIND = 1.6;
	static final double BAND_PERIOD = 6000;
	static final double KMH_TO_BPT = WeatherManager.KMH_TO_BPT;

	public long id;
	public double x, z, vx, vz;
	public double wind, potential;
	public double eye;
	public long age, life;

	public static int category(double windKmh) {
		int c = 0;
		while (c < CATEGORY.length && windKmh >= CATEGORY[c]) {
			c++;
		}
		return c;
	}

	public int category() {
		return category(wind);
	}

	public double rmw() {
		return eye * 1.7 + 8;
	}

	private static double smooth(double v) {
		v = Math.max(0, Math.min(1, v));
		return v * v * (3 - 2 * v);
	}

	public double profile(double r) {
		double m = rmw(), e = eye * 0.85;
		if (r < m) {
			return r < e ? 0.1 * r / e : 0.1 + 0.9 * smooth((r - e) / (m - e));
		}
		return Math.pow(m / r, 0.6) * (1 - smooth((r - RADIUS * 0.65) / (RADIUS * 0.35)));
	}

	public double[] wind(double px, double pz) {
		double dx = px - x, dz = pz - z, r = Math.sqrt(dx * dx + dz * dz) + 1e-3;
		if (r > RADIUS) {
			return new double[]{0, 0};
		}
		double f = profile(r), v = wind * f;
		double ex = 0.94 * dz / r - 0.34 * dx / r, ez = -0.94 * dx / r - 0.34 * dz / r;
		return new double[]{v * ex + 0.5 * f * vx / KMH_TO_BPT, v * ez + 0.5 * f * vz / KMH_TO_BPT};
	}

	public double clearEye(double r) {
		return smooth((r - eye * 0.8) / (eye * 0.45));
	}

	public double band(double px, double pz, double time) {
		double dx = px - x, dz = pz - z, r = Math.sqrt(dx * dx + dz * dz) + 1e-3, m = rmw();
		double fade = smooth((r - 1.6 * m) / m) * (1 - smooth((r - 0.5 * RADIUS) / (0.4 * RADIUS)));
		if (fade <= 0) {
			return 0;
		}
		double s = Math.atan2(dz, dx) - BAND_WIND * Math.log(r / m) + time * Math.PI * 2 / BAND_PERIOD;
		return fade * Math.pow(Math.max(0, Math.cos(2 * s)), 6);
	}

	public double bandAngle(int k, double r, double time) {
		return k * Math.PI + BAND_WIND * Math.log(r / rmw()) - time * Math.PI * 2 / BAND_PERIOD;
	}

	private double strength() {
		return Math.max(0.5, Math.min(1, wind / 200));
	}

	public double precip(double px, double pz, double time) {
		double dx = px - x, dz = pz - z, r = Math.sqrt(dx * dx + dz * dz), m = rmw();
		if (r > RADIUS) {
			return 0;
		}
		double wall = 1.15 * Math.exp(-Math.pow((r - m) / (0.45 * m), 2)), cdo = 0.35 * Math.exp(-Math.pow(r / (3.2 * m), 2));
		return clearEye(r) * (wall + cdo + 0.75 * band(px, pz, time)) * strength();
	}

	public double cover(double px, double pz, double time) {
		double dx = px - x, dz = pz - z, r = Math.sqrt(dx * dx + dz * dz), m = rmw();
		if (r > RADIUS) {
			return 0;
		}
		double cdo = Math.min(1, 1.6 * Math.exp(-Math.pow(r / (3.6 * m), 2)));
		return clearEye(r) * Math.max(cdo, Math.min(1, 1.3 * band(px, pz, time)));
	}

	public Hurricane at(double dt) {
		Hurricane h = copy();
		h.x += vx * dt;
		h.z += vz * dt;
		h.age += (long) dt;
		return h;
	}

	public Hurricane copy() {
		return load(save());
	}

	public CompoundTag save() {
		CompoundTag t = new CompoundTag();
		t.putLong("id", id);
		t.putDouble("x", x);
		t.putDouble("z", z);
		t.putDouble("vx", vx);
		t.putDouble("vz", vz);
		t.putDouble("wind", wind);
		t.putDouble("potential", potential);
		t.putDouble("eye", eye);
		t.putLong("age", age);
		t.putLong("life", life);
		return t;
	}

	public static Hurricane load(CompoundTag t) {
		Hurricane h = new Hurricane();
		h.id = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "id", 0);
		h.x = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "x", 0);
		h.z = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "z", 0);
		h.vx = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vx", 0);
		h.vz = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vz", 0);
		h.wind = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "wind", 120);
		h.potential = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "potential", 150);
		h.eye = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "eye", 40);
		h.age = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "age", 0);
		h.life = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "life", 36000);
		return h;
	}
}
