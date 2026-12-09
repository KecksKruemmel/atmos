package de.keckskruemmel.atmos.mixin.client;

import de.keckskruemmel.atmos.client.BlizzardRenderer;
import de.keckskruemmel.atmos.client.CloudRenderer;
import de.keckskruemmel.atmos.client.RainRenderer;
import de.keckskruemmel.atmos.client.StormClient;
import de.keckskruemmel.atmos.client.WeatherColumns;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Shadow
	private int ticks;

	@Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
	private void atmos$weather(LightTexture light, float partial, double camX, double camY, double camZ, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (!RainRenderer.active() || mc.level == null) {
			return;
		}
		Vec3 cam = new Vec3(camX, camY, camZ);
		WeatherColumns state = WeatherColumns.extract(mc.level, ticks, partial, cam);
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		BlizzardRenderer.draw(buffers, cam, state);
		RainRenderer.draw(buffers, cam, state);
		WeatherColumns.drawSnow(buffers, cam, state);
		buffers.endBatch();
		ci.cancel();
	}

	@Inject(method = "tickRain", at = @At("HEAD"), cancellable = true)
	private void atmos$noRainInBlizzard(Camera camera, CallbackInfo ci) {
		if (RainRenderer.active() && StormClient.blizzard > 0.15f) {
			ci.cancel();
		}
	}

	@Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
	private void atmos$hideClouds(CallbackInfo ci) {
		if (CloudRenderer.active()) {
			ci.cancel();
		}
	}
}
