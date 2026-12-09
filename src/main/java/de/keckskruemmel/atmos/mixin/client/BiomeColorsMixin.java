package de.keckskruemmel.atmos.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.keckskruemmel.atmos.client.SeasonColors;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BiomeColors.class)
public abstract class BiomeColorsMixin {
	@ModifyReturnValue(method = "getAverageGrassColor", at = @At("RETURN"))
	private static int atmos$grass(int color, BlockAndTintGetter level, BlockPos pos) {
		return SeasonColors.grass(color);
	}

	@ModifyReturnValue(method = "getAverageFoliageColor", at = @At("RETURN"))
	private static int atmos$foliage(int color, BlockAndTintGetter level, BlockPos pos) {
		return SeasonColors.foliage(color, pos);
	}
}
