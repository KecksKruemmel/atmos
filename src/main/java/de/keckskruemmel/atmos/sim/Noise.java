package de.keckskruemmel.atmos.sim;

public final class Noise {
	private Noise() {
	}

	private static double hash(int x, int z, int seed) {
		long h = x * 374761393L + z * 668265263L + seed * 1442695040888963407L;
		h = (h ^ (h >>> 13)) * 1274126177L;
		h ^= h >>> 16;
		return (h & 0xFFFFFF) / (double) 0xFFFFFF;
	}

	public static double value(double x, double z, int seed) {
		int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
		double fx = x - xi, fz = z - zi;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		double a = hash(xi, zi, seed), b = hash(xi + 1, zi, seed);
		double c = hash(xi, zi + 1, seed), d = hash(xi + 1, zi + 1, seed);
		return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
	}

	public static double fbm(double x, double z) {
		return 0.6 * value(x, z, 1) + 0.3 * value(x * 2.1, z * 2.1, 2) + 0.1 * value(x * 4.3, z * 4.3, 3);
	}
}
