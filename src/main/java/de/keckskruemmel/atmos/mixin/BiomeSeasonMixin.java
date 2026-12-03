package de.keckskruemmel.atmos.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.keckskruemmel.atmos.sim.Season;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Biome.class)
public abstract class BiomeSeasonMixin {
	@ModifyReturnValue(method = "getTemperature", at = @At("RETURN"))
	private float atmos$season(float temperature) {
		float year = Season.here();
		return year < 0 ? temperature : temperature + Season.shift(year, ((Biome) (Object) this).getBaseTemperature());
	}
}
