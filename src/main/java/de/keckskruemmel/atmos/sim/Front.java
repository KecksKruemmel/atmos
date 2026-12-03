package de.keckskruemmel.atmos.sim;

public record Front(int type, double[] xs, double[] zs) {
	public static final int COLD = 0, WARM = 1, OCCLUDED = 2;
	private static final int POINTS = 9;

	static Front curve(int type, double sx, double sz, double length, double angle, double bend) {
		double[] xs = new double[POINTS], zs = new double[POINTS];
		xs[0] = sx;
		zs[0] = sz;
		double step = length / (POINTS - 1);
		for (int i = 1; i < POINTS; i++) {
			double a = angle + bend * (i - 0.5) / (POINTS - 1);
			xs[i] = xs[i - 1] + step * Math.cos(a);
			zs[i] = zs[i - 1] + step * Math.sin(a);
		}
		return new Front(type, xs, zs);
	}

	public double[] distance(double x, double z) {
		double best = Double.MAX_VALUE, along = 0;
		int n = xs.length - 1;
		for (int i = 0; i < n; i++) {
			double ax = xs[i], az = zs[i], bx = xs[i + 1] - ax, bz = zs[i + 1] - az;
			double len2 = bx * bx + bz * bz;
			double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * bx + (z - az) * bz) / len2));
			double dx = x - (ax + bx * t), dz = z - (az + bz * t);
			double d = dx * dx + dz * dz;
			if (d < best) {
				best = d;
				along = (i + t) / n;
			}
		}
		return new double[]{Math.sqrt(best), along};
	}
}
