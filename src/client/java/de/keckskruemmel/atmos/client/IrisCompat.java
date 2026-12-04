package de.keckskruemmel.atmos.client;

import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.minecraft.client.Minecraft;

final class IrisCompat {
	private IrisCompat() {
	}

	static void init() {
		IrisApi.getInstance().assignPipeline(TornadoRenderer.PIPELINE, IrisProgram.PARTICLES_TRANSLUCENT);
	}

	static double reach() {
		return IrisApi.getInstance().isShaderPackInUse() ? Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 * 0.7 : Double.POSITIVE_INFINITY;
	}
}
