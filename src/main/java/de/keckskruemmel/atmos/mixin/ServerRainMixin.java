package de.keckskruemmel.atmos.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.keckskruemmel.atmos.sim.WeatherManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
public abstract class ServerRainMixin {
	@ModifyExpressionValue(method = "precipitationAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isRaining()Z"))
	private boolean atmos$rainHere(boolean raining, @Local(argsOnly = true) BlockPos pos) {
		return (Object) this instanceof ServerLevel level ? WeatherManager.rainingAt(level, pos, raining) : raining;
	}
}
