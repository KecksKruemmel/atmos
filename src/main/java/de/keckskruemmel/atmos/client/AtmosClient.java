package de.keckskruemmel.atmos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import de.keckskruemmel.atmos.net.AtmosNet;
import de.keckskruemmel.atmos.net.CloudPayload;
import de.keckskruemmel.atmos.net.NetherPayload;
import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.net.SettingsPayload;
import de.keckskruemmel.atmos.net.StormPayload;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;
import de.keckskruemmel.atmos.sim.Season;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

public final class AtmosClient {
	private static final double DEBRIS_RANGE = 160;
	private static final int TORNADO_LOOP = 150;
	private static final KeyMapping SETTINGS = new KeyMapping("key.atmos.settings", GLFW.GLFW_KEY_K, "key.category.atmos.main");
	private static int ticks;

	private AtmosClient() {
	}

	public static void init(IEventBus modBus) {
		AtmosNet.clientHandler = AtmosClient::receive;
		modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(SETTINGS));
		modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> {
			BlockEntityRenderers.register(Atmos.SIREN_ENTITY, context -> new SirenHeadRenderer());
			SirenBlockEntity.clientTick = SirenSound::tick;
		}));
		ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new SettingsScreen(parent, null)));
		MinecraftForge.EVENT_BUS.addListener(AtmosClient::tick);
		MinecraftForge.EVENT_BUS.addListener(AtmosClient::render);
		MinecraftForge.EVENT_BUS.addListener(AtmosClient::fog);
		MinecraftForge.EVENT_BUS.addListener(AtmosClient::fogColor);
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> UpdateCheck.onJoin(Minecraft.getInstance()));
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
			ClientWeather.reset();
			NetherClient.reset();
		});
	}

	/** True when the connected server runs Atmos too. */
	public static boolean serverHasMod() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && AtmosNet.CHANNEL.isRemotePresent(connection.getConnection());
	}

	private static void receive(Object msg) {
		Minecraft mc = Minecraft.getInstance();
		if (msg instanceof WeatherSyncPayload p) {
			ClientWeather.accept(p);
		} else if (msg instanceof CloudPayload p) {
			if (ClientWeather.overworld()) {
				ClientWeather.acceptClouds(p);
			}
		} else if (msg instanceof StormPayload p) {
			if (ClientWeather.overworld()) {
				StormClient.accept(p);
			}
		} else if (msg instanceof NetherPayload p) {
			NetherClient.accept(p);
		} else if (msg instanceof RadarPayload p) {
			if (mc.screen instanceof RadarScreen radar && radar.pos.equals(p.pos())) {
				radar.update(p);
			} else if (p.open()) {
				mc.setScreen(new RadarScreen(p));
			}
		} else if (msg instanceof SettingsPayload p) {
			if (mc.screen instanceof SettingsScreen screen) {
				screen.update(p);
			} else if (p.open()) {
				mc.setScreen(new SettingsScreen(null, p));
			}
		}
	}

	private static void render(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		boolean clouds = CloudRenderer.active() && mc.level.dimension() == Level.OVERWORLD;
		if (!clouds && !TornadoRenderer.anythingToDraw()) {
			return;
		}
		TornadoRenderer.reach = Double.POSITIVE_INFINITY;
		Vec3 camera = event.getCamera().getPosition();
		PoseStack matrices = event.getPoseStack();
		var consumers = mc.renderBuffers().bufferSource();
		matrices.pushPose();
		if (clouds) {
			CloudRenderer.draw(matrices.last().pose(), consumers, camera);
			HurricaneRenderer.draw(matrices.last().pose(), consumers, camera);
			BlizzardRenderer.sky(matrices.last().pose(), consumers, camera);
		}
		TornadoRenderer.draw(matrices.last().pose(), consumers, camera);
		matrices.popPose();
		consumers.endBatch();
	}

	private static void fog(ViewportEvent.RenderFog event) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || event.getType() != FogType.NONE) {
			return;
		}
		if (level.dimension() == Level.OVERWORLD || level.dimension() == Level.NETHER) {
			if (AtmosFog.apply(event)) {
				event.setCanceled(true);
			}
		}
	}

	private static void fogColor(ViewportEvent.ComputeFogColor event) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !level.getFluidState(BlockPos.containing(event.getCamera().getPosition())).isEmpty()) {
			return;
		}
		Vector4f color = new Vector4f(event.getRed(), event.getGreen(), event.getBlue(), 1);
		if (level.dimension() == Level.OVERWORLD) {
			AtmosFog.tint(color);
		} else if (level.dimension() == Level.NETHER) {
			NetherClient.tint(color);
		} else {
			return;
		}
		event.setRed(color.x);
		event.setGreen(color.y);
		event.setBlue(color.z);
	}

	private static void tick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Season.clientThread = Thread.currentThread();
		SeasonColors.tick(mc);
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) {
			return;
		}
		while (SETTINGS.consumeClick()) {
			SettingsScreen.request();
		}
		if (mc.isPaused()) {
			return;
		}
		ClientWeather.tick();
		NetherClient.tick(mc);
		ticks++;
		Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
		RandomSource rnd = level.random;
		for (WeatherSyncPayload.TornadoInfo t : ClientWeather.tornados) {
			double x = ClientWeather.x(t, 0), z = ClientWeather.z(t, 0);
			double dx = x - cam.x, dz = z - cam.z, d = Math.sqrt(dx * dx + dz * dz);
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			if (d < DEBRIS_RANGE && ground > level.getMinBuildHeight()) {
				debris(level, t, x, ground, z, rnd);
			}
			float volume = 4f + t.ef() * 2f;
			if (ticks % TORNADO_LOOP == 0 && d < volume * 16) {
				level.playLocalSound(x, ground + 6, z, Atmos.TORNADO_SOUND, SoundSource.WEATHER, volume, 0.85f + 0.04f * (5 - t.ef()), false);
			}
		}
		WindSound.tick(mc);
		HailClient.tick(mc, level);
		RainClient.tick(mc, level, ticks);
		StormClient.tick(mc, level);
	}

	private static void debris(ClientLevel level, WeatherSyncPayload.TornadoInfo t, double cx, int ground, double cz, RandomSource rnd) {
		for (int i = 0; i < 8 + t.ef() * 5; i++) {
			double a = rnd.nextDouble() * Math.PI * 2, r = t.width() * (0.5 + rnd.nextDouble());
			double x = cx + Math.cos(a) * r, z = cz + Math.sin(a) * r, spin = 0.6 + t.ef() * 0.12;
			level.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, x, ground + rnd.nextDouble() * 10, z,
					-Math.sin(a) * spin, 0.25, Math.cos(a) * spin);
		}
		for (int i = 0; i < 4 + t.ef() * 3; i++) {
			double a = rnd.nextDouble() * Math.PI * 2, r = t.width() * (0.3 + rnd.nextDouble() * 0.9);
			double x = cx + Math.cos(a) * r, z = cz + Math.sin(a) * r, spin = 0.8 + t.ef() * 0.2;
			BlockPos pos = BlockPos.containing(x, ground - 1, z);
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}
			level.addAlwaysVisibleParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, x, ground + rnd.nextDouble() * 4, z,
					-Math.sin(a) * spin, 0.6 + rnd.nextDouble() * 0.8, Math.cos(a) * spin);
		}
	}
}
