package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;

public final class PressureSystem {
	public long id;
	public double x, z, vx, vz;
	public boolean low;
	public double strength, radius;
	public long age, life;
	public double warm, cold;

	public double s() {
		return strength / 25.0;
	}

	public double envelope() {
		double t = (double) age / Math.max(1, life);
		return Math.max(0, Math.min(1, Math.min(t * 6, (1 - t) * 4)));
	}

	public double length() {
		return 900 + 700 * s();
	}

	public double occlusion() {
		return Math.max(0, Math.min(1, (1.6 - (cold - warm)) / 1.3));
	}

	public double coldRate() {
		return 1.3 / Math.max(1, life);
	}

	public PressureSystem at(double dt) {
		PressureSystem p = copy();
		p.x += vx * dt;
		p.z += vz * dt;
		p.age += (long) dt;
		if (low) {
			p.cold = Math.max(warm + 0.3, cold - coldRate() * dt);
		}
		return p;
	}

	public void step() {
		x += vx;
		z += vz;
		age++;
		if (low) {
			cold = Math.max(warm + 0.3, cold - coldRate());
		}
	}

	public List<Front> fronts() {
		List<Front> out = new ArrayList<>(3);
		if (!low || envelope() < 0.15) {
			return out;
		}
		double l = length();
		double occ = occlusion() * 0.55 * l;
		double sx = x, sz = z;
		if (occ > 30) {
			Front o = Front.curve(Front.OCCLUDED, x, z, occ, (warm + cold) / 2, 0.15);
			out.add(o);
			sx = o.xs()[o.xs().length - 1];
			sz = o.zs()[o.zs().length - 1];
		}
		out.add(Front.curve(Front.COLD, sx, sz, l - occ * 0.5, cold, 0.3));
		out.add(Front.curve(Front.WARM, sx, sz, l * 0.7 - occ * 0.5, warm, -0.25));
		return out;
	}

	public PressureSystem copy() {
		return load(save());
	}

	public CompoundTag save() {
		CompoundTag t = new CompoundTag();
		t.putLong("id", id);
		t.putDouble("x", x);
		t.putDouble("z", z);
		t.putDouble("vx", vx);
		t.putDouble("vz", vz);
		t.putBoolean("low", low);
		t.putDouble("strength", strength);
		t.putDouble("radius", radius);
		t.putLong("age", age);
		t.putLong("life", life);
		t.putDouble("warm", warm);
		t.putDouble("cold", cold);
		return t;
	}

	public static PressureSystem load(CompoundTag t) {
		PressureSystem p = new PressureSystem();
		p.id = t.getLongOr("id", 0);
		p.x = t.getDoubleOr("x", 0);
		p.z = t.getDoubleOr("z", 0);
		p.vx = t.getDoubleOr("vx", 0);
		p.vz = t.getDoubleOr("vz", 0);
		p.low = t.getBooleanOr("low", true);
		p.strength = t.getDoubleOr("strength", 20);
		p.radius = t.getDoubleOr("radius", 1500);
		p.age = t.getLongOr("age", 0);
		p.life = t.getLongOr("life", 24000);
		p.warm = t.getDoubleOr("warm", 0.35);
		p.cold = t.getDoubleOr("cold", 1.95);
		return p;
	}
}
