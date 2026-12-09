package de.keckskruemmel.atmos.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.keckskruemmel.atmos.Atmos;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.20.1 stand ins for the render pipelines of the Fabric version. Subclassing RenderType
 * gives access to the protected state shards.
 */
public abstract class AtmosRenderTypes extends RenderType {
	private static final ShaderStateShard POSITION_TEX_COLOR = new ShaderStateShard(GameRenderer::getPositionTexColorShader);
	private static final ShaderStateShard PARTICLE = new ShaderStateShard(GameRenderer::getParticleShader);
	private static final Map<ResourceLocation, RenderType> WEATHER = new HashMap<>();

	private AtmosRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
			Runnable setup, Runnable clear) {
		super(name, format, mode, size, crumbling, sort, setup, clear);
	}

	/** Translucent, unlit, no culling, no depth writes. Vertex order: position, uv, color. */
	static RenderType storm(String name, ResourceLocation texture) {
		return create(Atmos.MOD_ID + "_" + name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1 << 18, false, true,
				CompositeState.builder()
						.setShaderState(POSITION_TEX_COLOR)
						.setTextureState(new TextureStateShard(texture, true, false))
						.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
						.setCullState(NO_CULL)
						.setDepthTestState(LEQUAL_DEPTH_TEST)
						.setWriteMaskState(COLOR_WRITE)
						.createCompositeState(false));
	}

	/** Same look as vanilla rain and snow. Vertex order: position, uv, color, light. */
	static RenderType weather(ResourceLocation texture) {
		return WEATHER.computeIfAbsent(texture, tex -> create(Atmos.MOD_ID + "_weather_" + tex.getPath().replace('/', '_'), DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS,
				1 << 17, false, false, CompositeState.builder()
						.setShaderState(PARTICLE)
						.setTextureState(new TextureStateShard(tex, false, false))
						.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
						.setCullState(NO_CULL)
						.setLightmapState(LIGHTMAP)
						.setWriteMaskState(COLOR_DEPTH_WRITE)
						.createCompositeState(false)));
	}
}
