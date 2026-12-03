package de.keckskruemmel.atmos.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.keckskruemmel.atmos.sim.WeatherManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelRainMixin {
	@ModifyExpressionValue(method = "tickPrecipitation", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
	private boolean atmos$rainHere(boolean raining, @Local(argsOnly = true) BlockPos pos) {
		return WeatherManager.rainingAt((ServerLevel) (Object) this, pos, raining);
	}

	@Inject(method = "tickPrecipitation", at = @At("TAIL"))
	private void atmos$thaw(BlockPos pos, CallbackInfo ci) {
		de.keckskruemmel.atmos.sim.Season.thaw((ServerLevel) (Object) this, pos);
	}
}
