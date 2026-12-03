package de.keckskruemmel.atmos.mixin.client;

import de.keckskruemmel.atmos.client.BlizzardRenderer;
import de.keckskruemmel.atmos.client.RainRenderer;
import de.keckskruemmel.atmos.client.StormClient;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.WeatherRenderState;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void atmos$rain(MultiBufferSource buffers, Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
		if (RainRenderer.active()) {
			BlizzardRenderer.draw(buffers, camera, state);
			RainRenderer.draw(buffers, camera, state);
		}
	}

	@Inject(method = "tickRainParticles", at = @At("HEAD"), cancellable = true)
	private void atmos$noRainInBlizzard(ClientLevel level, Camera camera, int ticks, ParticleStatus particles, int radius, CallbackInfo ci) {
		if (RainRenderer.active() && StormClient.blizzard > 0.15f) {
			ci.cancel();
		}
	}
}
