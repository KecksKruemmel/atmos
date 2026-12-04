package de.keckskruemmel.atmos.client;

import de.keckskruemmel.atmos.sim.Season;
import com.mojang.blaze3d.vertex.PoseStack;
import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import de.keckskruemmel.atmos.net.CloudPayload;
import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.net.SettingsPayload;
import de.keckskruemmel.atmos.net.StormPayload;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AtmosClient implements ClientModInitializer {
	private static final double DEBRIS_RANGE = 160;
	private static final boolean IRIS = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris");
	private static final int TORNADO_LOOP = 150;
	private static final KeyMapping SETTINGS = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.atmos.settings", GLFW.GLFW_KEY_K, KeyMapping.Category.register(Atmos.id("main"))));
	private int ticks;

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(WeatherSyncPayload.TYPE, (payload, context) -> ClientWeather.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(CloudPayload.TYPE, (payload, context) -> {
			if (ClientWeather.overworld()) {
				ClientWeather.acceptClouds(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(StormPayload.TYPE, (payload, context) -> {
			if (ClientWeather.overworld()) {
				StormClient.accept(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(de.keckskruemmel.atmos.net.NetherPayload.TYPE, (payload, context) -> NetherClient.accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(RadarPayload.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			if (mc.screen instanceof RadarScreen radar && radar.pos.equals(payload.pos())) {
				radar.update(payload);
			} else if (payload.open()) {
				mc.setScreen(new RadarScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			if (mc.screen instanceof SettingsScreen screen) {
				screen.update(payload);
			} else if (payload.open()) {
				mc.setScreen(new SettingsScreen(null, payload));
			}
		});
		BlockEntityRendererRegistry.register(Atmos.SIREN_ENTITY, context -> new SirenHeadRenderer());
		SirenBlockEntity.clientTick = SirenSound::tick;
		BlockRenderLayerMap.putBlock(Atmos.SIREN, ChunkSectionLayer.CUTOUT);
		if (IRIS) {
			IrisCompat.init();
		}
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> UpdateCheck.onJoin(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientWeather.reset();
			NetherClient.reset();
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(context -> {
			boolean clouds = CloudRenderer.active() && Minecraft.getInstance().level.dimension() == Level.OVERWORLD;
			if (!clouds && !TornadoRenderer.anythingToDraw()) {
				return;
			}
			TornadoRenderer.reach = IRIS ? IrisCompat.reach() : Double.POSITIVE_INFINITY;
			Vec3 camera = context.worldState().cameraRenderState.pos;
			PoseStack matrices = context.matrices();
			matrices.pushPose();
			if (clouds) {
				CloudRenderer.draw(matrices.last().pose(), context.consumers(), camera);
				HurricaneRenderer.draw(matrices.last().pose(), context.consumers(), camera);
				BlizzardRenderer.sky(matrices.last().pose(), context.consumers(), camera);
			}
			TornadoRenderer.draw(matrices.last().pose(), context.consumers(), camera);
			matrices.popPose();
		});
	}

	private void tick(Minecraft mc) {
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
		Vec3 cam = mc.gameRenderer.getMainCamera().position();
		RandomSource rnd = level.random;
		for (WeatherSyncPayload.TornadoInfo t : ClientWeather.tornados) {
			double x = ClientWeather.x(t, 0), z = ClientWeather.z(t, 0);
			double dx = x - cam.x, dz = z - cam.z, d = Math.sqrt(dx * dx + dz * dz);
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			if (d < DEBRIS_RANGE && ground > level.getMinY()) {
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
