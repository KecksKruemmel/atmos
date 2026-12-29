package de.keckskruemmel.atmos.sim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The settings as files. Every world has its own serverconfig/atmos.toml, which always matches the
 * settings menu. config/atmos.toml holds the values a new world starts with.
 */
public final class Config {
	private static final Logger LOG = LoggerFactory.getLogger("atmos");
	private static final String[] LEVELS = {"off", "mild", "realistic"};
	private static final int[] DEFAULTS = new int[Setting.values().length];
	private static MinecraftServer server;
	private static Path file;

	static {
		for (Setting s : Setting.values()) {
			DEFAULTS[s.ordinal()] = s.def;
		}
	}

	private Config() {
	}

	public static void init(Path configDir) {
		Path defaults = configDir.resolve("atmos.toml");
		String head = "# Atmos: Weather, starting values for NEW worlds.\n# Existing worlds use their own file: <world folder>/serverconfig/atmos.toml\n";
		if (!Files.exists(defaults) || read(defaults, DEFAULTS)) {
			write(defaults, head, DEFAULTS);
		}
	}

	static int[] defaults() {
		return DEFAULTS.clone();
	}

	static void tick(MinecraftServer current) {
		if (server != current) {
			open(current);
		}
	}

	/** Reads the file of this world, or creates it from the current settings. */
	public static void open(MinecraftServer current) {
		server = current;
		file = current.getWorldPath(LevelResource.ROOT).resolve("serverconfig").resolve("atmos.toml");
		WeatherState st = WeatherState.get(current.overworld());
		int[] before = st.settings.clone();
		boolean incomplete = !Files.exists(file) || read(file, st.settings);
		if (!Arrays.equals(before, st.settings)) {
			st.setDirty();
		}
		if (incomplete) {
			save(st);
		}
	}

	public static void close() {
		server = null;
		file = null;
	}

	static void save(WeatherState st) {
		if (file != null) {
			write(file, "# Atmos: Weather, settings of this world.\n# After editing: restart the server or run /atmos reload\n", st.settings);
		}
	}

	/** Returns true if a setting is missing, for example after an update of the mod. */
	private static boolean read(Path path, int[] out) {
		boolean[] seen = new boolean[out.length];
		try {
			for (String raw : Files.readAllLines(path)) {
				String line = raw.split("#", 2)[0].trim();
				if (line.isEmpty()) {
					continue;
				}
				String[] pair = line.split("=", 2);
				Setting s = setting(pair[0].trim());
				int value = s == null || pair.length < 2 ? -1 : parse(s, pair[1].trim().replace("\"", "").toLowerCase(Locale.ROOT));
				if (s != null) {
					seen[s.ordinal()] = true;
				}
				if (value < 0) {
					LOG.warn("Ignoring line in {}: {}", path, line);
				} else {
					out[s.ordinal()] = value;
				}
			}
		} catch (IOException e) {
			LOG.warn("Could not read {}", path, e);
			return false;
		}
		for (boolean b : seen) {
			if (!b) {
				return true;
			}
		}
		return false;
	}

	private static Setting setting(String key) {
		for (Setting s : Setting.values()) {
			if (s.key().equals(key)) {
				return s;
			}
		}
		return null;
	}

	private static int parse(Setting s, String text) {
		for (int v = 0; v <= s.max; v++) {
			if (text(s, v).equals(text)) {
				return v;
			}
		}
		if (s == Setting.SEASON_LENGTH) {
			return -1;
		}
		return switch (text) {
			case "false", "off", "0" -> 0;
			case "true", "on" -> s.max;
			case "1" -> 1;
			case "2" -> s.max >= 2 ? 2 : -1;
			default -> -1;
		};
	}

	private static String text(Setting s, int value) {
		if (s == Setting.SEASON_LENGTH) {
			return String.valueOf(Season.DAYS[value]);
		}
		return s.max == 1 ? String.valueOf(value > 0) : LEVELS[value];
	}

	private static void write(Path path, String head, int[] values) {
		StringBuilder out = new StringBuilder(head);
		for (Setting s : Setting.values()) {
			String value = text(s, values[s.ordinal()]);
			out.append("\n# ").append(s == Setting.SEASON_LENGTH ? "in-game days: 4, 8, 16 or 32" : s.max == 1 ? "true or false" : "off, mild or realistic")
					.append(" (default ").append(text(s, s.def)).append(")\n");
			out.append(s.key()).append(" = ").append(s.max == 2 ? '"' + value + '"' : value).append('\n');
		}
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, out);
		} catch (IOException e) {
			LOG.warn("Could not write {}", path, e);
		}
	}
}
