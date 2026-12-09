package de.keckskruemmel.atmos.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.keckskruemmel.atmos.sim.Season;
import de.keckskruemmel.atmos.sim.WeatherManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.20.1 has no tickPrecipitation; ice, snow and cauldron filling live in tickChunk.
 * The rain flag is evaluated per chunk instead of per sampled block.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelRainMixin {
	@ModifyExpressionValue(method = "tickChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z", ordinal = 0))
	private boolean atmos$rainHere(boolean raining, @Local(argsOnly = true) LevelChunk chunk) {
		ServerLevel level = (ServerLevel) (Object) this;
		return WeatherManager.rainingAt(level, chunk.getPos().getMiddleBlockPosition(level.getSeaLevel()), raining);
	}

	@WrapOperation(method = "tickChunk", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean atmos$thaw(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
		Season.thaw((ServerLevel) (Object) this, pos);
		return original.call(biome, level, pos);
	}
}
