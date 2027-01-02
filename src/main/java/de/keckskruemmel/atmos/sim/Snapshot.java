package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.List;

public final class Snapshot {
	public final List<PressureSystem> systems = new ArrayList<>();
	public final List<List<Front>> fronts = new ArrayList<>();
	public final List<StormCell> cells = new ArrayList<>();
	public final List<Hurricane> hurricanes = new ArrayList<>();
	public final List<Blizzard> blizzards = new ArrayList<>();
	public final double time;
	public float year = -1;

	public Snapshot(List<PressureSystem> systems, List<StormCell> cells, double time, double dt) {
		this(systems, cells, List.of(), List.of(), time, dt);
	}

	public Snapshot(List<PressureSystem> systems, List<StormCell> cells, List<Hurricane> hurricanes, List<Blizzard> blizzards, double time, double dt) {
		this.time = time + dt;
		for (Hurricane h : hurricanes) {
			this.hurricanes.add(dt == 0 ? h : h.at(dt));
		}
		for (Blizzard b : blizzards) {
			this.blizzards.add(dt == 0 ? b : b.at(dt));
		}
		for (PressureSystem p : systems) {
			PressureSystem q = dt == 0 ? p : p.at(dt);
			this.systems.add(q);
			this.fronts.add(q.fronts());
		}
		for (StormCell c : cells) {
			StormCell d = dt == 0 ? c : c.at(dt);
			if (d.age < d.life) {
				this.cells.add(d);
			}
		}
	}

	private static double gauss(double d2, double r) {
		return Math.exp(-d2 / (r * r));
	}

	static double wrap(double a) {
		while (a > Math.PI) {
			a -= 2 * Math.PI;
		}
		while (a < -Math.PI) {
			a += 2 * Math.PI;
		}
		return a;
	}

	private static double cell(StormCell c, double in, double x, double z) {
		double len = Math.hypot(c.vx, c.vz) + 1e-6, ux = c.vx / len, uz = c.vz / len;
		double dx = x - c.x, dz = z - c.z, u = dx * ux + dz * uz, w = -dx * uz + dz * ux, r = c.radius;
		double lumps = 0.65 + 0.7 * Noise.fbm((x + c.id * 977) / 90, (z - c.id * 613) / 90);
		return in * Math.exp(-(u * u) / (r * r * 1.3) - (w * w) / (r * r * 0.75)) * lumps;
	}

	private static double supercell(StormCell c, double in, double x, double z) {
		double len = Math.hypot(c.vx, c.vz) + 1e-6, ux = c.vx / len, uz = c.vz / len;
		double dx = x - c.x, dz = z - c.z, u = dx * ux + dz * uz, w = -dx * uz + dz * ux, r = c.radius;
		double core = 0.72 * Math.exp(-sq(u - 0.15 * r) / sq(0.75 * r) - sq(w - 0.1 * r) / sq(0.45 * r))
				+ 0.35 * Math.exp(-sq(u - 0.05 * r) / sq(0.3 * r) - sq(w) / sq(0.22 * r));
		double flank = 0.5 * Math.exp(-sq(u - 0.95 * r) / sq(1.0 * r) - sq(w - 0.35 * r) / sq(0.55 * r));
		double uu = u + 0.35 * r, ww = w + 0.45 * r, d = Math.hypot(uu, ww), theta = Math.atan2(ww, uu);
		double arc = theta < -Math.PI / 2 || theta > 0 ? 1 : 0;
		double hook = 0.7 * arc * Math.exp(-sq(d - 0.3 * r) / sq(0.1 * r));
		double notch = 1 - 0.92 * Math.exp(-sq(d) / sq(0.22 * r));
		return in * (core + flank + hook) * notch;
	}

	private static double sq(double v) {
		return v * v;
	}

	public double precip(double x, double z) {
		double frontal = 0, suppress = 1;
		for (int i = 0; i < systems.size(); i++) {
			PressureSystem p = systems.get(i);
			double e = p.envelope();
			if (e <= 0) {
				continue;
			}
			double dx = x - p.x, dz = z - p.z, r2 = dx * dx + dz * dz;
			if (!p.low) {
				suppress *= 1 - 0.85 * e * gauss(r2, p.radius);
				continue;
			}
			double l = p.length();
			if (r2 > l * l * 2) {
				continue;
			}
			double s = p.s() * e;
			double v = 0.22 * s * gauss(r2, 0.35 * l);
			for (Front f : fronts.get(i)) {
				double[] d = f.distance(x, z);
				double fade = 1 - d[1] * d[1] * 0.8;
				double d2 = d[0] * d[0];
				switch (f.type()) {
					case Front.COLD -> v += 0.55 * s * fade * gauss(d2, 85);
					case Front.WARM -> {
						boolean ahead = wrap(Math.atan2(dz, dx) - p.warm) < 0;
						v += 0.42 * s * fade * gauss(d2, ahead ? 330 : 70);
					}
					default -> v += 0.45 * s * fade * gauss(d2, 180);
				}
			}
			frontal += v;
		}
		double tex = Math.max(0.1, Math.min(1.35, 0.3 + 1.15 * Noise.fbm((x - time * 0.04) / 240, (z + time * 0.01) / 240)));
		double convective = 0;
		for (StormCell c : cells) {
			double in = c.intensity();
			if (in <= 0.01) {
				continue;
			}
			double v = c.supercell ? supercell(c, in, x, z) : cell(c, in, x, z);
			convective += v * (0.85 + 0.3 * Noise.value(x / 60, z / 60, 7));
		}
		return Math.min(1.2, (frontal * tex + convective) * suppress + storms(x, z));
	}

	private double storms(double x, double z) {
		double v = Blizzard.SNOW * blizzard(x, z);
		for (Hurricane h : hurricanes) {
			v += h.precip(x, z, time);
		}
		return v;
	}

	public double blizzard(double x, double z) {
		double b = 0;
		for (Blizzard s : blizzards) {
			b = Math.max(b, s.at(x, z));
		}
		return b;
	}

	public double[] hurricaneWind(double x, double z) {
		double wx = 0, wz = 0;
		for (Hurricane h : hurricanes) {
			double[] w = h.wind(x, z);
			wx += w[0];
			wz += w[1];
		}
		return new double[]{wx, wz};
	}

	/** Strongest wind of a storm at this distance. The calm eye counts as part of the storm. */
	public double hurricaneForce(double x, double z) {
		double v = 0;
		for (Hurricane h : hurricanes) {
			v = Math.max(v, h.wind * h.envelope(Math.hypot(x - h.x, z - h.z)));
		}
		return v;
	}

	public double[] clouds(double x, double z) {
		double deck = 0, high = 0;
		for (int i = 0; i < systems.size(); i++) {
			PressureSystem p = systems.get(i);
			double e = p.envelope();
			if (e <= 0) {
				continue;
			}
			double dx = x - p.x, dz = z - p.z, r2 = dx * dx + dz * dz;
			if (!p.low) {
				high = Math.max(high, e * gauss(r2, p.radius));
				continue;
			}
			double l = p.length();
			if (r2 > l * l * 3) {
				continue;
			}
			double s = Math.min(1.2, p.s()) * e;
			deck += 0.45 * s * gauss(r2, 0.5 * l) + 0.3 * s * gauss(r2, 1.1 * l);
			for (Front f : fronts.get(i)) {
				double[] d = f.distance(x, z);
				double fade = Math.max(0, 1 - d[1] * d[1] * 0.6), d2 = d[0] * d[0];
				switch (f.type()) {
					case Front.COLD -> deck += 0.9 * s * fade * gauss(d2, 160);
					case Front.WARM -> {
						boolean ahead = wrap(Math.atan2(dz, dx) - p.warm) < 0;
						deck += s * fade * gauss(d2, ahead ? 600 : 110);
					}
					default -> deck += 0.9 * s * fade * gauss(d2, 280);
				}
			}
		}
		double tex = 0.7 + 0.6 * Noise.fbm((x - time * 0.04) / 320, (z + time * 0.01) / 320);
		deck = Math.min(1, deck * 1.6 * tex + sheets(x, z)) * (1 - 0.8 * high);
		deck = Math.max(deck, Math.max(inversion(x, z, high), blizzard(x, z)));
		double heaps = Math.min(1, 0.55 * Noise.fbm(x / 700 + 13, z / 700 - 7) + 0.05) * (1 - 0.75 * high) * (1 - deck) * (1 - hurricaneShield(x, z));
		return new double[]{deck, heaps};
	}

	private double sheets(double x, double z) {
		double cold = year < 0 ? 0.3 : 0.5 * (1 - Season.warmth(year));
		double n = Noise.fbm((x - time * 0.03) / 2600 + 41, (z + time * 0.008) / 2600 - 17);
		return Math.max(0, Math.min(1, (n - 0.62 + 0.18 * cold) * 3.2)) * (0.6 + 0.4 * cold);
	}

	private double inversion(double x, double z, double high) {
		double cold = year < 0 ? 0 : Math.max(0, -Season.warmth(year) - 0.15);
		if (cold <= 0 || high <= 0.2) {
			return 0;
		}
		double n = Noise.fbm(x / 1500 - 5, z / 1500 + 9);
		return Math.max(0, Math.min(0.9, (high - 0.2) * 1.6 * cold * (0.55 + n)));
	}

	private double hurricaneShield(double x, double z) {
		double c = hurricaneCover(x, z);
		for (Hurricane h : hurricanes) {
			c = Math.max(c, h.shield(x, z));
		}
		return c;
	}

	public double hurricaneCover(double x, double z) {
		double c = 0;
		for (Hurricane h : hurricanes) {
			c = Math.max(c, h.cover(x, z, time));
		}
		return c;
	}

	public double hail(double x, double z) {
		double size = 0;
		for (StormCell c : cells) {
			double in = c.intensity();
			if (in < 0.45) {
				continue;
			}
			double dx = x - c.x, dz = z - c.z, core = gauss(dx * dx + dz * dz, c.radius * 0.45);
			double d = c.supercell ? 1 + 5.5 * Math.max(0, Math.min(1, (in - 0.6) / 0.45)) : 0.4 + 0.6 * Math.min(1, (in - 0.45) / 0.4);
			size = Math.max(size, d * core);
		}
		return size < 0.3 ? 0 : size;
	}

	public double thunder(double x, double z) {
		double t = 0;
		for (StormCell c : cells) {
			double dx = x - c.x, dz = z - c.z;
			t = Math.max(t, c.intensity() * gauss(dx * dx + dz * dz, c.radius * 2.2));
		}
		for (Hurricane h : hurricanes) {
			t = Math.max(t, 0.45 * Math.min(1, h.precip(x, z, time)));
		}
		return Math.min(1, t * 1.3);
	}

	public double[] wind(double x, double z) {
		double wx = 22, wz = -4;
		for (PressureSystem p : systems) {
			double dx = x - p.x, dz = z - p.z, r = Math.sqrt(dx * dx + dz * dz) + 1;
			double mag = p.strength * 1.6 * p.envelope() * (r / p.radius) * Math.exp(1 - r / p.radius);
			double sign = p.low ? 1 : -0.7;
			wx += sign * mag * (dz / r) - sign * 0.25 * mag * (dx / r);
			wz += sign * mag * (-dx / r) - sign * 0.25 * mag * (dz / r);
		}
		double b = blizzard(x, z), len = Math.sqrt(wx * wx + wz * wz) + 1e-6;
		double[] h = hurricaneWind(x, z);
		return new double[]{wx + wx / len * Blizzard.WIND * b + h[0], wz + wz / len * Blizzard.WIND * b + h[1]};
	}

	public double gust(double x, double z) {
		double g = 0;
		for (StormCell c : cells) {
			double dx = x - c.x, dz = z - c.z;
			g = Math.max(g, 70 * c.intensity() * gauss(dx * dx + dz * dz, c.radius * 1.6));
		}
		return g;
	}

	public double pressure(double x, double z) {
		double hpa = 1013;
		for (PressureSystem p : systems) {
			double dx = x - p.x, dz = z - p.z;
			hpa += (p.low ? -1 : 1) * p.strength * p.envelope() * gauss(dx * dx + dz * dz, p.radius);
		}
		for (Hurricane h : hurricanes) {
			hpa -= h.pressureDrop(Math.hypot(x - h.x, z - h.z));
		}
		return hpa;
	}

	public double tempOffset(double x, double z) {
		double off = 0;
		for (PressureSystem p : systems) {
			if (!p.low) {
				continue;
			}
			double dx = x - p.x, dz = z - p.z, r = Math.sqrt(dx * dx + dz * dz);
			if (r > p.length()) {
				continue;
			}
			double a = Math.atan2(dz, dx), e = p.envelope() * (1 - r / p.length());
			if (wrap(a - p.warm) > 0 && wrap(a - p.cold) < 0) {
				off += 4 * e;
			} else if (wrap(a - p.cold) > 0 && wrap(a - p.cold) < 1.6) {
				off -= 5 * e;
			}
		}
		return off - 3 * precip(x, z) - 12 * blizzard(x, z);
	}
}
