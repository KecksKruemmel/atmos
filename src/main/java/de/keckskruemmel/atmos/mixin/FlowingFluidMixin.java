package de.keckskruemmel.atmos.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.keckskruemmel.atmos.sim.StormSurge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.FlowingFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
	@WrapOperation(method = "getNewLiquid", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canConvertToSource(Lnet/minecraft/server/level/ServerLevel;)Z"))
	private boolean atmos$noSourceBySurge(FlowingFluid fluid, ServerLevel level, Operation<Boolean> original, @Local(argsOnly = true) BlockPos pos) {
		return original.call(fluid, level) && !StormSurge.nearSurge(level, pos);
	}
}
