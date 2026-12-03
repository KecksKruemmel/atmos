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
		o.id = t.getLongOr("id", 0);
		o.cellId = t.getLongOr("cell", 0);
		o.x = t.getDoubleOr("x", 0);
		o.z = t.getDoubleOr("z", 0);
		o.vx = t.getDoubleOr("vx", 0);
		o.vz = t.getDoubleOr("vz", 0);
		o.ef = Math.max(0, Math.min(5, t.getIntOr("ef", 1)));
		o.age = t.getLongOr("age", 0);
		o.life = t.getLongOr("life", 3000);
		return o;
	}
}
