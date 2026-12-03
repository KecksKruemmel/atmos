package de.keckskruemmel.atmos.mixin.client;

import de.keckskruemmel.atmos.client.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.renderer.CloudRenderer.class)
public class CloudRendererMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void atmos$hide(CallbackInfo ci) {
		if (CloudRenderer.active()) {
			ci.cancel();
		}
	}
}
