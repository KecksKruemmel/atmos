package de.keckskruemmel.atmos.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import de.keckskruemmel.atmos.sim.Tornado;
import de.keckskruemmel.atmos.sim.WeatherState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.world.level.levelgen.Heightmap;

public class AtmosShaderTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String pack = System.getenv("ATMOS_SHADERS");
		if (pack == null) {
			return;
		}
		context.runOnClient(mc -> {
			Path src = Path.of(pack);
			try {
				Files.createDirectories(Iris.getShaderpacksDirectory());
				Files.copy(src, Iris.getShaderpacksDirectory().resolve(src.getFileName()), StandardCopyOption.REPLACE_EXISTING);
				Iris.getIrisConfig().setShaderPackName(src.getFileName().toString());
				Iris.getIrisConfig().save();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("difficulty peaceful");
			sp.getServer().runCommand("time set 6000");
			context.runOnClient(mc -> mc.options.hideGui = true);
			sp.getClientWorld().waitForChunksRender();

			sp.getServer().runCommand("execute as @p at @p run atmos tornado 4");
			double[] at = sp.getServer().computeOnServer(server -> {
				Tornado t = WeatherState.get(server.overworld()).tornados.get(0);
				t.age = t.life * 3 / 10;
				t.vx = 0;
				t.vz = 0;
				return new double[]{t.x, t.z, server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) t.x, (int) t.z)};
			});
			sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f facing %.1f %.1f %.1f",
					at[0] + 110, at[2] + 20, at[1], at[0], at[2] + 34, at[1]));
			sp.getClientWorld().waitForChunksRender();
			context.runOnClient(mc -> mc.options.renderDistance().set(12));
			context.waitTicks(100);
			shots(context, "tornado");

			sp.getServer().runCommand("atmos clear");
			sp.getServer().runCommand("execute as @p at @p run atmos supercell");
			context.waitTicks(200);
			shots(context, "supercell");
		}
	}

	private static void shots(ClientGameTestContext context, String name) {
		for (boolean on : new boolean[]{false, true}) {
			context.runOnClient(mc -> IrisApi.getInstance().getConfig().setShadersEnabledAndApply(on));
			context.waitTicks(40);
			boolean active = context.computeOnClient(mc -> IrisApi.getInstance().isShaderPackInUse());
			if (active != on) {
				throw new AssertionError("shader pack " + (on ? "did not load" : "still active"));
			}
			context.takeScreenshot(TestScreenshotOptions.of("shader-" + name + (on ? "-on" : "-off")).withSize(1280, 720).disableCounterPrefix());
		}
	}
}
