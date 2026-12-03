package de.keckskruemmel.atmos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class SirenHeadRenderer implements BlockEntityRenderer<SirenBlockEntity, SirenHeadRenderer.State> {
	private static final float SPIN_UP = 0.03f, COAST = 0.015f;

	public static class State extends BlockEntityRenderState {
		BlockState head;
		float angle;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SirenBlockEntity siren, State state, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(siren, state, partial, camera, crumbling);
		SirenBlock.Kind kind = ((SirenBlock) siren.getBlockState().getBlock()).kind;
		state.head = kind.head.get().defaultBlockState();
		double now = siren.getLevel() == null ? 0 : siren.getLevel().getGameTime() + partial;
		float dt = siren.lastTime < 0 ? 0 : (float) Math.max(0, Math.min(5, now - siren.lastTime));
		siren.lastTime = now;
		float target = siren.getBlockState().getValue(SirenBlock.ACTIVE) ? kind.spin : 0;
		float rate = target > siren.speed ? SPIN_UP : COAST;
		siren.speed += (target - siren.speed) * Math.min(1, rate * dt);
		siren.angle = (siren.angle + siren.speed * dt) % 360;
		state.angle = siren.angle;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0.5, 0, 0.5);
		pose.mulPose(Axis.YP.rotationDegrees(state.angle));
		pose.translate(-0.5, 0, -0.5);
		var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state.head);
		collector.submitBlockModel(pose, Sheets.cutoutBlockSheet(), model, 1f, 1f, 1f, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
