package de.keckskruemmel.atmos.sim;

import net.minecraft.nbt.CompoundTag;

public final class Tornado {
	public static final double[] WIDTH = {7, 11, 16, 23, 32, 44};

	public long id, cellId;
	public double x, z, vx, vz;
	public int ef;
	public long age, life;

	public double envelope() {
		double t = (double) age / Math.max(1, life);
		if (t < 0.1) {
			return 0.3 + 0.7 * t / 0.1;
		}
		return t > 0.8 ? 0.3 + 0.7 * Math.max(0, (1 - t) / 0.2) : 1;
	}

	public double width() {
		return WIDTH[ef] * envelope();
	}

	public int currentEf() {
		return envelope() > 0.7 ? ef : Math.max(0, ef - 2);
	}

	public CompoundTag save() {
		CompoundTag t = new CompoundTag();
		t.putLong("id", id);
		t.putLong("cell", cellId);
		t.putDouble("x", x);
		t.putDouble("z", z);
		t.putDouble("vx", vx);
		t.putDouble("vz", vz);
		t.putInt("ef", ef);
		t.putLong("age", age);
		t.putLong("life", life);
		return t;
	}

	public static Tornado load(CompoundTag t) {
		Tornado o = new Tornado();
		o.id = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "id", 0);
		o.cellId = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "cell", 0);
		o.x = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "x", 0);
		o.z = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "z", 0);
		o.vx = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vx", 0);
		o.vz = de.keckskruemmel.atmos.sim.NbtCompat.getDoubleOr(t, "vz", 0);
		o.ef = Math.max(0, Math.min(5, de.keckskruemmel.atmos.sim.NbtCompat.getIntOr(t, "ef", 1)));
		o.age = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "age", 0);
		o.life = de.keckskruemmel.atmos.sim.NbtCompat.getLongOr(t, "life", 3000);
		return o;
	}
}
