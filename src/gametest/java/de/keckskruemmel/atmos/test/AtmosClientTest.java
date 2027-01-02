package de.keckskruemmel.atmos.test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.block.ShelterSignBlock;
import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import de.keckskruemmel.atmos.block.HailBlock;
import de.keckskruemmel.atmos.client.AtmosFog;
import de.keckskruemmel.atmos.client.BlizzardRenderer;
import de.keckskruemmel.atmos.client.ClientWeather;
import de.keckskruemmel.atmos.client.HailClient;
import de.keckskruemmel.atmos.client.RadarScreen;
import de.keckskruemmel.atmos.client.RainRenderer;
import de.keckskruemmel.atmos.client.SettingsScreen;
import de.keckskruemmel.atmos.client.StormClient;
import de.keckskruemmel.atmos.net.SettingsChangePayload;
import de.keckskruemmel.atmos.sim.NetherWeather;
import de.keckskruemmel.atmos.sim.NetherEffects;
import de.keckskruemmel.atmos.sim.Season;
import de.keckskruemmel.atmos.sim.Setting;
import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.sim.Blizzard;
import de.keckskruemmel.atmos.sim.FogModel;
import de.keckskruemmel.atmos.sim.Front;
import de.keckskruemmel.atmos.sim.HailEffects;
import de.keckskruemmel.atmos.sim.Hurricane;
import de.keckskruemmel.atmos.sim.HurricaneEffects;
import de.keckskruemmel.atmos.sim.HurricaneWind;
import de.keckskruemmel.atmos.sim.PressureSystem;
import de.keckskruemmel.atmos.sim.Snapshot;
import de.keckskruemmel.atmos.sim.StormCell;
import de.keckskruemmel.atmos.sim.StormSurge;
import de.keckskruemmel.atmos.sim.Tornado;
import de.keckskruemmel.atmos.sim.WeatherManager;
import de.keckskruemmel.atmos.sim.WeatherState;
import de.keckskruemmel.atmos.world.GarageShelterFeature;
import de.keckskruemmel.atmos.world.HouseShelterFeature;
import de.keckskruemmel.atmos.world.ShelterAlarm;
import de.keckskruemmel.atmos.world.ShelterDoors;
import de.keckskruemmel.atmos.world.StormCellarFeature;
import de.keckskruemmel.atmos.world.Villages;
import de.keckskruemmel.atmos.world.VillageShelterFeature;
import de.keckskruemmel.atmos.item.WeatherRadioItem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

public class AtmosClientTest implements FabricClientGameTest {
	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}

	private static void fieldLogic() {
		PressureSystem low = new PressureSystem();
		low.low = true;
		low.strength = 25;
		low.radius = 1500;
		low.life = 30000;
		low.age = 12000;
		low.warm = 0.35;
		low.cold = 1.95;
		Snapshot s = new Snapshot(List.of(low), List.of(), 0, 0);
		var cold = s.fronts.get(0).stream().filter(f -> f.type() == 0).findFirst().orElseThrow();
		double onFront = s.precip(cold.xs()[3], cold.zs()[3]);
		check(onFront > 0.12, "cold front brings rain, got " + onFront);
		check(s.precip(6000, 6000) < 0.01, "far away stays dry");
		check(s.pressure(0, 0) < 995, "pressure drops in the low");
		check(s.wind(1000, 0)[1] < 0, "wind turns counterclockwise around a low");
		hailLogic();
		fogLogic(s);
		blizzardLogic();
		hurricaneLogic();
		check(WeatherManager.compassKey(1, 0).equals("e") && WeatherManager.compassKey(0, -1).equals("n"), "compass");
		JsonObject en = lang("en_us"), de = lang("de_de");
		check(en.keySet().equals(de.keySet()), "en_us and de_de have the same keys: " + symmetricDifference(en.keySet(), de.keySet()));
	}

	private static void checkKeys(JsonObject en, Component c) {
		if (c.getContents() instanceof TranslatableContents t) {
			check(en.has(t.getKey()), "radar key translated: " + t.getKey());
			for (Object a : t.getArgs()) {
				if (a instanceof Component ac) {
					checkKeys(en, ac);
				}
			}
		}
	}

	private static JsonObject lang(String code) {
		try (var in = AtmosClientTest.class.getResourceAsStream("/assets/atmos/lang/" + code + ".json")) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Set<String> symmetricDifference(Set<String> a, Set<String> b) {
		Set<String> d = new TreeSet<>(a);
		d.addAll(b);
		d.removeIf(k -> a.contains(k) && b.contains(k));
		return d;
	}

	private static int countPlanks(ServerLevel level, BlockPos c) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -1, -6), c.offset(6, 8, 6))) {
			if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) {
				n++;
			}
		}
		return n;
	}

	private static void measure(Minecraft mc, double[] last, double[] jump) {
		if (ClientWeather.tornados.isEmpty()) {
			return;
		}
		var t = ClientWeather.tornados.get(0);
		double x = ClientWeather.x(t, 1), z = ClientWeather.z(t, 1), y = ClientWeather.ground(t, 1);
		double raw = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
		if (!Double.isNaN(last[0])) {
			jump[0] = Math.max(jump[0], Math.abs(y - last[0]));
			jump[1] = Math.max(jump[1], Math.hypot(x - last[1], z - last[2]));
			jump[2] = Math.max(jump[2], Math.abs(raw - last[3]));
		}
		last[0] = y;
		last[1] = x;
		last[2] = z;
		last[3] = raw;
	}

	private static void portrait(ClientGameTestContext context, TestSingleplayerContext sp, int ef, int distance) {
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("execute as @p at @p run atmos tornado " + ef);
		int[] view = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			Tornado t = WeatherState.get(level).tornados.get(0);
			t.age = t.life * 3 / 10;
			int tx = (int) t.x, tz = (int) t.z;
			double len = Math.hypot(t.vx, t.vz) + 1e-6;
			int x = tx + (int) (-t.vz / len * distance), z = tz + (int) (t.vx / len * distance);
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, tx, tz);
			return new int[]{x, ground + 25, z, tx, ground + 45, tz};
		});
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", view[0], view[1], view[2], view[3], view[4], view[5]));
		sp.getClientWorld().waitForChunksRender();
		context.waitTicks(40);
		context.takeScreenshot("atmos_tornado_ef" + ef);
		sp.getServer().runCommand("atmos clear");
	}

	private static void sky(ClientGameTestContext context, TestSingleplayerContext sp) {
		sp.getServer().runCommand("time set 5000");
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("execute as @p at @p run tp @p ~ 120 ~ -60 -25");
		context.waitTicks(110);
		check(context.computeOnClient(mc -> ClientWeather.clouds != null), "client gets a cloud map");
		context.takeScreenshot("atmos_sky_cumulus");
		sp.getServer().runCommand("execute as @p at @p run atmos front");
		context.waitTicks(110);
		double deck = context.computeOnClient(mc -> ClientWeather.cover(0, mc.player.getX(), mc.player.getZ()));
		System.out.println("[atmos-test] deck cover after front " + deck);
		context.takeScreenshot("atmos_sky_front");
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("execute as @p at @p run atmos supercell");
		context.waitTicks(110);
		float[] storm = context.computeOnClient(mc -> ClientWeather.clouds.storms().isEmpty() ? null
				: new float[]{ClientWeather.clouds.storms().get(0).x(), ClientWeather.clouds.storms().get(0).z()});
		check(storm != null, "cloud map lists the supercell");
		sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "execute as @p at @p run tp @p ~ 110 ~ facing %.0f 230 %.0f", storm[0], storm[1]));
		context.waitTicks(20);
		context.takeScreenshot("atmos_sky_storm");
		sp.getServer().runCommand("atmos clear");
	}

	private static void models(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand(String.format("forceload add %d %d %d %d", at.getX() - 8, at.getZ() - 8, at.getX() + 8, at.getZ() + 8));
		BlockPos base = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos b = new BlockPos(at.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()), at.getZ());
			check(b.getY() > level.getMinY() + 2, "model test area is loaded: " + b);
			var player = server.getPlayerList().getPlayers().get(0);
			int dx = 0;
			for (var block : List.of(Atmos.SIREN, Atmos.SIREN_US, Atmos.SIREN_PNEUMATIC)) {
				BlockPos p = b.offset(dx, 0, 0);
				level.setBlockAndUpdate(p, block.defaultBlockState());
				check(level.getBlockEntity(p) instanceof SirenBlockEntity, "siren has a block entity for its head");
				level.getBlockState(p).useWithoutItem(level, player, new BlockHitResult(p.getCenter(), Direction.UP, p, false));
				dx += 2;
			}
			level.setBlockAndUpdate(b.offset(6, 0, 0), Atmos.RADAR.defaultBlockState());
			return b;
		});
		sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %d %.1f facing %d %d %d", base.getX() + 3.5, base.getY() + 2, base.getZ() - 4.5,
				base.getX() + 3, base.getY(), base.getZ()));
		sp.getClientWorld().waitForChunksRender();
		context.waitTicks(80);
		context.takeScreenshot("atmos_models");
		sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f facing %d %d %d", base.getX() + 2.5, base.getY() + 1.2, base.getZ() - 2.2,
				base.getX() + 2, base.getY(), base.getZ()));
		context.waitTicks(20);
		context.takeScreenshot("atmos_models_close");
		sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f facing %d %d %d", base.getX() + 3.5, base.getY() + 1.4, base.getZ() + 3.5,
				base.getX() + 1, base.getY(), base.getZ()));
		context.waitTicks(20);
		context.takeScreenshot("atmos_models_back");
	}

	private static StormCell cell(boolean supercell, double peak, double radius) {
		StormCell c = new StormCell();
		c.supercell = supercell;
		c.peak = peak;
		c.radius = radius;
		c.life = 12000;
		c.age = 3000;
		return c;
	}

	private static void hailLogic() {
		double pea = new Snapshot(List.of(), List.of(cell(false, 0.85, 90)), 0, 0).hail(0, 0);
		double ball = new Snapshot(List.of(), List.of(cell(true, 1.1, 150)), 0, 0).hail(0, 0);
		double weak = new Snapshot(List.of(), List.of(cell(true, 0.85, 150)), 0, 0).hail(0, 0);
		Snapshot sc = new Snapshot(List.of(), List.of(cell(true, 1.1, 150)), 0, 0);
		System.out.println("[atmos-test] hail size pea " + pea + ", weak supercell " + weak + ", strong supercell " + ball + ", edge " + sc.hail(60, 0));
		check(pea >= 0.5 && pea <= 1.0, "ordinary storm hail is pea-sized: " + pea);
		check(ball > 6 && ball <= 6.5, "strong supercell core hail is tennis-ball sized: " + ball);
		check(weak > pea && weak < ball, "weaker supercell drops smaller hail: " + weak);
		check(sc.hail(60, 0) > 0 && sc.hail(60, 0) < ball, "hail gets smaller towards the edge");
		check(sc.hail(700, 0) == 0, "no hail far from the storm");
		check(HailEffects.damage(0.9, false) == 0, "pea-sized hail does no damage");
		check(HailEffects.damage(5, true) < HailEffects.damage(5, false) && HailEffects.damage(5, true) > 0, "a helmet dampens hail");
	}

	private static void fogLogic(Snapshot s) {
		check(FogModel.morning(500) == 1 && FogModel.morning(6000) == 0 && FogModel.morning(13000) == 0, "morning fog only around dawn");
		check(FogModel.morning(23500) > 0.9 && FogModel.morning(3500) < 0.2 && FogModel.morning(4000) == 0, "fog builds before dawn and lifts by late morning");
		double calm = FogModel.morningFog(1, 1, 10, 1), windy = FogModel.morningFog(1, 1, 60, 1);
		check(calm > 0.7 && windy == 0 && FogModel.morningFog(1, 0, 10, 1) == 0 && FogModel.morningFog(1, 1, 10, 0) == 0, "morning fog needs a clear calm night and a valley or water");
		double coast = FogModel.seaFog(1, 2, 20, 0, 1);
		check(coast > 0.5 && FogModel.seaFog(0, 2, 20, 0, 1) == 0 && FogModel.seaFog(1, 80, 20, 0, 1) == 0 && FogModel.seaFog(1, 2, 20, 0.5, 1) == 0, "sea fog needs an ocean upwind, low coast and no rain: " + coast);
		var warm = s.fronts.get(0).stream().filter(f -> f.type() == Front.WARM).findFirst().orElseThrow();
		double along = FogModel.weather(s, warm.xs()[3], warm.zs()[3]);
		System.out.println("[atmos-test] fog along the warm front " + along + ", far away " + FogModel.weather(s, 6000, 6000));
		check(along > 0.15, "fog along the warm front: " + along);
		check(FogModel.weather(s, 6000, 6000) < 0.01, "no fog far from the low");
		check(AtmosFog.visibility(0) >= AtmosFog.CLEAR && AtmosFog.visibility(1) < 40 && AtmosFog.visibility(0.5f) < AtmosFog.visibility(0.2f), "density maps to a visibility in blocks");
	}

	private static void blizzardLogic() {
		Blizzard b = new Blizzard();
		b.radius = 500;
		b.peak = 1;
		b.life = 10000;
		b.age = 5000;
		Snapshot calm = new Snapshot(List.of(), List.of(), 0, 0), s = new Snapshot(List.of(), List.of(), List.of(), List.of(b), 0, 0);
		double[] c = s.clouds(0, 0), w = s.wind(0, 0), w0 = calm.wind(0, 0);
		System.out.println("[atmos-test] blizzard field: strength " + s.blizzard(0, 0) + ", cover " + c[0] + "/" + c[1] + ", wind " + Math.hypot(w[0], w[1])
				+ " (calm " + Math.hypot(w0[0], w0[1]) + "), snow " + s.precip(0, 0) + ", temp " + s.tempOffset(0, 0));
		check(s.blizzard(0, 0) > 0.99 && s.blizzard(600, 0) == 0, "blizzard strength is full in the core and zero outside");
		check(c[0] > 0.99 && c[1] < 0.01, "blizzard sky is a closed deck without cumulus: " + c[0] + "/" + c[1]);
		check(Math.hypot(w[0], w[1]) > Math.hypot(w0[0], w0[1]) + 50, "blizzard adds storm wind");
		check(s.precip(0, 0) > 0.5 && s.tempOffset(0, 0) < -10, "blizzard brings heavy snow and cold air");
		check(StormClient.visibility(1, 2, false) <= 10 && StormClient.visibility(1, 1, false) > 20 && StormClient.visibility(0.01f, 2, false) >= AtmosFog.CLEAR,
				"whiteout of a few blocks on realistic, a snowstorm on mild");
	}

	private static int layers(ServerLevel level, int x0, int x1, int y, int z0, int z1, boolean max) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(x0, y, z0, x1, y, z1)) {
			BlockState s = level.getBlockState(p);
			int l = s.is(Blocks.SNOW) ? s.getValue(SnowLayerBlock.LAYERS) : 0;
			n = max ? Math.max(n, l) : n + l;
		}
		return n;
	}

	private static int frozen(TestSingleplayerContext sp) {
		return sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getTicksFrozen());
	}

	private static void resetFrost(TestSingleplayerContext sp) {
		sp.getServer().runOnServer(server -> {
			var p = server.getPlayerList().getPlayers().get(0);
			p.setTicksFrozen(0);
			p.setHealth(20);
			p.getFoodData().setFoodLevel(10);
		});
	}

	private static boolean campfireLit(ServerLevel level, int x, int y, int z) {
		for (int dy = 1; dy <= 3; dy++) {
			BlockState state = level.getBlockState(new BlockPos(x, y + dy, z));
			if (state.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock) {
				return state.getValue(net.minecraft.world.level.block.CampfireBlock.LIT);
			}
		}
		throw new AssertionError("campfire missing");
	}

	private static void blizzard(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		int x = at.getX(), y = 90, z = at.getZ();
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("time set 6000");
		platform(context, sp, x, y, z);
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d stone", x + 4, y + 1, z - 6, x + 4, y + 3, z + 6));
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x, y + 1, z, x + 14, y + 2, z + 4));
		sp.getServer().runCommand("gamemode survival @a");
		sp.getServer().runCommand("atmos set blizzard 2");
		sp.getServer().runCommand("execute as @p at @p run atmos blizzard");
		sp.getServer().runOnServer(server -> {
			Blizzard b = WeatherState.get(server.overworld()).blizzards.get(0);
			b.vx = b.vz = 0;
			b.life = 40000;
			b.age = 4000;
		});
		resetFrost(sp);
		context.waitTicks(200);
		int cold = frozen(sp);
		float strength = context.computeOnClient(mc -> StormClient.blizzard), vis = context.computeOnClient(mc -> AtmosFog.visibility());
		int quads = context.computeOnClient(mc -> BlizzardRenderer.quads);
		System.out.println("[atmos-test] blizzard: frozen ticks " + cold + ", client strength " + strength + ", visibility " + vis + ", snow quads " + quads);
		check(cold > 100, "a bare player freezes in the blizzard: " + cold);
		check(strength > 0.8f && vis < 20, "whiteout on the client: strength " + strength + ", visibility " + vis);
		check(quads > 0, "blizzard snow is drawn");
		context.takeScreenshot("atmos_blizzard");
		context.waitTicks(120);
		float health = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getHealth());
		check(health < 20, "freezing hurts: " + health);

		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS)));
		resetFrost(sp);
		context.waitTicks(100);
		int leather = frozen(sp);
		sp.getServer().runCommand("item replace entity @p armor.feet with air");
		sp.getServer().runCommand(String.format("setblock %d %d %d stone", x - 1, y + 4, z + 1));
		sp.getServer().runCommand(String.format("setblock %d %d %d campfire", x - 1, y + 1, z + 1));
		context.waitTicks(10);
		resetFrost(sp);
		context.waitTicks(100);
		int fire = frozen(sp);
		sp.getServer().runCommand(String.format("setblock %d %d %d campfire", x - 3, y + 1, z + 3));
		sp.getServer().runCommand(String.format("setblock %d %d %d soul_campfire", x - 3, y + 1, z - 3));
		sp.getServer().runCommand("effect give @p resistance 120 4 true");
		context.waitTicks(900);
		boolean[] lit = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			return new boolean[]{campfireLit(level, x - 3, y, z + 3), campfireLit(level, x - 1, y, z + 1), campfireLit(level, x - 3, y, z - 3)};
		});
		System.out.println("[atmos-test] blizzard campfires lit: open " + lit[0] + ", roofed " + lit[1] + ", soul " + lit[2]);
		check(!lit[0] && lit[1] && lit[2], "only the open campfire is snuffed out");
		for (int[] o : new int[][]{{-1, 1, 1}, {-1, 4, 1}, {-3, 1, 3}, {-3, 1, -3}}) {
			sp.getServer().runCommand(String.format("setblock %d %d %d air", x + o[0], y + o[1], z + o[2]));
		}
		sp.getServer().runCommand("atmos set blizzard 1");
		context.waitTicks(10);
		resetFrost(sp);
		context.waitTicks(100);
		int mild = frozen(sp);
		System.out.println("[atmos-test] blizzard frost with leather " + leather + ", by the campfire " + fire + ", on mild " + mild);
		check(leather == 0 && fire == 0 && mild == 0, "leather, a campfire and the mild level keep the frost off: " + leather + "/" + fire + "/" + mild);

		int[] drift = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			return new int[]{layers(level, x + 5, x + 8, y + 1, z - 6, z + 6, false), layers(level, x, x + 3, y + 1, z - 6, z + 6, false),
					layers(level, x + 5, x + 8, y + 1, z - 6, z + 6, true), WeatherState.get(level).drifts.size()};
		});
		System.out.println("[atmos-test] blizzard drifts: lee " + drift[0] + " layers (max " + drift[2] + "), windward " + drift[1] + ", tracked " + drift[3]);
		check(drift[0] > 2 * drift[1] && drift[2] >= 3, "snow drifts pile up in the lee of the wall: " + drift[0] + " vs " + drift[1] + ", max " + drift[2]);
		check(drift[3] > 0, "drifts in a temperate biome are remembered for melting");
		sp.getServer().runCommand("gamemode creative @a");
		sp.getServer().runCommand("atmos set blizzard 0");
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x + 4, y + 5, z - 12, x + 4, y + 1, z - 2));
		context.waitTicks(160);
		context.takeScreenshot("atmos_blizzard_drifts");
		sp.getServer().runCommand("atmos set blizzard 2");
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x - 680, y + 10, z, x, y + 60, z));
		context.waitTicks(240);
		context.takeScreenshot("atmos_blizzard_sky");
		sp.getServer().runCommand("atmos clear");
		context.waitTicks(300);
		int melted = sp.getServer().computeOnServer(server -> layers(server.overworld(), x + 5, x + 8, y + 1, z - 6, z + 6, false));
		System.out.println("[atmos-test] blizzard drifts after it moved on: lee " + drift[0] + " -> " + melted);
		check(melted < drift[0], "drifts melt once the blizzard is gone: " + drift[0] + " -> " + melted);
		sp.getServer().runCommand("atmos set blizzard " + Setting.BLIZZARD.def);
	}

	private static void hurricaneLogic() {
		Hurricane h = new Hurricane();
		h.wind = h.potential = 230;
		h.eye = 40;
		h.life = 36000;
		double m = h.rmw(), best = 0, at = 0;
		for (double r = 0; r < Hurricane.RADIUS; r += 1) {
			double[] w = h.wind(r, 0);
			double v = Math.hypot(w[0], w[1]);
			if (v > best) {
				best = v;
				at = r;
			}
		}
		double[] eye = h.wind(h.eye * 0.3, 0), wall = h.wind(m, 0), outer = h.wind(400, 0);
		System.out.println("[atmos-test] hurricane wind: eye " + Math.hypot(eye[0], eye[1]) + ", eyewall " + Math.hypot(wall[0], wall[1]) + " at " + m
				+ ", max " + best + " at " + at + ", 400 blocks out " + Math.hypot(outer[0], outer[1]));
		check(Math.abs(at - m) < 3 && Math.abs(best - 230) < 1, "strongest wind in the eyewall: " + best + " at " + at + ", eyewall at " + m);
		check(Math.hypot(eye[0], eye[1]) < 0.1 * best, "calm eye");
		check(Math.hypot(outer[0], outer[1]) < 0.6 * best && Math.hypot(outer[0], outer[1]) > 60, "wind falls off outwards");
		check(wall[1] < 0 && h.wind(0, m)[0] > 0, "hurricane turns counter-clockwise (east side blows north, south side east)");
		int[] cats = {Hurricane.category(118), Hurricane.category(119), Hurricane.category(153), Hurricane.category(154), Hurricane.category(178),
				Hurricane.category(209), Hurricane.category(251), Hurricane.category(252), Hurricane.category(320)};
		check(java.util.Arrays.equals(cats, new int[]{0, 1, 1, 2, 3, 4, 4, 5, 5}), "Saffir-Simpson categories: " + java.util.Arrays.toString(cats));
		check(h.category() == 4, "230 km/h is category 4");
		double r4 = 4 * m, a = h.bandAngle(0, r4, 0);
		double inBand = h.precip(Math.cos(a) * r4, Math.sin(a) * r4, 0), between = h.precip(Math.cos(a + Math.PI / 2) * r4, Math.sin(a + Math.PI / 2) * r4, 0);
		System.out.println("[atmos-test] hurricane rain: eye " + h.precip(0, 0, 0) + ", eyewall " + h.precip(m, 0, 0) + ", band " + inBand + ", between bands " + between);
		check(h.precip(0, 0, 0) < 0.05 && h.precip(m, 0, 0) > 0.8, "dry eye, downpour in the eyewall");
		check(inBand > 0.5 && between < 0.25, "spiral rain bands: " + inBand + " vs " + between);
		double later = h.bandAngle(0, r4, 1000);
		check(later < a, "the bands turn counter-clockwise (angle towards north)");
		Snapshot s = new Snapshot(List.of(), List.of(), List.of(h), List.of(), 0, 0);
		check(s.hurricaneCover(0, 0) < 0.1 && s.hurricaneCover(2 * m, 0) > 0.95 && s.clouds(2 * m, 0)[1] < 0.05, "clear eye, closed overcast around it, no cumulus");
		check(s.precip(m, 0) > 0.8 && Math.hypot(s.wind(m, 0)[0], s.wind(m, 0)[1]) > 200, "the weather field carries the hurricane's rain and wind");
		double deep = s.pressure(0, 0), rim = s.pressure(Hurricane.RADIUS, 0);
		System.out.println("[atmos-test] hurricane pressure: eye " + deep + ", eyewall " + s.pressure(m, 0) + ", rim " + rim);
		check(deep > 890 && deep < 945 && s.pressure(m, 0) > deep && Math.abs(rim - 1013) < 1, "deep low pressure in a category 4 eye: " + deep);
		check(s.thunder(m, 0) > 0.4 && s.thunder(0, 0) < 0.1, "thunder in the eyewall, none in the eye");
		check(s.hurricaneForce(0, 0) == 230, "the eye still counts as part of the storm for the surge");
		Hurricane dying = h.copy();
		dying.wind = 61;
		check(h.presence() == 1 && dying.presence() < 0.02 && dying.precip(m, 0, 0) < 0.02, "a dying hurricane fades out");
		for (int i = 0; i < 2000; i++) {
			double g = HurricaneWind.gust(i * 7, i * 3, i * 5);
			check(g > 0.7 && g < 1.35, "gusts stay in range: " + g);
		}
		check(StormClient.eyewallSight(230, 1, false) < 70 && StormClient.eyewallSight(230, 1, true) > 200 && StormClient.eyewallSight(60, 1, false) >= AtmosFog.CLEAR
				&& StormClient.eyewallSight(230, 0, false) >= AtmosFog.CLEAR, "bad sight only in the eyewall and outside");
		Hurricane pass = h.copy();
		pass.x = -900;
		pass.vx = 0.2;
		List<String> news = new ArrayList<>();
		JsonObject en = lang("en_us");
		int told = 0;
		int[] next = new int[1];
		double eta = pass.arrival(0, 0);
		check(Math.abs(eta - (900 - m) / 0.2) < 1, "arrival time of the eyewall: " + eta);
		for (int t = 0; t < 12000; t += 20) {
			Component c = HurricaneEffects.news(pass.at(t), 0, 0, told, next);
			told = next[0];
			if (c != null) {
				checkKeys(en, c);
				news.add(((TranslatableContents) c.getContents()).getKey().substring("atmos.hurricane.".length()));
			}
		}
		check(news.equals(List.of("coming", "wall", "eye_left", "over")), "a player hears every phase once: " + news);
	}

	private static double drift(ClientGameTestContext context, int ticks) {
		double[] from = context.computeOnClient(mc -> {
			mc.player.getAbilities().flying = false;
			return new double[]{mc.player.getX(), mc.player.getZ()};
		});
		context.waitTicks(ticks);
		return context.computeOnClient(mc -> Math.hypot(mc.player.getX() - from[0], mc.player.getZ() - from[1]));
	}

	/** The wind has to push whatever stands outside, and nothing under a roof. */
	private static void hurricaneForce(ClientGameTestContext context, TestSingleplayerContext sp, int x0, int z0) {
		BlockPos siren = new BlockPos(x0 + 23, 71, z0 - 10);
		sp.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(siren, Atmos.SIREN.defaultBlockState()));
		sp.getServer().runCommand(String.format("tp @p %d 71 %d", x0 + 20, z0 + 10));
		context.waitTicks(10);
		double open = drift(context, 30);
		sp.getServer().runCommand(String.format("fill %d 75 %d %d 75 %d stone", x0 + 16, z0 + 7, x0 + 24, z0 + 15));
		sp.getServer().runCommand(String.format("tp @p %d 71 %d", x0 + 20, z0 + 11));
		context.waitTicks(20);
		double roofed = drift(context, 30);
		sp.getServer().runCommand(String.format("fill %d 75 %d %d 75 %d air", x0 + 16, z0 + 7, x0 + 24, z0 + 15));
		sp.getServer().runCommand("atmos set hurricane_wind 0");
		sp.getServer().runCommand(String.format("tp @p %d 71 %d", x0 + 20, z0 + 10));
		context.waitTicks(40);
		double off = drift(context, 30);
		sp.getServer().runCommand("atmos set hurricane_wind 1");
		sp.getServer().runCommand(String.format("summon cow %d 71 %d {Tags:[\"windy\"]}", x0 + 20, z0 + 10));
		context.waitTicks(60);
		double cow = sp.getServer().computeOnServer(server -> {
			var cows = server.overworld().getEntitiesOfClass(Cow.class, new AABB(x0 - 60, 40, z0 - 60, x0 + 80, 100, z0 + 80), c -> c.getTags().contains("windy"));
			double d = cows.isEmpty() ? -1 : Math.hypot(cows.get(0).getX() - x0 - 20, cows.get(0).getZ() - z0 - 10);
			cows.forEach(c -> c.discard());
			return d;
		});
		boolean alarm = sp.getServer().computeOnServer(server -> server.overworld().getBlockState(siren).getValue(SirenBlock.ACTIVE));
		System.out.println("[atmos-test] hurricane push: open " + open + ", under a roof " + roofed + ", switched off " + off + ", cow " + cow + ", siren " + alarm);
		check(open > 1.2 && roofed < 0.1 && off < 0.1, "wind pushes players outside only: " + open + "/" + roofed + "/" + off);
		check(cow > 1.2, "wind pushes animals: " + cow);
		check(alarm, "siren sounds in hurricane force winds");
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.setBlockAndUpdate(siren, Blocks.AIR.defaultBlockState());
			WeatherState st = WeatherState.get(level);
			Hurricane h = st.hurricanes.get(0);
			double r = h.rmw() * 3;
			Tornado t = HurricaneEffects.spawnTornado(st, st.now(level.getGameTime()), h.x + r, h.z, level.random);
			check(t.ef <= 1 && st.cell(t.cellId) != null, "rain bands bring weak tornadoes");
			st.tornados.clear();
			st.cells.clear();
			System.out.println("[atmos-test] radio: " + WeatherRadioItem.report(level, server.getPlayerList().getPlayers().get(0)).getString());
			JsonObject en = lang("en_us");
			WeatherRadioItem.report(level, server.getPlayerList().getPlayers().get(0)).getSiblings().forEach(c -> checkKeys(en, c));
		});
	}

	private static int water(ServerLevel level, int x0, int x1, int y0, int y1, int z0, int z1, boolean sources) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
			var f = level.getFluidState(p);
			n += !f.isEmpty() && (!sources || f.isSource()) ? 1 : 0;
		}
		return n;
	}

	private static void hurricane(ClientGameTestContext context, TestSingleplayerContext sp) {
		BlockPos sea = sp.getServer().computeOnServer(server -> {
			var found = server.overworld().findClosestBiome3d(b -> b.is(BiomeTags.IS_OCEAN), new BlockPos(0, 63, 0), 2000, 64, 128);
			return found == null ? null : found.getFirst();
		});
		check(sea != null, "natural world has an ocean");
		int x0 = sea.getX() + 37, z0 = sea.getZ() - 16;
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("gamemode creative @a");
		sp.getServer().runCommand("time set 6000");
		sp.getServer().runCommand(String.format("forceload add %d %d %d %d", x0 - 40, z0 - 30, x0 + 40, z0 + 30));
		sp.getServer().runCommand(String.format("tp @p %d 75 %d", x0 + 20, z0));
		context.waitTicks(60);
		sp.getServer().runCommand(String.format("fill %d 63 %d %d 85 %d air", x0 - 24, z0 - 16, x0 - 1, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 63 %d %d 85 %d air", x0, z0 - 16, x0 + 24, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 50 %d %d 62 %d water", x0 - 24, z0 - 16, x0 - 1, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 50 %d %d 62 %d sand", x0, z0 - 16, x0 + 7, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 50 %d %d 62 %d dirt", x0 + 8, z0 - 16, x0 + 15, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 63 %d %d 63 %d grass_block", x0 + 8, z0 - 16, x0 + 15, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 50 %d %d 69 %d dirt", x0 + 16, z0 - 16, x0 + 24, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 70 %d %d 70 %d grass_block", x0 + 16, z0 - 16, x0 + 24, z0 + 16));
		sp.getServer().runCommand(String.format("fill %d 71 %d %d 71 %d oak_leaves[persistent=true]", x0 + 17, z0 - 6, x0 + 23, z0 + 6));
		sp.getServer().runCommand(String.format("tp @p %d 72 %d", x0 + 20, z0 + 10));
		sp.getServer().runCommand("atmos set storm_surge 1");
		sp.getServer().runCommand("atmos set hurricanes 1");
		context.waitTicks(20);
		int dryBefore = sp.getServer().computeOnServer(server -> water(server.overworld(), x0, x0 + 24, 63, 72, z0 - 16, z0 + 16, false));
		check(dryBefore == 0, "test coast is dry before the storm: " + dryBefore);

		sp.getServer().runCommand("execute as @p at @p run atmos hurricane 4");
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			WeatherState st = WeatherState.get(level);
			check(st.hurricanes.size() == 1, "command spawned a hurricane");
			Hurricane h = st.hurricanes.get(0);
			var p = server.getPlayerList().getPlayers().get(0);
			double toward = (p.getX() - h.x) * h.vx + (p.getZ() - h.z) * h.vz;
			System.out.println("[atmos-test] hurricane spawned at " + (int) h.x + " " + (int) h.z + ", category " + h.category() + ", heading " + h.vx + " " + h.vz);
			check(h.category() == 4 && toward > 0, "category 4 hurricane heads for the player");
			check(level.getBiome(BlockPos.containing(h.x, 63, h.z)).is(BiomeTags.IS_OCEAN), "hurricane forms over the ocean");
			h.vx = h.vz = 0;
			h.x = x0 + 8;
			h.z = z0 - h.rmw();
			double rise = StormSurge.rise(level, st.snapshot(level.getGameTime(), 0), x0 + 8, z0);
			System.out.println("[atmos-test] hurricane parked, eye " + h.eye + ", surge rise over the coast " + rise);
			check(rise > 3, "a category 4 eyewall pushes the sea up by blocks: " + rise);
		});
		int flooded = 0, tracked = 0;
		for (int i = 0; i < 8; i++) {
			context.waitTicks(100);
			sp.getServer().runOnServer(server -> WeatherState.get(server.overworld()).hurricanes.forEach(h -> h.wind = Hurricane.TYPICAL[4]));
			flooded = sp.getServer().computeOnServer(server -> water(server.overworld(), x0, x0 + 15, 63, 72, z0 - 16, z0 + 16, true));
			tracked = sp.getServer().computeOnServer(server -> WeatherState.get(server.overworld()).surge.size());
		}
		int high = sp.getServer().computeOnServer(server -> water(server.overworld(), x0 + 17, x0 + 24, 71, 75, z0 - 16, z0 + 16, false));
		int leaves = sp.getServer().computeOnServer(server -> count(server.overworld(), x0 + 20, 70, z0, Blocks.OAK_LEAVES));
		System.out.println("[atmos-test] storm surge: " + flooded + " water sources on the low coast, " + tracked + " remembered, high ground wet " + high + ", leaves " + leaves + "/91");
		check(flooded > 150 && tracked >= flooded, "storm surge floods the low coast: " + flooded + ", remembered " + tracked);
		check(high == 0, "high ground stays dry: " + high);
		check(leaves < 91, "hurricane wind strips leaves: " + leaves);
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			WeatherState st = WeatherState.get(level);
			var tag = WeatherState.TYPE.codec().encodeStart(NbtOps.INSTANCE, st).getOrThrow();
			WeatherState back = WeatherState.TYPE.codec().parse(NbtOps.INSTANCE, tag).getOrThrow();
			check(back.surge.equals(st.surge) && back.hurricanes.size() == 1 && back.hurricanes.get(0).wind == st.hurricanes.get(0).wind,
					"surge water and hurricane survive a save and load");
			Hurricane h = st.hurricanes.get(0);
			BlockPos radar = new BlockPos(x0 + 20, 71, z0 + 10);
			level.setBlockAndUpdate(radar, Atmos.RADAR.defaultBlockState());
			RadarPayload r = WeatherManager.radar(level, radar, 8, true, true);
			int n = r.size(), half = n / 2;
			int ex = (int) Math.floor((h.x - radar.getX()) / 8 + half), ez = (int) Math.floor((h.z - radar.getZ()) / 8 + half);
			int eyeRain = r.precip()[ez * n + ex] & 0xFF, wallRain = r.precip()[ez * n + ex + (int) Math.round(h.rmw() / 8)] & 0xFF;
			System.out.println("[atmos-test] radar: eye " + eyeRain + ", eyewall " + wallRain + ", lines " + r.lines().stream().map(l -> l.text().getString()).toList());
			check(eyeRain < 30 && wallRain > 150, "radar shows the dry eye and the eyewall: " + eyeRain + "/" + wallRain);
			check(r.markers().stream().anyMatch(m -> m.kind() == RadarPayload.HURRICANE), "radar marks the hurricane");
			JsonObject en = lang("en_us");
			r.lines().forEach(l -> checkKeys(en, l.text()));
			r.markers().forEach(m -> checkKeys(en, m.label()));
			ServerPlayNetworking.send(server.getPlayerList().getPlayers().get(0), r);
		});
		context.waitForScreen(RadarScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("atmos_hurricane_radar");
		context.setScreen(() -> null);
		sp.getServer().runOnServer(server -> {
			var p = server.getPlayerList().getPlayers().get(0);
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
		});
		sp.getServer().runCommand(String.format("tp @p %d 76 %d facing %d 63 %d", x0 + 26, z0 + 18, x0 + 6, z0));
		context.waitTicks(30);
		context.takeScreenshot("atmos_hurricane_surge");
		hurricaneForce(context, sp, x0, z0);
		sp.getServer().runCommand(String.format("tp @p %d 72 %d facing %d 68 %d", x0 + 21, z0, x0 - 20, z0 - 6));
		context.waitTicks(6);
		context.takeScreenshot("atmos_hurricane_eyewall");
		sp.getServer().runOnServer(server -> {
			var p = server.getPlayerList().getPlayers().get(0);
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
		});
		double[] c = sp.getServer().computeOnServer(server -> {
			Hurricane h = WeatherState.get(server.overworld()).hurricanes.get(0);
			return new double[]{h.x, h.z, h.eye};
		});
		check(context.computeOnClient(mc -> !StormClient.hurricanes(0).isEmpty() && ClientWeather.clouds != null), "client gets the hurricane and the cloud map");
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.0f 240 %.0f facing %.0f 200 %.0f", c[0], c[1] + 430, c[0], c[1]));
		context.waitTicks(110);
		context.takeScreenshot("atmos_hurricane_outside");
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.0f 90 %.0f facing %.0f 250 %.0f", c[0], c[1], c[0] + c[2] * 1.4, c[1]));
		context.waitTicks(40);
		context.takeScreenshot("atmos_hurricane_eye");
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.0f 470 %.0f facing %.0f 0 %.0f", c[0], c[1] + 1, c[0], c[1]));
		context.waitTicks(40);
		context.takeScreenshot("atmos_hurricane_above");
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.0f 720 %.0f facing %.0f 200 %.0f", c[0], c[1] + 420, c[0], c[1]));
		context.waitTicks(40);
		context.takeScreenshot("atmos_hurricane_space");
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.0f 95 %.0f facing %.0f 190 %.0f", c[0] + 300, c[1] + 60, c[0], c[1]));
		context.waitTicks(200);
		context.takeScreenshot("atmos_hurricane_bands");
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.0f 95 %.0f facing %.0f 150 %.0f", c[0] + 560, c[1] + 60, c[0], c[1]));
		context.waitTicks(200);
		context.takeScreenshot("atmos_hurricane_far");
		sp.getServer().runCommand(String.format("tp @p %d 72 %d", x0 + 20, z0 + 10));
		sp.getServer().runCommand("atmos clear");
		java.util.Set<Long> away = new java.util.HashSet<>();
		int left = Integer.MAX_VALUE, remembered = Integer.MAX_VALUE;
		for (int i = 0; i < 10 && (left > 0 || remembered > 0); i++) {
			away.addAll(sp.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				java.util.Set<Long> chunks = new java.util.HashSet<>();
				for (long packed : WeatherState.get(level).surge) {
					BlockPos p = BlockPos.of(packed);
					if (!level.hasChunkAt(p)) {
						chunks.add(net.minecraft.world.level.ChunkPos.asLong(p));
					}
				}
				chunks.forEach(chunk -> level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk), true));
				return chunks;
			}));
			context.waitTicks(60);
			left = sp.getServer().computeOnServer(server -> water(server.overworld(), x0, x0 + 24, 63, 72, z0 - 16, z0 + 16, false));
			remembered = sp.getServer().computeOnServer(server -> WeatherState.get(server.overworld()).surge.size());
		}
		sp.getServer().runOnServer(server -> away.forEach(chunk -> server.overworld().setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk), false)));
		System.out.println("[atmos-test] storm surge in unloaded chunks: " + away.size() + " chunks loaded again for draining");
		System.out.println("[atmos-test] storm surge after the hurricane: water left on the coast " + left + ", remembered " + remembered);
		check(left == 0 && remembered == 0, "surge water drains completely: " + left + " blocks left, " + remembered + " remembered");
	}

	private static void platform(ClientGameTestContext context, TestSingleplayerContext sp, int x, int y, int z) {
		sp.getServer().runCommand(String.format("forceload add %d %d %d %d", x - 20, z - 20, x + 20, z + 20));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d dirt", x - 16, y - 12, z - 16, x + 16, y - 1, z + 16));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d grass_block", x - 16, y, z - 16, x + 16, y, z + 16));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d air", x - 16, y + 1, z - 16, x + 16, y + 8, z + 16));
		context.waitTicks(20);
	}

	private static void targets(TestSingleplayerContext sp, int x, int y, int z) {
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d air", x - 16, y + 1, z - 16, x + 16, y + 8, z + 16));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d grass_block", x - 16, y, z - 16, x + 16, y, z + 16));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d glass", x - 8, y + 1, z + 6, x + 7, y + 1, z + 6));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d farmland", x - 8, y, z - 6, x + 7, y, z - 6));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d wheat[age=7]", x - 8, y + 1, z - 6, x + 7, y + 1, z - 6));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d oak_leaves[persistent=true]", x - 8, y + 1, z + 10, x + 7, y + 1, z + 10));
	}

	private static int count(ServerLevel level, int x, int y, int z, Block block) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(x - 16, y, z - 16, x + 16, y + 2, z + 16)) {
			n += level.getBlockState(p).is(block) ? 1 : 0;
		}
		return n;
	}

	private static float hailSteps(ClientGameTestContext context, TestSingleplayerContext sp, int steps, Runnable atStep3) {
		float lowest = 20;
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).setHealth(20));
		for (int i = 0; i < steps; i++) {
			context.waitTicks(20);
			if (i == 3) {
				atStep3.run();
			}
			lowest = Math.min(lowest, sp.getServer().computeOnServer(server -> {
				var p = server.getPlayerList().getPlayers().get(0);
				float h = p.getHealth();
				p.setHealth(20);
				return h;
			}));
		}
		return lowest;
	}

	private static int cows(TestSingleplayerContext sp, int x, int y, int z, boolean hurt) {
		return sp.getServer().computeOnServer(server -> (int) server.overworld().getEntitiesOfClass(Cow.class, new AABB(x - 16, y, z - 16, x + 16, y + 4, z + 16))
				.stream().filter(c -> hurt ? c.getHealth() < c.getMaxHealth() : c.isAlive()).count());
	}

	private static void hail(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		int x = at.getX(), y = 90, z = at.getZ();
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("gamemode survival @a");
		sp.getServer().runCommand("time set 6000");
		platform(context, sp, x, y, z);
		targets(sp, x, y, z);
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x, y + 1, z, x, y + 4, z + 20));
		sp.getServer().runCommand(String.format("summon minecraft:cow %d %d %d {NoAI:1b,Tags:[\"atmos_hail\"]}", x + 3, y + 1, z + 2));
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			WeatherState st = WeatherState.get(level);
			StormCell c = WeatherManager.spawnCell(st, st.snapshot(level.getGameTime(), 0), x + 0.5, z + 0.5, true, level.random);
			c.peak = 1.1;
			c.radius = 150;
			c.life = 40000;
			c.age = c.life / 4;
			c.vx = c.vz = 0;
			double size = st.snapshot(level.getGameTime(), 0).hail(x + 0.5, z + 0.5);
			System.out.println("[atmos-test] hail size over the platform " + size);
			check(size > 3, "hail over the supercell core is large: " + size);
		});

		sp.getServer().runCommand("atmos set hail 1");
		float mild = hailSteps(context, sp, 15, () -> {
			context.takeScreenshot("atmos_hail_falling");
			check(context.computeOnClient(mc -> ClientWeather.hail > 3 && HailClient.soundPlaying()), "client sees large hail and plays the rattle");
		});
		int layers = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Atmos.HAIL));
		int glass = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Blocks.GLASS));
		int wheat = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Blocks.WHEAT));
		int leaves = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Blocks.OAK_LEAVES));
		System.out.println("[atmos-test] hail mild: layers=" + layers + " glass=" + glass + " wheat=" + wheat + " leaves=" + leaves + " lowest health=" + mild + " hurt cows=" + cows(sp, x, y, z, true));
		check(layers > 100, "hail piles up as a layer on mild: " + layers);
		check(glass == 16 && wheat == 16 && leaves == 16, "mild hail breaks nothing: " + glass + "/" + wheat + "/" + leaves);
		check(mild == 20 && cows(sp, x, y, z, true) == 0, "mild hail hurts nobody: " + mild);
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x, y + 1, z, x + 1, y - 1, z + 1));
		context.waitTicks(10);
		context.takeScreenshot("atmos_hail_layer");

		targets(sp, x, y, z);
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x, y + 1, z, x, y + 4, z + 20));
		sp.getServer().runCommand("atmos set hail 2");
		float real = hailSteps(context, sp, 15, () -> {
		});
		int glass2 = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Blocks.GLASS));
		int wheat2 = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Blocks.WHEAT));
		int leaves2 = sp.getServer().computeOnServer(server -> count(server.overworld(), x, y, z, Blocks.OAK_LEAVES));
		System.out.println("[atmos-test] hail realistic: glass=" + glass2 + " wheat=" + wheat2 + " leaves=" + leaves2 + " lowest health=" + real + " cows alive=" + cows(sp, x, y, z, false));
		check(glass2 < 16 && wheat2 < 16 && leaves2 < 16, "realistic hail breaks glass, crops and leaves: " + glass2 + "/" + wheat2 + "/" + leaves2);
		check(real < 20, "an unprotected player is hurt: " + real);
		check(cows(sp, x, y, z, true) > 0 || cows(sp, x, y, z, false) == 0, "the cow under open sky is hurt");
		context.takeScreenshot("atmos_hail_damage");

		sp.getServer().runOnServer(server -> {
			var p = server.getPlayerList().getPlayers().get(0);
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			DamageSource source = new DamageSource(server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(HailEffects.DAMAGE));
			check(source.getLocalizedDeathMessage(p).getContents() instanceof TranslatableContents t && t.getKey().equals("death.attack.atmos.hail"), "hail has its own death message");
		});
		float helmet = hailSteps(context, sp, 15, () -> {
		});
		int worn = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getItemBySlot(EquipmentSlot.HEAD).getDamageValue());
		System.out.println("[atmos-test] hail with helmet: lowest health " + helmet + ", helmet damage " + worn);
		check(helmet >= 18 && worn > 0, "a helmet dampens hail and wears: health " + helmet + ", damage " + worn);
		sp.getServer().runCommand("item replace entity @p armor.head with air");

		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d stone", x - 1, y + 4, z - 1, x + 1, y + 4, z + 1));
		float roofed = hailSteps(context, sp, 10, () -> {
		});
		check(roofed == 20, "a roof keeps the hail off: " + roofed);
		sp.getServer().runCommand("kill @e[tag=atmos_hail]");

		sp.getServer().runCommand("atmos clear");
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos pos = new BlockPos(x + 12, y + 1, z - 12);
			var rnd = level.random;
			int ice = 0, melted = 0;
			for (int i = 0; i < 800; i++) {
				ice += Block.getDrops(Atmos.HAIL.defaultBlockState(), level, pos, null).stream().mapToInt(ItemStack::getCount).sum();
			}
			check(ice > 120 && ice < 280, "a hail layer gives ice now and then: " + ice + " of 800");
			for (int run = 0; run < 20; run++) {
				level.setBlock(pos, Atmos.HAIL.defaultBlockState().setValue(HailBlock.LAYERS, 2), Block.UPDATE_ALL);
				int ticks = 0;
				while (level.getBlockState(pos).is(Atmos.HAIL) && ticks++ < 200) {
					level.getBlockState(pos).randomTick(level, pos, rnd);
				}
				melted += level.getBlockState(pos).is(Atmos.HAIL) ? 0 : 1;
			}
			System.out.println("[atmos-test] hail: " + ice + " ice from 800 layers, " + melted + "/20 piles melted");
			check(melted == 20, "hail melts in a temperate biome");
			level.setBlock(pos.below(), Blocks.OAK_LEAVES.defaultBlockState(), Block.UPDATE_ALL);
			check(!Atmos.HAIL.defaultBlockState().canSurvive(level, pos), "hail does not lie on leaves");
			level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
			check(Atmos.HAIL.defaultBlockState().canSurvive(level, pos), "hail lies on stone");
		});
		sp.getServer().runCommand("atmos set hail " + Setting.HAIL.def);
	}

	private static void fog(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		int x = at.getX(), y = 90, z = at.getZ();
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("gamemode creative @a");
		platform(context, sp, x, y, z);
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d water", x - 14, y - 1, z - 14, x, y, z + 14));
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x + 1, y + 1, z, x - 20, y + 3, z));
		sp.getServer().runCommand("atmos set fog 1");
		sp.getServer().runCommand("time set 500");
		context.waitTicks(200);
		float density = context.computeOnClient(mc -> ClientWeather.fog);
		float vis = context.computeOnClient(mc -> AtmosFog.visibility());
		System.out.println("[atmos-test] morning fog by the pond: density " + density + ", visibility " + vis + " blocks");
		check(density > 0.1f, "server syncs morning fog by the water: " + density);
		check(vis < 150, "fog lowers the visibility: " + vis);
		context.takeScreenshot("atmos_fog_morning");
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d water", x - 16, y - 1, z - 16, x + 16, y, z + 16));
		sp.getServer().runCommand(String.format("setblock %d %d %d stone", x + 1, y, z));
		context.waitTicks(150);
		float lake = context.computeOnClient(mc -> ClientWeather.fog), lakeVis = context.computeOnClient(mc -> AtmosFog.visibility());
		System.out.println("[atmos-test] morning fog over a lake: density " + lake + ", visibility " + lakeVis + " blocks");
		check(lake > density && lakeVis < vis, "more water means more fog: " + lake + " vs " + density);
		context.takeScreenshot("atmos_fog_lake");
		sp.getServer().runCommand("time set 6000");
		context.waitTicks(200);
		float noon = context.computeOnClient(mc -> ClientWeather.fog), noonVis = context.computeOnClient(mc -> AtmosFog.visibility());
		check(noon == 0 && noonVis >= AtmosFog.CLEAR, "fog is gone at noon: " + noon + ", " + noonVis);
		sp.getServer().runCommand("time set 500");
		context.waitTicks(150);
		check(context.computeOnClient(mc -> ClientWeather.fog) > 0.1f, "fog is back at dawn");
		sp.getServer().runCommand("atmos set fog 0");
		context.waitTicks(200);
		float off = context.computeOnClient(mc -> ClientWeather.fog), offVis = context.computeOnClient(mc -> AtmosFog.visibility());
		System.out.println("[atmos-test] fog setting off: density " + off + ", visibility " + offVis);
		check(off == 0 && offVis >= AtmosFog.CLEAR, "fog setting off: no fog, got " + off + ", " + offVis);
		sp.getServer().runCommand("atmos set fog 1");
		sp.getServer().runCommand("time set 6000");
	}

	private static void rain(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		int x = at.getX(), y = 90, z = at.getZ();
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("gamemode creative @a");
		sp.getServer().runCommand("time set 6000");
		platform(context, sp, x, y, z);
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x, y + 1, z, x + 6, y + 4, z + 20));
		int[] drawn = new int[3];
		float[] level = new float[3];
		double[] peaks = {0.1, 0.25, 0.5};
		String[] names = {"light", "moderate", "heavy"};
		for (int i = 0; i < peaks.length; i++) {
			double peak = peaks[i];
			sp.getServer().runCommand("atmos clear");
			sp.getServer().runOnServer(server -> {
				ServerLevel world = server.overworld();
				WeatherState st = WeatherState.get(world);
				StormCell c = WeatherManager.spawnCell(st, st.snapshot(world.getGameTime(), 0), x + 0.5, z + 0.5, false, world.random);
				c.peak = peak;
				c.radius = 400;
				c.life = 40000;
				c.age = c.life / 4;
				c.vx = c.vz = 0;
			});
			context.waitTicks(160);
			level[i] = context.computeOnClient(mc -> ClientWeather.rain(1f));
			drawn[i] = context.computeOnClient(mc -> RainRenderer.quads);
			context.takeScreenshot("atmos_rain_" + names[i]);
		}
		System.out.println("[atmos-test] rain light/moderate/heavy: intensity " + level[0] + "/" + level[1] + "/" + level[2] + ", quads " + drawn[0] + "/" + drawn[1] + "/" + drawn[2]);
		check(level[0] > 0.1f && level[0] < level[1] && level[1] < level[2], "rain intensity follows the storm: " + level[0] + "/" + level[1] + "/" + level[2]);
		check(drawn[0] > 0 && drawn[0] < drawn[1] && drawn[1] < drawn[2], "denser rain draws more streaks: " + drawn[0] + "/" + drawn[1] + "/" + drawn[2]);
		check(drawn[2] <= 2 * 21 * 21, "rain stays within its quad budget: " + drawn[2]);
		check(context.computeOnClient(mc -> AtmosFog.visibility()) < AtmosFog.CLEAR, "a downpour shortens the view a little");
		sp.getServer().runCommand("atmos clear");
	}

	private static void settings(ClientGameTestContext context, TestSingleplayerContext sp) {
		context.runOnClient(client -> SettingsScreen.request());
		context.waitForScreen(SettingsScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("atmos_settings");
		context.runOnClient(client -> ClientPlayNetworking.send(new SettingsChangePayload(Setting.HAIL.ordinal(), 1)));
		context.waitTicks(10);
		int hail = sp.getServer().computeOnServer(server -> WeatherState.get(server.overworld()).get(Setting.HAIL));
		check(hail == 1, "menu set hail to mild, got " + hail);
		context.runOnClient(client -> ClientPlayNetworking.send(new SettingsChangePayload(Setting.HAIL.ordinal(), Setting.HAIL.def)));
		context.waitTicks(5);
		context.setScreen(() -> null);
		sp.getServer().runOnServer(server -> {
			java.nio.file.Path file = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("serverconfig/atmos.toml");
			try {
				String text = java.nio.file.Files.readString(file);
				check(text.contains("hail = \"realistic\"") && text.contains("overworld_weather = true"), "menu changes end up in the config file");
				java.nio.file.Files.writeString(file, text.replace("overworld_weather = true", "overworld_weather = false").replace("season_length = 8", "season_length = 16")
						.replace("fog = true", "fog = maybe"));
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
		sp.getServer().runCommand("atmos reload");
		context.waitTicks(25);
		sp.getServer().runOnServer(server -> {
			WeatherState st = WeatherState.get(server.overworld());
			check(!st.on(Setting.OVERWORLD_WEATHER) && st.get(Setting.SEASON_LENGTH) == 2 && st.on(Setting.FOG), "config file is read, broken lines are ignored");
			check(st.on(Setting.NETHER_WEATHER) && st.systems.isEmpty() && !st.started, "only the Nether keeps its weather");
		});
		check(!context.computeOnClient(mc -> ClientWeather.active), "client goes back to vanilla weather");
		sp.getServer().runCommand("weather rain");
		context.waitTicks(40);
		check(sp.getServer().computeOnServer(server -> server.overworld().isRaining()), "vanilla rain works again");
		sp.getServer().runCommand("atmos set overworld_weather 1");
		sp.getServer().runCommand("atmos set season_length 1");
		context.waitTicks(25);
		check(context.computeOnClient(mc -> ClientWeather.active), "Atmos weather comes back");
	}

	private static void place(ClientGameTestContext context, TestSingleplayerContext sp, int x, int y, int z, String feature) {
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand(String.format("forceload add %d %d %d %d", x - 20, z - 20, x + 20, z + 20));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d dirt", x - 16, y - 12, z - 16, x + 16, y - 1, z + 16));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d grass_block", x - 16, y, z - 16, x + 16, y, z + 16));
		sp.getServer().runCommand(String.format("fill %d %d %d %d %d %d air", x - 16, y + 1, z - 16, x + 16, y + 8, z + 16));
		sp.getServer().runCommand(String.format("place feature atmos:%s %d %d %d", feature, x, y + 1, z));
		context.waitTicks(40);
	}

	private static void flight(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		int x = at.getX(), z = at.getZ(), y = 90;
		place(context, sp, x, y, z, "storm_cellar");
		BlockPos sign = sp.getServer().computeOnServer(server -> {
			for (BlockPos p : BlockPos.betweenClosed(x - 10, y - 8, z - 10, x + 10, y, z + 10)) {
				if (server.overworld().getBlockState(p).is(Atmos.SHELTER_SIGN)) {
					return p.immutable();
				}
			}
			return null;
		});
		check(sign != null, "storm cellar has a shelter sign");
		BlockPos siren = new BlockPos(x - 12, y + 1, z + 12);
		sp.getServer().runCommand(String.format("setblock %d %d %d atmos:siren", siren.getX(), siren.getY(), siren.getZ()));
		sp.getServer().runCommand(String.format("summon minecraft:villager %d %d %d {Tags:[\"atmos_flight\"]}", x + 12, y + 1, z + 12));
		sp.getServer().runCommand(String.format("summon minecraft:villager %d %d %d {Age:-24000,Tags:[\"atmos_baby\"]}", x + 12, y + 1, z + 9));
		sp.getServer().runCommand(String.format("summon minecraft:iron_golem %d %d %d {Tags:[\"atmos_golem\"]}", x + 10, y + 1, z - 12));
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x - 8, y + 6, z - 8, x, y, z));
		context.waitTicks(20);
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.getBlockState(siren).useWithoutItem(level, server.getPlayerList().getPlayers().get(0),
					new BlockHitResult(siren.getCenter(), Direction.UP, siren, false));
		});
		context.waitTicks(40);
		String state = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			return "siren active " + level.getBlockState(siren).getValue(SirenBlock.ACTIVE) + ", walk target "
					+ villager(level, sign).flatMap(v -> v.getBrain().getMemory(MemoryModuleType.WALK_TARGET)).map(t -> t.getTarget().currentBlockPosition()).orElse(null)
					+ ", sign " + sign;
		});
		System.out.println("[atmos-test] flight start: " + state);
		double best = Double.MAX_VALUE;
		for (int i = 0; i < 40 && best > 36; i++) {
			context.waitTicks(20);
			best = sp.getServer().computeOnServer(server -> villager(server.overworld(), sign)
					.filter(v -> v.getBlockY() <= sign.getY())
					.map(v -> v.blockPosition().distSqr(sign)).orElse(Double.MAX_VALUE).doubleValue());
		}
		System.out.println("[atmos-test] villager to sign distance " + Math.sqrt(best));
		check(best <= 36, "villager is inside the shelter (underground, within 6 of the sign), distance " + Math.sqrt(best));
		int open = sp.getServer().computeOnServer(server -> count(server.overworld(), sign, true));
		check(open > 0, "cellar door opened for the villager");
		sp.getServer().runOnServer(server -> {
			var saved = ShelterDoors.get(server.overworld());
			check(saved.opened.size() == 1, "opened doors are kept in the saved data: " + saved.opened.size());
			var tag = ShelterDoors.TYPE.codec().encodeStart(NbtOps.INSTANCE, saved).getOrThrow();
			var back = ShelterDoors.TYPE.codec().parse(NbtOps.INSTANCE, tag).getOrThrow();
			var was = saved.opened.entrySet().iterator().next();
			check(back.opened.containsKey(was.getKey()) && back.opened.get(was.getKey()).doors.equals(was.getValue().doors)
					&& back.opened.get(was.getKey()).last == was.getValue().last, "opened doors survive a save and load");
		});
		double baby = Double.MAX_VALUE;
		for (int i = 0; i < 40 && baby > 36; i++) {
			context.waitTicks(20);
			baby = sp.getServer().computeOnServer(server -> tagged(server.overworld(), sign, Villager.class, "atmos_baby")
					.map(v -> v.blockPosition().distSqr(sign)).orElse(Double.MAX_VALUE).doubleValue());
		}
		System.out.println("[atmos-test] baby to sign distance " + Math.sqrt(baby));
		check(baby <= 36, "baby villager is in the shelter by the sign, distance " + Math.sqrt(baby));
		BlockPos post = sp.getServer().computeOnServer(server -> ShelterAlarm.post(server.overworld(), sign).pos());
		double golem = Double.MAX_VALUE;
		for (int i = 0; i < 40 && golem > 16; i++) {
			context.waitTicks(20);
			golem = sp.getServer().computeOnServer(server -> tagged(server.overworld(), sign, IronGolem.class, "atmos_golem")
					.map(g -> g.blockPosition().distSqr(post)).orElse(Double.MAX_VALUE).doubleValue());
		}
		System.out.println("[atmos-test] golem to entrance " + post + " distance " + Math.sqrt(golem) + ", sign " + sign);
		check(golem <= 16, "iron golem stands at the shelter entrance, distance " + Math.sqrt(golem));
		context.waitTicks(40);
		BlockPos golemAt = sp.getServer().computeOnServer(server -> tagged(server.overworld(), sign, IronGolem.class, "atmos_golem").map(g -> g.blockPosition()).orElse(post));
		System.out.println("[atmos-test] golem head yaw " + sp.getServer().computeOnServer(server -> tagged(server.overworld(), sign, IronGolem.class, "atmos_golem").map(g -> g.yHeadRot).orElse(0f)));
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", golemAt.getX() + 6, golemAt.getY() + 3, golemAt.getZ() - 6, golemAt.getX(), golemAt.getY() + 1, golemAt.getZ()));
		sp.getClientWorld().waitForChunksRender();
		context.waitTicks(10);
		context.takeScreenshot("atmos_golem_entrance");
		BlockPos eye = sp.getServer().computeOnServer(server -> sign.relative(server.overworld().getBlockState(sign).getValue(ShelterSignBlock.FACING), 4).below());
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", eye.getX(), eye.getY(), eye.getZ(), sign.getX(), sign.getY(), sign.getZ()));
		sp.getClientWorld().waitForChunksRender();
		context.waitTicks(10);
		context.takeScreenshot("atmos_villager_shelter");
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.getBlockState(siren).useWithoutItem(level, server.getPlayerList().getPlayers().get(0),
					new BlockHitResult(siren.getCenter(), Direction.UP, siren, false));
		});
		context.waitTicks(60);
		boolean calm = sp.getServer().computeOnServer(server -> villager(server.overworld(), sign)
				.map(v -> !v.getBrain().hasMemoryValue(MemoryModuleType.HEARD_BELL_TIME)).orElse(false));
		check(calm, "villager let go after the all clear");
		sp.getServer().runCommand("kill @e[tag=atmos_flight]");
		sp.getServer().runCommand("kill @e[tag=atmos_baby]");
		sp.getServer().runCommand("kill @e[tag=atmos_golem]");
		context.waitTicks(240);
		int still = sp.getServer().computeOnServer(server -> count(server.overworld(), sign, true));
		check(still == 0, "cellar door shut again, open hatches: " + still);
		check(sp.getServer().computeOnServer(server -> ShelterDoors.get(server.overworld()).opened.isEmpty()), "saved data forgets the shut doors");
		sp.getServer().runCommand(String.format("setblock %d %d %d air", siren.getX(), siren.getY(), siren.getZ()));
	}

	private static <T extends net.minecraft.world.entity.Entity> java.util.Optional<T> tagged(ServerLevel level, BlockPos sign, Class<T> type, String tag) {
		return level.getEntitiesOfClass(type, new AABB(sign).inflate(60), e -> e.getTags().contains(tag)).stream().findFirst();
	}

	private static java.util.Optional<Villager> villager(ServerLevel level, BlockPos sign) {
		return level.getEntitiesOfClass(Villager.class, new AABB(sign).inflate(40), v -> v.getTags().contains("atmos_flight")).stream().findFirst();
	}

	private static int count(ServerLevel level, BlockPos sign, boolean open) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(sign.offset(-12, -6, -12), sign.offset(12, 8, 12))) {
			BlockState s = level.getBlockState(p);
			if (s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN) == open) {
				n++;
			}
		}
		return n;
	}

	private static void shelter(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at, String feature,
			ResourceKey<LootTable> loot) {
		int x = at.getX(), z = at.getZ(), y = 90;
		place(context, sp, x, y, z, feature);
		BlockPos[] found = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos box = null;
			for (BlockPos p : BlockPos.betweenClosed(x - 14, y - 10, z - 14, x + 14, y, z + 14)) {
				if (level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c && loot.equals(c.getLootTable())) {
					box = p.immutable();
				}
			}
			if (box == null) {
				return new BlockPos[]{null, null};
			}
			BlockPos eye = null;
			for (BlockPos p : BlockPos.betweenClosed(box.offset(-3, 0, -3), box.offset(3, 0, 3))) {
				boolean roofed = !level.getBlockState(p.above(2)).isAir() || !level.getBlockState(p.above(3)).isAir();
				if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && roofed
						&& (eye == null || p.distSqr(box) > eye.distSqr(box))) {
					eye = p.immutable();
				}
			}
			return new BlockPos[]{box, eye};
		});
		check(found[0] != null, feature + " generated with its loot container");
		check(found[1] != null, feature + " has room to stand inside");
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", found[1].getX(), found[1].getY(), found[1].getZ(),
				found[0].getX(), found[0].getY(), found[0].getZ()));
		sp.getClientWorld().waitForChunksRender();
		context.waitTicks(20);
		context.takeScreenshot("atmos_" + feature + "_inside");
		BlockPos back = found[1].offset(found[1].getX() - found[0].getX(), 0, found[1].getZ() - found[0].getZ());
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", found[1].getX(), found[1].getY(), found[1].getZ(),
				back.getX(), back.getY(), back.getZ()));
		context.waitTicks(20);
		context.takeScreenshot("atmos_" + feature + "_inside_back");
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x + 10, y + 7, z + 10, x, y, z));
		context.waitTicks(10);
		context.takeScreenshot("atmos_" + feature + "_outside");
	}

	private record Scan(Map<ResourceKey<LootTable>, List<BlockPos>> containers, int villages) {
		int count(ResourceKey<LootTable> table) {
			return containers.getOrDefault(table, List.of()).size();
		}
	}

	private static void steer(ServerLevel level, BlockPos house) {
		List<Tornado> tornados = WeatherState.get(level).tornados;
		if (tornados.isEmpty()) {
			return;
		}
		Tornado t = tornados.get(0);
		double speed = Math.hypot(t.vx, t.vz) + 1e-6, nx = -t.vz / speed, nz = t.vx / speed;
		double off = (house.getX() + 0.5 - t.x) * nx + (house.getZ() + 0.5 - t.z) * nz;
		double step = Math.max(-2, Math.min(2, off));
		t.x += nx * step;
		t.z += nz * step;
	}

	private static final BlockPos SEED_VILLAGE = new BlockPos(-1072, 0, -864);

	private static final int BATCH = 1;

	private static Scan scan(ClientGameTestContext context, TestSingleplayerContext sp, int cx, int cz, int radius) {
		Map<ResourceKey<LootTable>, List<BlockPos>> containers = new HashMap<>();
		int villages = 0;
		for (int x = cx - radius, z0 = cz - radius; x <= cx + radius; z0 += BATCH) {
			if (z0 > cz + radius) {
				x++;
				z0 = cz - radius - BATCH;
				continue;
			}
			int column = x, from = z0, to = Math.min(cz + radius, z0 + BATCH - 1);
			Scan part = sp.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
				Map<ResourceKey<LootTable>, List<BlockPos>> found = new HashMap<>();
				int v = 0;
				for (int z = from; z <= to; z++) {
					var chunk = level.getChunk(column, z);
					for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
						if (chunk.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity c && c.getLootTable() != null) {
							found.computeIfAbsent(c.getLootTable(), k -> new ArrayList<>()).add(pos);
						}
					}
					for (var start : chunk.getAllStarts().values()) {
						if (start.isValid() && structures.wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) {
							v++;
						}
					}
				}
				return new Scan(found, v);
			});
			part.containers().forEach((k, v) -> containers.computeIfAbsent(k, key -> new ArrayList<>()).addAll(v));
			villages += part.villages();
			context.waitTick();
		}
		return new Scan(containers, villages);
	}

	private static BlockPos local(BlockPos origin, int rotation, int x, int y, int z) {
		return switch (rotation) {
			case 1 -> origin.offset(-z, y, x);
			case 2 -> origin.offset(-x, y, -z);
			case 3 -> origin.offset(z, y, -x);
			default -> origin.offset(x, y, z);
		};
	}

	private static void view(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos eye, BlockPos target, String name) {
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %d.5 %d %d.5 facing %d.5 %d.5 %d.5", eye.getX(), eye.getY(), eye.getZ(),
				target.getX(), target.getY(), target.getZ()));
		sp.getClientWorld().waitForChunksRender();
		context.waitTicks(30);
		context.takeScreenshot(name);
	}

	private static void naturalWorld(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(c -> c.setSeed("2024")).create()) {
			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("difficulty peaceful");
			sp.getServer().runCommand("time set 6000");
			BlockPos village = sp.getServer().computeOnServer(server -> server.overworld().findNearestMapStructure(StructureTags.VILLAGE, SEED_VILLAGE, 8, false));
			check(village != null, "seed has a village near spawn");
			Scan inVillage = scan(context, sp, village.getX() >> 4, village.getZ() >> 4, 24);
			System.out.println("[atmos-test] village near " + village + ": villages=" + inVillage.villages() + " halls=" + inVillage.count(VillageShelterFeature.MEDICAL)
					+ " chests=" + inVillage.count(VillageShelterFeature.LOOT) + " barrels=" + inVillage.count(VillageShelterFeature.SUPPLIES));
			check(inVillage.villages() >= 1, "village start found in the scanned chunks");
			check(inVillage.count(VillageShelterFeature.MEDICAL) == inVillage.villages(), "every village has a shelter: " + inVillage.count(VillageShelterFeature.MEDICAL) + " for " + inVillage.villages());
			check(inVillage.count(VillageShelterFeature.LOOT) == 3 * inVillage.villages(), "village shelter has three supply chests");
			check(inVillage.count(VillageShelterFeature.SUPPLIES) >= 6 * inVillage.villages(), "village shelter has its supply barrels");

			Scan spawn = inVillage;
			int cellars = spawn.count(StormCellarFeature.LOOT), houses = spawn.count(HouseShelterFeature.LOOT), garages = spawn.count(GarageShelterFeature.LOOT);
			System.out.println("[atmos-test] 49x49 chunks around the village: cellars=" + cellars + " houses=" + houses + " garages=" + garages
					+ " villages=" + spawn.villages() + " village halls=" + spawn.count(VillageShelterFeature.MEDICAL));
			check(cellars + houses + garages >= 3, "storm cellars, house shelters and garages generate naturally: " + cellars + "/" + houses + "/" + garages);
			check(spawn.count(VillageShelterFeature.MEDICAL) == spawn.villages(), "every village in the area has a shelter");

			int inside = sp.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				int n = 0;
				for (var table : List.of(StormCellarFeature.LOOT, HouseShelterFeature.LOOT, GarageShelterFeature.LOOT)) {
					for (BlockPos p : spawn.containers().getOrDefault(table, List.of())) {
						n += level.structureManager().getStructureWithPieceAt(p, StructureTags.VILLAGE).isValid() ? 1 : 0;
					}
				}
				return n;
			});
			System.out.println("[atmos-test] small shelter containers inside village pieces: " + inside);
			check(inside == 0, "small shelters stay out of villages, containers inside: " + inside);

			BlockPos medical = inVillage.containers().get(VillageShelterFeature.MEDICAL).get(0);
			List<BlockPos> chests = inVillage.containers().get(VillageShelterFeature.LOOT);
			BlockPos[] frame = sp.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				for (int r = 0; r < 4; r++) {
					BlockPos origin = medical.subtract(local(BlockPos.ZERO, r, 4, -8, 22)).atY(medical.getY() + 8);
					boolean match = true;
					for (int z = 17; z <= 21; z += 2) {
						match &= chests.contains(local(origin, r, 8, -8, z));
					}
					match &= level.getBlockState(local(origin, r, 4, -8, 5)).is(Atmos.RADAR);
					if (match) {
						return new BlockPos[]{origin, new BlockPos(r, 0, 0)};
					}
				}
				return null;
			});
			check(frame != null, "village shelter layout found around its containers");
			BlockPos o = frame[0];
			int r = frame[1].getX();
			boolean clear = sp.getServer().computeOnServer(server -> Villages.free(server.overworld(),
					net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(local(o, r, -2, 0, -9), local(o, r, 2, 2, -6))));
			System.out.println("[atmos-test] village shelter stair opening clear of houses: " + clear);
			check(clear, "village shelter stair opening keeps clear of village pieces");
			sp.getServer().runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", o.getX() - 30, o.getZ() - 30, o.getX() + 30, o.getZ() + 30));
			context.waitTicks(40);
			view(context, sp, local(o, r, -7, -8, 6), local(o, r, 6, -7, 14), "atmos_village_shelter_hall");
			view(context, sp, local(o, r, 5, -8, 14), local(o, r, -4, -7, 6), "atmos_village_shelter_hall_far");
			view(context, sp, local(o, r, 0, -8, 12), local(o, r, 0, -8, 16), "atmos_village_shelter_doors");
			view(context, sp, local(o, r, 0, -8, 1), local(o, r, 0, -7, 8), "atmos_village_shelter_airlock");
			view(context, sp, local(o, r, 7, -8, 21), local(o, r, 4, -7, 18), "atmos_village_shelter_store");
			view(context, sp, local(o, r, -1, -8, 20), local(o, r, 2, -7, 18), "atmos_village_shelter_plant");
			view(context, sp, local(o, r, -6, 9, -20), local(o, r, 0, 0, -9), "atmos_village_shelter_entrance");
			view(context, sp, local(o, r, 0, 40, -10), local(o, r, 0, 0, 8), "atmos_village_shelter_aerial");
			hurricane(context, sp);
		}
	}

	private static void items(ClientGameTestContext context, TestSingleplayerContext sp) {
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("gamemode survival @a");
		sp.getServer().runOnServer(server -> {
			var player = server.getPlayerList().getPlayers().get(0);
			ServerLevel level = server.overworld();
			for (String name : List.of("canned_food", "emergency_ration", "first_aid_kit", "weather_radio")) {
				check(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Atmos.id(name))).isPresent(), "recipe exists: " + name);
			}
			var canned = new ItemStack(Atmos.CANNED_FOOD);
			var ration = new ItemStack(Atmos.EMERGENCY_RATION);
			check(canned.get(DataComponents.FOOD).nutrition() == 6 && !canned.get(DataComponents.FOOD).canAlwaysEat(), "canned food feeds 6 and needs hunger");
			check(ration.get(DataComponents.FOOD).nutrition() == 4 && ration.get(DataComponents.FOOD).canAlwaysEat(), "emergency ration feeds 4 and can always be eaten");

			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Atmos.FIRST_AID_KIT, 2));
			player.setHealth(6f);
			player.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
			player.addEffect(new MobEffectInstance(MobEffects.WITHER, 600));
			var kit = player.getItemInHand(InteractionHand.MAIN_HAND);
			check(kit.use(level, player, InteractionHand.MAIN_HAND).consumesAction() && player.getHealth() == 14f, "first aid kit heals 8: " + player.getHealth());
			check(!player.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.WITHER), "first aid kit removes poison and wither");
			check(player.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1, "first aid kit is used up");
			check(player.getCooldowns().isOnCooldown(player.getItemInHand(InteractionHand.MAIN_HAND)), "first aid kit has a cooldown");
			player.setHealth(player.getMaxHealth());

			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Atmos.WEATHER_RADIO));
			var radio = player.getItemInHand(InteractionHand.MAIN_HAND);
			check(radio.use(level, player, InteractionHand.MAIN_HAND).consumesAction(), "radio use succeeds");
			check(player.getCooldowns().isOnCooldown(radio) && player.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1, "radio has a cooldown and is not consumed");
			var calm = WeatherRadioItem.report(level, player);
			check(calm.getContents() instanceof TranslatableContents t && t.getKey().equals("atmos.radio.weather"), "radio reports the weather without a tornado");
			System.out.println("[atmos-test] radio calm: " + calm.getString());
		});
		sp.getServer().runCommand("execute as @p at @p run atmos tornado 3");
		sp.getServer().runOnServer(server -> {
			var player = server.getPlayerList().getPlayers().get(0);
			Tornado t = WeatherState.get(server.overworld()).tornados.get(0);
			double d = Math.hypot(t.x - player.getX(), t.z - player.getZ());
			var warn = WeatherRadioItem.report(server.overworld(), player);
			System.out.println("[atmos-test] radio warning at " + (int) d + " m: " + warn.getString());
			check(d > WeatherRadioItem.WARN_RANGE || warn.getSiblings().get(0).getContents() instanceof TranslatableContents w && w.getKey().equals("atmos.radio.tornado"),
					"radio warns of a tornado within range");
			check(d > WeatherRadioItem.WARN_RANGE || !(warn.getContents() instanceof TranslatableContents), "warning leads the report");
		});
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("gamemode creative @a");
		sp.getServer().runOnServer(server -> {
			var inv = server.getPlayerList().getPlayers().get(0).getInventory();
			inv.setItem(0, new ItemStack(Atmos.CANNED_FOOD, 8));
			inv.setItem(1, new ItemStack(Atmos.EMERGENCY_RATION, 8));
			inv.setItem(2, new ItemStack(Atmos.FIRST_AID_KIT, 4));
			inv.setItem(3, new ItemStack(Atmos.WEATHER_RADIO));
			inv.setSelectedSlot(3);
		});
		context.waitTicks(10);
		context.takeScreenshot("atmos_items");
	}

	private static void nether(ClientGameTestContext context, TestSingleplayerContext sp) {
		String in = "execute in minecraft:the_nether run ";
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand(in + "forceload add -16 -16 16 16");
		sp.getServer().runCommand(in + "fill -12 99 -12 12 99 12 netherrack");
		sp.getServer().runCommand(in + "fill -12 100 -12 12 112 12 air");
		sp.getServer().runCommand(in + "tp @p 0 100 0 facing 10 104 10");
		context.waitTicks(60);
		sp.getClientWorld().waitForChunksRender();
		for (int k = 0; k < de.keckskruemmel.atmos.sim.NetherWeather.NAMES.length; k++) {
			int kind = k;
			sp.getServer().runCommand("atmos clear");
			context.waitTicks(20);
			sp.getServer().runCommand("execute as @p at @p run atmos nether " + de.keckskruemmel.atmos.sim.NetherWeather.NAMES[k]);
			context.waitTicks(140);
			float strength = context.computeOnClient(mc -> de.keckskruemmel.atmos.client.NetherClient.strength);
			int type = context.computeOnClient(mc -> de.keckskruemmel.atmos.client.NetherClient.type);
			check(type == kind && strength > 0.3f, "nether storm " + kind + " reaches the client: type " + type + ", strength " + strength);
			check(context.computeOnClient(mc -> AtmosFog.visibility()) < AtmosFog.CLEAR, "nether storm " + kind + " closes in the fog");
			context.takeScreenshot("atmos_nether_" + de.keckskruemmel.atmos.sim.NetherWeather.NAMES[k]);
			if (kind == de.keckskruemmel.atmos.sim.NetherWeather.ASH) {
				sp.getServer().runCommand("gamemode survival @a");
				context.waitTicks(45);
				float health = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getHealth());
				context.waitTicks(200);
				check(health == 20 && sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getHealth()) == 20, "an ash storm does not hurt");
				boolean slowed = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).hasEffect(MobEffects.SLOWNESS));
				sp.getServer().runCommand("gamemode creative @a");
				check(slowed, "an ash storm slows a player in the open");
			}
		}
		sp.getServer().runCommand("atmos clear");
		context.waitTicks(20);
		check(context.computeOnClient(mc -> !ClientWeather.active), "no overworld weather in the Nether during Nether storms");
		sp.getServer().runCommand(in + "fill -12 68 -12 12 99 12 air");
		sp.getServer().runCommand(in + "fill -12 67 -12 12 67 12 netherrack");
		sp.getServer().runCommand(in + "fill -12 99 -12 -9 99 12 netherrack");
		sp.getServer().runCommand(in + "tp @p -9 100 0 facing 4 70 0");
		for (String name : new String[] {"embers", "soul"}) {
			sp.getServer().runCommand("execute as @p at @p run atmos nether " + name);
			context.waitTicks(300);
			context.takeScreenshot("atmos_nether_down_" + name);
			sp.getServer().runCommand("atmos clear");
			context.waitTicks(60);
		}
		sp.getServer().runCommand(in + "fill -12 99 -12 12 99 12 netherrack");
		sp.getServer().runCommand(in + "tp @p 0 100 0");
		netherEffects(sp, in);
	}

	private static void netherEffects(TestSingleplayerContext sp, String in) {
		BlockPos mid = new BlockPos(0, 100, 0);
		sp.getServer().runCommand(in + "fill 9 100 -12 9 103 12 oak_planks");
		sp.getServer().runOnServer(server -> {
			var nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
			for (int i = 0; i < 3; i++) {
				nether.setBlockAndUpdate(mid.offset(i * 2 - 4, 0, 0), Blocks.FIRE.defaultBlockState());
			}
			for (int i = 0; i < 100; i++) {
				NetherEffects.spreadFire(nether, mid, nether.random);
			}
			check(count(nether, Blocks.FIRE) == 3, "three fires are not hot enough to spread");
			nether.setBlockAndUpdate(mid.offset(2, 0, 0), Blocks.FIRE.defaultBlockState());
			for (int i = 0; i < 600; i++) {
				NetherEffects.spreadFire(nether, mid, nether.random);
			}
			int fires = count(nether, Blocks.FIRE);
			check(fires > 20 && fires <= 100, "embers let fires spread, with a limit: " + fires);
			check(count(nether, Blocks.OAK_PLANKS) == 100, "the planks still stand");
			for (int z = -12; z <= 12; z++) {
				check(!nether.getBlockState(new BlockPos(8, 100, z)).is(Blocks.FIRE), "no fire next to the planks at z " + z);
			}
			NetherWeather.stopping(server);
			check(count(nether, Blocks.FIRE) == 4, "only the four old fires stay: " + count(nether, Blocks.FIRE));
		});
		sp.getServer().runCommand(in + "fill -12 100 -12 12 103 12 air");
		sp.getServer().runCommand(in + "fill -12 99 -12 12 99 12 crimson_nylium");
		sp.getServer().runCommand(in + "fill -12 98 3 12 98 3 soul_sand");
		sp.getServer().runCommand(in + "fill -12 99 3 12 99 3 nether_wart");
		sp.getServer().runOnServer(server -> {
			var nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
			for (int i = 0; i < 2000; i++) {
				NetherEffects.grow(nether, mid, nether.random);
			}
			check(count(nether, Blocks.CRIMSON_ROOTS) > 5, "spores let roots grow: " + count(nether, Blocks.CRIMSON_ROOTS));
			int grown = 0;
			for (int x = -12; x <= 12; x++) {
				grown += nether.getBlockState(new BlockPos(x, 99, 3)).getValue(net.minecraft.world.level.block.NetherWartBlock.AGE);
			}
			check(grown > 25, "spores let nether wart grow: " + grown);
		});
	}

	private static int count(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.block.Block block) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(-14, 98, -14, 14, 112, 14)) {
			if (level.getBlockState(p).is(block)) {
				n++;
			}
		}
		return n;
	}

	private static void seasons(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		check(Math.abs(Season.shift(0.125f, 0.8f)) < 1e-4 && Season.shift(0.875f, 0.8f) < -0.95f && Season.shift(0.375f, 0.8f) > 0.19f,
				"mid-spring is neutral, midwinter cold, midsummer warm");
		check(Season.shift(0.875f, 0.95f) > -0.45f, "hot biomes feel winter less");
		check(Season.of(0.1f) == Season.SPRING && Season.of(0.8f) == Season.WINTER && Season.day(0.76f, 8) == 1, "season and day");
		int x = at.getX(), y = 90, z = at.getZ();
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("time set 6000");
		platform(context, sp, x, y, z);
		for (int i = -1; i <= 1; i++) {
			sp.getServer().runCommand(String.format("place feature minecraft:oak %d %d %d", x + i * 6, y + 1, z + 12));
		}
		sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", x, y + 2, z, x, y + 4, z + 12));
		float base = sp.getServer().computeOnServer(server -> server.overworld().getBiome(new BlockPos(x, y, z)).value().getBaseTemperature());
		boolean temperate = base > 0.5f && base < 0.9f;

		sp.getServer().runCommand("atmos season autumn");
		for (int i = 0; i < 4; i++) {
			context.waitTicks(15);
			sp.getServer().runOnServer(server -> WeatherState.get(server.overworld()).seasonShift += Season.DAYS[1] * 0.2);
		}
		context.waitTicks(40);
		sp.getClientWorld().waitForChunksRender();
		int leaf = context.computeOnClient(mc -> net.minecraft.client.renderer.BiomeColors.getAverageFoliageColor(mc.level, new BlockPos(x, y + 5, z + 12)));
		int plain = context.computeOnClient(mc -> mc.level.getBiome(new BlockPos(x, y + 5, z + 12)).value().getFoliageColor());
		check(((leaf >> 16) & 255) > ((plain >> 16) & 255) + 40, "autumn leaves turn red and orange: " + Integer.toHexString(plain) + " -> " + Integer.toHexString(leaf));
		context.takeScreenshot("atmos_season_autumn");

		sp.getServer().runCommand("atmos season winter");
		sp.getServer().runOnServer(server -> WeatherState.get(server.overworld()).seasonShift += Season.DAYS[1] * 0.5);
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			WeatherState st = WeatherState.get(level);
			StormCell c = WeatherManager.spawnCell(st, st.snapshot(level.getGameTime(), 0), x + 0.5, z + 0.5, false, level.random);
			c.peak = 0.4;
			c.radius = 400;
			c.life = 40000;
			c.age = c.life / 4;
			c.vx = c.vz = 0;
		});
		context.waitTicks(200);
		float year = context.computeOnClient(mc -> Season.clientYear);
		check(year > 0.8f && year < 0.95f, "client knows it is midwinter: " + year);
		if (temperate) {
			boolean snow = sp.getServer().computeOnServer(server -> server.overworld().precipitationAt(new BlockPos(x, y + 1, z)) == net.minecraft.world.level.biome.Biome.Precipitation.SNOW);
			check(snow, "it snows in an ordinary biome in winter (base " + base + ")");
			check(context.computeOnClient(mc -> mc.level.getBiome(new BlockPos(x, y, z)).value().getPrecipitationAt(new BlockPos(x, y + 1, z), mc.level.getSeaLevel()))
					== net.minecraft.world.level.biome.Biome.Precipitation.SNOW, "the client draws snow, not rain");
		} else {
			System.out.println("[atmos-test] season snow check skipped, biome temperature " + base);
		}
		context.takeScreenshot("atmos_season_winter");

		sp.getServer().runCommand("atmos clear");
		sp.getServer().runOnServer(server -> WeatherState.get(server.overworld()).seasonShift = 0);
		context.waitTicks(20);
		boolean thawed = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos p = new BlockPos(x + 3, y + 1, z - 3);
			level.setBlockAndUpdate(p, Blocks.SNOW.defaultBlockState());
			for (int i = 0; i < 3; i++) {
				Season.thaw(level, p);
			}
			return level.getBlockState(p).isAir();
		});
		check(!temperate || thawed, "snow thaws in spring in an ordinary biome");
		sp.getClientWorld().waitForChunksRender();
		context.takeScreenshot("atmos_season_spring");
	}

	private static void fixes(ClientGameTestContext context, TestSingleplayerContext sp, BlockPos at) {
		WeatherState probe = new WeatherState();
		probe.anchors.add(new double[]{0, 0});
		probe.anchors.add(new double[]{20000, 0});
		probe.group();
		check(probe.regions == 2, "two players 20000 blocks apart are two regions");
		check(!probe.far(20500, 0, 8000) && !probe.far(-500, 0, 8000) && probe.far(10000, 0, 8000), "weather is kept around every player");

		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand(String.format("tp @p %d 120 %d", at.getX(), at.getZ()));
		sp.getClientWorld().waitForChunksRender();
		sp.getServer().runOnServer(server -> WeatherState.get(server.overworld()).quietUntil = 0);
		context.waitTicks(110);
		int seeded = sp.getServer().computeOnServer(server -> {
			var p = server.getPlayerList().getPlayers().get(0);
			return (int) WeatherState.get(server.overworld()).systems.stream().filter(s -> Math.hypot(s.x - p.getX(), s.z - p.getZ()) < 8000).count();
		});
		check(seeded >= 2, "a player without weather nearby gets a low and a high: " + seeded);

		sp.getServer().runCommand("atmos clear");
		sp.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			WeatherState st = WeatherState.get(level);
			var p = server.getPlayerList().getPlayers().get(0);
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p.blockPosition());
			check(level.precipitationAt(top) == net.minecraft.world.level.biome.Biome.Precipitation.NONE, "dry after clear: no precipitation on the server");
			StormCell c = WeatherManager.spawnCell(st, st.snapshot(level.getGameTime(), 0), p.getX(), p.getZ(), false, level.random);
			c.vx = c.vz = 0;
			c.age = c.life / 2;
		});
		context.waitTicks(2);
		boolean wet = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			var p = server.getPlayerList().getPlayers().get(0);
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p.blockPosition());
			BlockPos away = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p.blockPosition().offset(3000, 0, 0));
			return level.precipitationAt(top) != net.minecraft.world.level.biome.Biome.Precipitation.NONE
					&& level.precipitationAt(away) == net.minecraft.world.level.biome.Biome.Precipitation.NONE;
		});
		check(wet, "server knows it rains under the storm and not 3000 blocks away");
		sp.getServer().runCommand("atmos clear");

		BlockPos wall = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos base = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, at.offset(6, 0, 6));
			level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(base.north(), Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, Direction.NORTH));
			level.setBlockAndUpdate(base.above(), Blocks.OAK_DOOR.defaultBlockState());
			level.setBlockAndUpdate(base.above(2), Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF,
					net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
			WeatherState st = WeatherState.get(level);
			st.set(Setting.REPAIR, 1);
			st.repairs.clear();
			WeatherManager.takeForRepair(st, level, base, level.getBlockState(base), level.getGameTime() - 5000);
			check(level.getBlockState(base.north()).isAir() && level.getBlockState(base.above()).isAir() && level.getBlockState(base.above(2)).isAir(),
					"torch and door come down with the block they hang on");
			check(st.repairs.size() == 4, "block, torch and both door halves are remembered: " + st.repairs.size());
			return base;
		});
		context.waitTicks(5);
		int drops = sp.getServer().computeOnServer(server -> server.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new AABB(wall).inflate(4)).size());
		check(drops == 0, "nothing drops when repair keeps the blocks: " + drops);
		context.waitTicks(40);
		boolean back = sp.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			return level.getBlockState(wall).is(Blocks.STONE) && level.getBlockState(wall.north()).is(Blocks.WALL_TORCH)
					&& level.getBlockState(wall.above()).is(Blocks.OAK_DOOR) && level.getBlockState(wall.above(2)).is(Blocks.OAK_DOOR);
		});
		check(back, "repair puts back the block, the torch and the door");
		sp.getServer().runOnServer(server -> WeatherState.get(server.overworld()).set(Setting.REPAIR, 0));

		sp.getServer().runCommand("execute as @p at @p run atmos storm");
		context.waitTicks(40);
		check(context.computeOnClient(mc -> ClientWeather.active), "overworld has client weather");
		sp.getServer().runCommand("execute in minecraft:the_nether run tp @p 0 70 0");
		context.waitTicks(60);
		check(context.computeOnClient(mc -> mc.level.dimension() == net.minecraft.world.level.Level.NETHER && !ClientWeather.active
				&& mc.level.getRainLevel(1) == 0 && ClientWeather.clouds == null), "no overworld weather in the Nether");
		sp.getServer().runCommand(String.format("execute in minecraft:overworld run tp @p %d 120 %d", at.getX(), at.getZ()));
		context.waitTicks(60);
		check(context.computeOnClient(mc -> ClientWeather.active), "weather comes back in the overworld");
		sp.getServer().runCommand("atmos clear");
	}

	private static void radarOnly(ClientGameTestContext context, TestSingleplayerContext sp) {
		sp.getServer().runCommand("atmos clear");
		sp.getServer().runCommand("execute as @p at @p run atmos front");
		sp.getServer().runCommand("execute as @p at @p run atmos storm");
		sp.getServer().runCommand("execute as @p at @p run atmos supercell");
		context.waitTicks(100);
		long base = System.nanoTime();
		context.waitTicks(120);
		System.out.printf("[atmos-test] radar scale none: %.2f ms per frame%n", (System.nanoTime() - base) / 120 / 1e6);
		for (int scale : new int[]{32, 8}) {
			sp.getServer().runOnServer(server -> {
				var player = server.getPlayerList().getPlayers().get(0);
				BlockPos radar = player.blockPosition().offset(2, 0, 0);
				server.overworld().setBlockAndUpdate(radar, Atmos.RADAR.defaultBlockState());
				ServerPlayNetworking.send(player, WeatherManager.radar(server.overworld(), radar, scale, true, true));
			});
			context.waitForScreen(RadarScreen.class);
			context.waitTicks(10);
			long start = System.nanoTime();
			context.waitTicks(120);
			double frameMs = (System.nanoTime() - start) / 120 / 1e6;
			double serverMs = sp.getServer().computeOnServer(server -> {
				var player = server.getPlayerList().getPlayers().get(0);
				long t = System.nanoTime();
				for (int i = 0; i < 10; i++) {
					WeatherManager.radar(server.overworld(), player.blockPosition().offset(2, 0, 0), scale, false, false);
				}
				return (System.nanoTime() - t) / 10 / 1e6;
			});
			System.out.printf("[atmos-test] radar scale %d: %.2f ms per frame, %.2f ms per server update%n", scale, frameMs, serverMs);
			context.takeScreenshot("atmos_radar_" + scale);
			context.setScreen(() -> null);
			context.waitTicks(5);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("ATMOS_SHADERS") != null) {
			return;
		}
		fieldLogic();
		if ("hurricane".equals(System.getenv("ATMOS_ONLY"))) {
			try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(c -> c.setSeed("2024")).create()) {
				hurricane(context, sp);
			}
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("time set 6000");
			if ("radar".equals(System.getenv("ATMOS_ONLY"))) {
				radarOnly(context, sp);
				return;
			}
			if ("nether".equals(System.getenv("ATMOS_ONLY"))) {
				nether(context, sp);
				return;
			}
			sp.getServer().runCommand("atmos clear");
			sp.getServer().runCommand("execute as @p at @p run atmos tornado 3");
			int[] target = sp.getServer().computeOnServer(server -> {
				Tornado t = WeatherState.get(server.overworld()).tornados.get(0);
				return new int[]{(int) (t.x + t.vx * 300), (int) (t.z + t.vz * 300), (int) (t.vx * 1000), (int) (t.vz * 1000)};
			});
			double len = Math.hypot(target[2], target[3]) + 0.01;
			int vx = (int) (-target[3] / len * 45), vz = (int) (target[2] / len * 45);
			sp.getServer().runCommand(String.format("forceload add %d %d %d %d", target[0] - 64, target[1] - 64, target[0] + 64, target[1] + 64));
			sp.getServer().runCommand(String.format("tp @p %d 120 %d facing %d 0 %d", target[0] + vx, target[1] + vz, target[0], target[1]));
			sp.getClientWorld().waitForChunksRender();

			BlockPos house = sp.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				Tornado t = WeatherState.get(level).tornados.get(0);
				int x = (int) (t.x + t.vx * 200), z = (int) (t.z + t.vz * 200);
				BlockPos base = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
				for (BlockPos p : BlockPos.betweenClosed(base.offset(-4, 0, -4), base.offset(4, 4, 4))) {
					boolean wall = Math.abs(p.getX() - x) == 4 || Math.abs(p.getZ() - z) == 4 || p.getY() == base.getY() + 4;
					if (wall) {
						level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
					}
				}
				level.setBlockAndUpdate(base.offset(10, 0, 0), Atmos.SIREN.defaultBlockState());
				level.setBlockAndUpdate(base.offset(10, 0, 2), Atmos.SIREN_US.defaultBlockState());
				level.setBlockAndUpdate(base.offset(10, 0, 4), Atmos.SIREN_PNEUMATIC.defaultBlockState());
				return base;
			});
			int[] eye = sp.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				int x = house.getX() + vx * 3 / 2, z = house.getZ() + vz * 3 / 2;
				return new int[]{x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1, z};
			});
			sp.getServer().runCommand(String.format("tp @p %d %d %d facing %d %d %d", eye[0], eye[1], eye[2], house.getX(), house.getY() + 40, house.getZ()));
			int before = sp.getServer().computeOnServer(server -> countPlanks(server.overworld(), house));
			check(before > 100, "test house built: " + before);
			context.waitTicks(60);
			for (int dz : new int[]{0, 2, 4}) {
				boolean siren = sp.getServer().computeOnServer(server -> server.overworld().getBlockState(house.offset(10, 0, dz)).getValue(SirenBlock.ACTIVE));
				check(siren, "siren " + dz + " sounds when a tornado is near");
			}
			check(context.computeOnClient(mc -> ClientWeather.active && !ClientWeather.tornados.isEmpty()), "client gets tornado sync");
			context.takeScreenshot("atmos_tornado_approach");
			double[] last = {Double.NaN, 0, 0, Double.NaN}, jump = new double[3];
			for (int i = 0; i < 260; i++) {
				context.waitTicks(1);
				context.runOnClient(mc -> measure(mc, last, jump));
				if (i % 10 == 9) {
					sp.getServer().runOnServer(server -> steer(server.overworld(), house));
				}
			}
			System.out.printf("Tornado smoothness: ground %.2f, sideways %.2f, raw ground %.2f blocks per tick%n", jump[0], jump[1], jump[2]);
			check(jump[0] < 1.2 && jump[1] < 3, "tornado glides instead of jumping: " + jump[0] + " / " + jump[1]);
			context.takeScreenshot("atmos_tornado_hit");
			int after = sp.getServer().computeOnServer(server -> countPlanks(server.overworld(), house));
			check(after < before, "tornado damaged the house: " + before + " -> " + after);
			sp.getServer().runCommand("atmos clear");
			context.waitTicks(30);
			boolean quiet = sp.getServer().computeOnServer(server -> !server.overworld().getBlockState(house.offset(10, 0, 0)).getValue(SirenBlock.ACTIVE));
			check(quiet, "siren stops and gives the all-clear once the tornado is gone");
			portrait(context, sp, 5, 230);
			portrait(context, sp, 1, 90);

			sp.getServer().runCommand("execute as @p at @p run atmos front");
			sp.getServer().runCommand("execute as @p at @p run atmos storm");
			sp.getServer().runOnServer(server -> {
				var player = server.getPlayerList().getPlayers().get(0);
				BlockPos radar = house.offset(12, 0, 0);
				server.overworld().setBlockAndUpdate(radar, Atmos.RADAR.defaultBlockState());
				RadarPayload r = WeatherManager.radar(server.overworld(), radar, 32, true, true);
				JsonObject en = lang("en_us");
				for (RadarPayload.Line l : r.lines()) {
					if (l.text().getContents() instanceof TranslatableContents) {
						checkKeys(en, l.text());
					} else {
						check(l.text().getString().isEmpty(), "radar line is translatable: " + l.text().getString());
					}
				}
				for (RadarPayload.Marker m : r.markers()) {
					checkKeys(en, m.label());
				}
				var buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
				RadarPayload.CODEC.encode(buf, r);
				RadarPayload back = RadarPayload.CODEC.decode(buf);
				check(buf.readableBytes() == 0 && back.lines().size() == r.lines().size() && back.markers().size() == r.markers().size(), "radar payload round-trips");
				for (int i = 0; i < r.lines().size(); i++) {
					check(back.lines().get(i).text().getString().equals(r.lines().get(i).text().getString()), "radar line text round-trips: " + i);
				}
				for (int i = 0; i < r.markers().size(); i++) {
					check(back.markers().get(i).label().getString().equals(r.markers().get(i).label().getString()), "radar marker label round-trips: " + i);
				}
				buf.release();
				List<RadarPayload.Line> many = new ArrayList<>();
				for (int i = 0; i < 40; i++) {
					many.add(new RadarPayload.Line(0xFFFFFF, Component.literal("l" + i)));
				}
				var big = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
				RadarPayload.CODEC.encode(big, new RadarPayload(true, radar, 0, 0, 32, 1, new byte[1], new byte[1], new byte[0], List.of(), List.of(), many));
				RadarPayload capped = RadarPayload.CODEC.decode(big);
				check(big.readableBytes() == 0 && capped.lines().size() == RadarPayload.MAX_LINES, "oversized radar payload is capped on write");
				big.release();
				ServerPlayNetworking.send(player, r);
			});
			context.waitForScreen(RadarScreen.class);
			context.waitTicks(10);
			context.takeScreenshot("atmos_radar");
			context.setScreen(() -> null);
			System.out.println("[atmos-test] house planks " + before + " -> " + after);
			shelter(context, sp, house.offset(80, 0, 0), "storm_cellar", StormCellarFeature.LOOT);
			shelter(context, sp, house.offset(120, 0, 0), "house_shelter", HouseShelterFeature.LOOT);
			shelter(context, sp, house.offset(160, 0, 0), "garage_shelter", GarageShelterFeature.LOOT);
			models(context, sp, house.offset(40, 0, 40));
			sky(context, sp);
			items(context, sp);
			flight(context, sp, house.offset(200, 0, 0));
			settings(context, sp);
			hail(context, sp, house.offset(240, 0, 0));
			fog(context, sp, house.offset(280, 0, 0));
			rain(context, sp, house.offset(320, 0, 0));
			blizzard(context, sp, house.offset(360, 0, 0));
			fixes(context, sp, house.offset(400, 0, 0));
			seasons(context, sp, house.offset(440, 0, 0));
			nether(context, sp);
		}
		naturalWorld(context);
	}
}
