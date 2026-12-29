package de.keckskruemmel.atmos;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.keckskruemmel.atmos.sim.Hurricane;
import de.keckskruemmel.atmos.sim.PressureSystem;
import de.keckskruemmel.atmos.sim.NetherWeather;
import de.keckskruemmel.atmos.sim.Season;
import de.keckskruemmel.atmos.sim.Config;
import de.keckskruemmel.atmos.sim.Setting;
import de.keckskruemmel.atmos.sim.Snapshot;
import de.keckskruemmel.atmos.sim.StormCell;
import de.keckskruemmel.atmos.sim.Storms;
import de.keckskruemmel.atmos.sim.Tornado;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.sim.WeatherState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class AtmosCommand {
	private AtmosCommand() {
	}

	static void register(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("atmos")
				.then(Commands.literal("status").executes(AtmosCommand::status))
				.then(sky("tornado")
						.executes(c -> tornado(c, -1))
						.then(Commands.argument("ef", IntegerArgumentType.integer(0, 5)).executes(c -> tornado(c, IntegerArgumentType.getInteger(c, "ef")))))
				.then(sky("storm").executes(c -> storm(c, false)))
				.then(sky("supercell").executes(c -> storm(c, true)))
				.then(sky("front").executes(AtmosCommand::front))
				.then(sky("high").executes(AtmosCommand::high))
				.then(sky("blizzard").executes(AtmosCommand::blizzard))
				.then(sky("hurricane")
						.executes(c -> hurricane(c, -1))
						.then(Commands.argument("category", IntegerArgumentType.integer(0, 5)).executes(c -> hurricane(c, IntegerArgumentType.getInteger(c, "category")))))
				.then(op("clear").executes(AtmosCommand::clear))
				.then(season())
				.then(nether())
				.then(op("destruction").then(Commands.argument("on", BoolArgumentType.bool()).executes(c -> setting(c, true))))
				.then(op("repair").then(Commands.argument("on", BoolArgumentType.bool()).executes(c -> setting(c, false))))
				.then(set())
				.then(op("reload").executes(c -> {
					Config.open(c.getSource().getServer());
					c.getSource().sendSuccess(() -> Component.translatable("atmos.command.reload"), true);
					return 1;
				})));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> season() {
		LiteralArgumentBuilder<CommandSourceStack> season = Commands.literal("season").executes(c -> {
			c.getSource().sendSuccess(() -> seasonText(overworld(c)), false);
			return 1;
		});
		for (int i = 0; i < Season.NAMES.length; i++) {
			int k = i;
			season.then(op(Season.NAMES[i]).executes(c -> {
				ServerLevel level = overworld(c);
				WeatherState st = WeatherState.get(level);
				int days = Season.DAYS[st.get(Setting.SEASON_LENGTH)];
				st.seasonShift = k * days - days / 2.0 - level.getDayTime() / 24000.0 + 0.01;
				st.setDirty();
				Season.serverYear = Season.year(st, level.getDayTime());
				c.getSource().sendSuccess(() -> seasonText(level), true);
				return 1;
			}));
		}
		return season;
	}

	private static LiteralArgumentBuilder<CommandSourceStack> nether() {
		LiteralArgumentBuilder<CommandSourceStack> nether = op("nether");
		for (int i = 0; i < NetherWeather.NAMES.length; i++) {
			int k = i;
			nether.then(Commands.literal(NetherWeather.NAMES[i]).executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				if (p.level().dimension() != net.minecraft.world.level.Level.NETHER) {
					c.getSource().sendFailure(Component.translatable("atmos.command.nether.not_here"));
					return 0;
				}
				NetherWeather.Storm s = NetherWeather.spawn(k, p.getX(), p.getZ(), p.getRandom());
				s.age = s.life / 5;
				s.vx = s.vz = 0;
				c.getSource().sendSuccess(() -> Component.translatable("atmos.command.nether", Component.translatable("atmos.nether." + NetherWeather.NAMES[k])), true);
				return 1;
			}));
		}
		return nether;
	}

	private static Component seasonText(ServerLevel level) {
		WeatherState st = WeatherState.get(level);
		float year = Season.year(st, level.getDayTime());
		if (year < 0) {
			return Component.translatable("atmos.command.season.off");
		}
		int days = Season.DAYS[st.get(Setting.SEASON_LENGTH)];
		return Component.translatable("atmos.command.season", Component.translatable("atmos.season." + Season.NAMES[Season.of(year)]),
				Season.day(year, days), days);
	}

	private static LiteralArgumentBuilder<CommandSourceStack> set() {
		LiteralArgumentBuilder<CommandSourceStack> set = op("set");
		for (Setting s : Setting.values()) {
			set.then(Commands.literal(s.key()).then(Commands.argument("level", IntegerArgumentType.integer(0, s.max)).executes(c -> {
				int level = IntegerArgumentType.getInteger(c, "level");
				WeatherState.get(overworld(c)).set(s, level);
				c.getSource().sendSuccess(() -> Component.translatable("atmos.command.set", Component.translatable("atmos.setting." + s.key()), level), true);
				return 1;
			})));
		}
		return set;
	}

	private static LiteralArgumentBuilder<CommandSourceStack> op(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
	}

	/** A command that needs the overworld weather to be switched on. */
	private static LiteralArgumentBuilder<CommandSourceStack> sky(String name) {
		LiteralArgumentBuilder<CommandSourceStack> command = op(name);
		return command.requires(command.getRequirement().and(s -> WeatherState.get(s.getServer().overworld()).on(Setting.OVERWORLD_WEATHER)));
	}

	private static Component onOff(boolean on) {
		return Component.translatable(on ? "atmos.on" : "atmos.off");
	}

	private static ServerLevel overworld(CommandContext<CommandSourceStack> c) {
		return c.getSource().getServer().overworld();
	}

	private static int status(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = overworld(c);
		WeatherState st = WeatherState.get(level);
		Snapshot s = st.snapshot(level.getGameTime(), 0);
		double[] w = s.wind(p.getX(), p.getZ());
		double precip = s.precip(p.getX(), p.getZ());
		Component text = Component.translatable("atmos.command.status",
				WeatherManager.describe(precip, false, s.thunder(p.getX(), p.getZ())), String.format("%.0f", s.pressure(p.getX(), p.getZ())),
				WeatherManager.compass(-w[0], -w[1]), String.format("%.0f", Math.sqrt(w[0] * w[0] + w[1] * w[1])),
				st.systems.size(), st.cells.size(), st.tornados.size(), onOff(st.on(Setting.DESTRUCTION)), onOff(st.on(Setting.REPAIR)));
		c.getSource().sendSuccess(() -> text, false);
		return 1;
	}

	private static StormCell upwindCell(CommandContext<CommandSourceStack> c, boolean supercell) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = overworld(c);
		WeatherState st = WeatherState.get(level);
		Snapshot s = st.snapshot(level.getGameTime(), 0);
		double[] w = s.wind(p.getX(), p.getZ());
		double len = Math.sqrt(w[0] * w[0] + w[1] * w[1]) + 0.01;
		StormCell cell = WeatherManager.spawnCell(st, s, p.getX() - w[0] / len * 350, p.getZ() - w[1] / len * 350, supercell, level.random);
		cell.age = cell.life / 4;
		return cell;
	}

	private static int tornado(CommandContext<CommandSourceStack> c, int ef) throws CommandSyntaxException {
		ServerLevel level = overworld(c);
		StormCell cell = upwindCell(c, true);
		Tornado t = WeatherManager.spawnTornado(WeatherState.get(level), cell, ef < 0 ? WeatherManager.randomEf(level.random) : ef, level.random);
		c.getSource().sendSuccess(() -> Component.translatable("atmos.command.tornado", t.ef), true);
		return 1;
	}

	private static int storm(CommandContext<CommandSourceStack> c, boolean supercell) throws CommandSyntaxException {
		upwindCell(c, supercell);
		c.getSource().sendSuccess(() -> Component.translatable(supercell ? "atmos.command.supercell" : "atmos.command.storm"), true);
		return 1;
	}

	private static int front(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = overworld(c);
		PressureSystem low = WeatherManager.spawnLow(WeatherState.get(level), p.getX() - 900, p.getZ() - 500, 30, level.random);
		low.age = low.life / 5;
		c.getSource().sendSuccess(() -> Component.translatable("atmos.command.front"), true);
		return 1;
	}

	private static int high(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = overworld(c);
		PressureSystem high = WeatherManager.spawnHigh(WeatherState.get(level), p.getX(), p.getZ(), level.random);
		high.age = high.life / 4;
		c.getSource().sendSuccess(() -> Component.translatable("atmos.command.high"), true);
		return 1;
	}

	private static int blizzard(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = overworld(c);
		WeatherState st = WeatherState.get(level);
		double[] w = st.snapshot(level.getGameTime(), 0).wind(p.getX(), p.getZ());
		double len = Math.sqrt(w[0] * w[0] + w[1] * w[1]) + 0.01;
		var b = Storms.spawnBlizzard(st, p.getX(), p.getZ(), w[0] / len * 0.03, w[1] / len * 0.03, 500, 1, 12000, level.random);
		b.age = b.life / 10;
		c.getSource().sendSuccess(() -> Component.translatable("atmos.command.blizzard"), true);
		return 1;
	}

	private static int hurricane(CommandContext<CommandSourceStack> c, int category) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = overworld(c);
		double[] sea = Storms.offshore(level, p.getX(), p.getZ());
		if (sea == null) {
			c.getSource().sendFailure(Component.translatable("atmos.command.no_ocean"));
			return 0;
		}
		int cat = category < 0 ? 1 + level.random.nextInt(5) : category;
		double dx = p.getX() - sea[0], dz = p.getZ() - sea[1], d = Math.sqrt(dx * dx + dz * dz) + 0.01;
		Storms.spawnHurricane(WeatherState.get(level), sea[0], sea[1], dx / d * 0.2, dz / d * 0.2, Hurricane.TYPICAL[cat], Hurricane.TYPICAL[cat], level.random);
		String distance = String.format("%.0f", d);
		Component where = WeatherManager.compass(-dx, -dz);
		c.getSource().sendSuccess(() -> cat == 0 ? Component.translatable("atmos.command.tropical_storm", distance, where)
				: Component.translatable("atmos.command.hurricane", cat, distance, where), true);
		return 1;
	}

	private static int clear(CommandContext<CommandSourceStack> c) {
		WeatherManager.clear(WeatherState.get(overworld(c)));
		NetherWeather.clear();
		c.getSource().sendSuccess(() -> Component.translatable("atmos.command.clear"), true);
		return 1;
	}

	private static int setting(CommandContext<CommandSourceStack> c, boolean destruction) {
		WeatherState st = WeatherState.get(overworld(c));
		boolean on = BoolArgumentType.getBool(c, "on");
		st.set(destruction ? Setting.DESTRUCTION : Setting.REPAIR, on ? 1 : 0);
		String key = (destruction ? "atmos.command.destruction." : "atmos.command.repair.") + (on ? "on" : "off");
		c.getSource().sendSuccess(() -> Component.translatable(key), true);
		return 1;
	}
}
