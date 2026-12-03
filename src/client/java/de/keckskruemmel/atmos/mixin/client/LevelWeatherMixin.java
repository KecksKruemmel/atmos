package de.keckskruemmel.atmos.mixin.client;

import de.keckskruemmel.atmos.client.ClientWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelWeatherMixin {
	@Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
	private void atmos$rain(float partial, CallbackInfoReturnable<Float> cir) {
		if ((Object) this instanceof ClientLevel && ClientWeather.active) {
			cir.setReturnValue(ClientWeather.rain(partial));
		}
	}

	@Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
	private void atmos$thunder(float partial, CallbackInfoReturnable<Float> cir) {
		if ((Object) this instanceof ClientLevel && ClientWeather.active) {
			cir.setReturnValue(ClientWeather.thunder(partial) * ClientWeather.rain(partial));
		}
	}
}
