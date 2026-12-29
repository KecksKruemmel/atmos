package de.keckskruemmel.atmos.client;

/** Glides a storm between two server updates, so it never jumps on screen. */
final class Track {
	private static final double SNAP = 48;
	private double x, z, prevX, prevZ;
	private double[] values, prev;

	Track(double x, double z, double... values) {
		this.x = prevX = x;
		this.z = prevZ = z;
		this.values = values;
		prev = values.clone();
	}

	void move(double targetX, double targetZ, double vx, double vz) {
		prevX = x;
		prevZ = z;
		if (Math.hypot(targetX - x, targetZ - z) > SNAP) {
			x = prevX = targetX;
			z = prevZ = targetZ;
			return;
		}
		x += vx;
		z += vz;
		x += (targetX - x) * 0.12;
		z += (targetZ - z) * 0.12;
	}

	void ease(double rate, double... target) {
		prev = values;
		values = new double[target.length];
		for (int i = 0; i < target.length; i++) {
			values[i] = prev[i] + (target[i] - prev[i]) * rate;
		}
	}

	double x(float partial) {
		return prevX + (x - prevX) * partial;
	}

	double z(float partial) {
		return prevZ + (z - prevZ) * partial;
	}

	double get(int i, float partial) {
		return prev[i] + (values[i] - prev[i]) * partial;
	}
}
