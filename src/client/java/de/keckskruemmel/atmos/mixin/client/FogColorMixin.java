package de.keckskruemmel.atmos.mixin.client;

import de.keckskruemmel.atmos.client.AtmosFog;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogColorMixin {
	@Inject(method = "computeFogColor", at = @At("RETURN"))
	private void atmos$tint(Camera camera, float partial, ClientLevel level, int renderDistance, float darken, CallbackInfoReturnable<Vector4f> cir) {
		if (!level.getFluidState(BlockPos.containing(camera.position())).isEmpty()) {
			return;
		}
		if (level.dimension() == Level.OVERWORLD) {
			AtmosFog.tint(cir.getReturnValue());
		} else if (level.dimension() == Level.NETHER) {
			de.keckskruemmel.atmos.client.NetherClient.tint(cir.getReturnValue());
		}
	}
}
