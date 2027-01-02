package de.keckskruemmel.atmos.sim;

import java.util.Locale;

public enum Setting {
	TORNADOS(1, 1),
	DESTRUCTION(1, 1),
	REPAIR(0, 1),
	HAIL(2, 2),
	FOG(1, 1),
	BLIZZARD(2, 2),
	HURRICANES(1, 1),
	STORM_SURGE(1, 1),
	VILLAGER_FLIGHT(1, 1),
	SEASONS(1, 1),
	SEASON_LENGTH(1, 3),
	NETHER_WEATHER(2, 2),
	OVERWORLD_WEATHER(1, 1),
	HURRICANE_WIND(1, 1);

	public final int def, max;

	Setting(int def, int max) {
		this.def = def;
		this.max = max;
	}

	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public int clamp(int value) {
		return Math.max(0, Math.min(max, value));
	}
}
