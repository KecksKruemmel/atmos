package de.keckskruemmel.atmos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

public class SirenHeadRenderer implements BlockEntityRenderer<SirenBlockEntity> {
	private static final float SPIN_UP = 0.03f, COAST = 0.015f;

	@Override
	public void render(SirenBlockEntity siren, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		if (!(siren.getBlockState().getBlock() instanceof SirenBlock block)) {
			return;
		}
		SirenBlock.Kind kind = block.kind;
		BlockState head = kind.head.get().defaultBlockState();
		double now = siren.getLevel() == null ? 0 : siren.getLevel().getGameTime() + partial;
		float dt = siren.lastTime < 0 ? 0 : (float) Math.max(0, Math.min(5, now - siren.lastTime));
		siren.lastTime = now;
		float target = siren.getBlockState().getValue(SirenBlock.ACTIVE) ? kind.spin : 0;
		float rate = target > siren.speed ? SPIN_UP : COAST;
		siren.speed += (target - siren.speed) * Math.min(1, rate * dt);
		siren.angle = (siren.angle + siren.speed * dt) % 360;

		pose.pushPose();
		pose.translate(0.5, 0, 0.5);
		pose.mulPose(Axis.YP.rotationDegrees(siren.angle));
		pose.translate(-0.5, 0, -0.5);
		Minecraft.getInstance().getBlockRenderer().renderSingleBlock(head, pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY,
				RenderType.cutout());
		pose.popPose();
	}
}
