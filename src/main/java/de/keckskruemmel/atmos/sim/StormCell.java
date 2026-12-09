package de.keckskruemmel.atmos.sim;

import net.minecraft.nbt.CompoundTag;

public final class StormCell {
	public long id;
	public double x, z, vx, vz;
	public double peak, radius;
	public long age, life;
	public boolean supercell, tornadoChecked;

	public double envelope() {
		double t = (double) age / Math.max(1, life);
		if (t < 0.25) {
			return t / 0.25;
		}
		return t > 0.7 ? Math.max(0, (1 - t) / 0.3) : 1;
	}

	public double intensity() {
		return peak * envelope();
	}

	public boolean mature() {
		double t = (double) age / Math.max(1, life);
		return t > 0.3 && t < 0.75;
	}

	public StormCell at(double dt) {
		StormCell c = copy();
		c.x += vx * dt;
		c.z += vz * dt;
		c.age += (long) dt;
		return c;
	}

	public StormCell copy() {
		return load(save());
	}

	public CompoundTag save() {
		CompoundTag t = new CompoundTag();
		t.putLong("id", id);
		t.putDouble("x", x);
		t.putDouble("z", z);
		t.putDouble("vx", vx);
		t.putDouble("vz", vz);
		t.putDouble("peak", peak);
		t.putDouble("radius", radius);
		t.putLong("age", age);
		t.putLong("life", life);
		t.putBoolean("supercell", supercell);
		t.putBoolean("checked", tornadoChecked);
		return t;
	}

	public static StormCell load(CompoundTag t) {
		StormCell c = new StormCell();
		c.id = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "id", 0);
		c.x = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "x", 0);
		c.z = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "z", 0);
		c.vx = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vx", 0);
		c.vz = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vz", 0);
		c.peak = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "peak", 0.7);
		c.radius = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "radius", 90);
		c.age = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "age", 0);
		c.life = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "life", 6000);
		c.supercell = de.keckskruemmel.atmos.sim.NbtCompat.getBooleanOr(t, "supercell", false);
		c.tornadoChecked = de.keckskruemmel.atmos.sim.NbtCompat.getBooleanOr(t, "checked", false);
		return c;
	}
}
