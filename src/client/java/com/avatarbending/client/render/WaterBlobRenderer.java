package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.WaterBlob;

/** Icefall's water: a wobbling ball of water that squashes and stretches, frosting over while it hangs. */
public class WaterBlobRenderer extends EntityRenderer<WaterBlob, WaterBlobRenderer.State> {
	public static class State extends EntityRenderState {
		float size;
		int stage;
		/** The camera relative to the blob's foot (decision 130: its rim brightens where seen edge-on). */
		net.minecraft.world.phys.Vec3 eye = net.minecraft.world.phys.Vec3.ZERO;
		int seed;
	}

	public WaterBlobRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WaterBlob entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		state.stage = entity.state();
		state.seed = entity.getId();
		net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
		state.eye = cam.subtract(net.minecraft.util.Mth.lerp(partialTick, entity.xo, entity.getX()),
				net.minecraft.util.Mth.lerp(partialTick, entity.yo, entity.getY()), net.minecraft.util.Mth.lerp(partialTick, entity.zo, entity.getZ()));
	}

	@Override
	protected boolean affectedByCulling(WaterBlob entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		// decision 130: one heaving ball of water with foam over it; frost creeping over it while it hangs
		net.minecraft.world.phys.Vec3 middle = new net.minecraft.world.phys.Vec3(0, s.size * 0.5, 0);
		com.avatarbending.client.render.organic.WaterShapes.blob(collector, pose, middle, s.size * 0.5f, 0.28f, t, s.seed, 0xE0, com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords),
				true, s.eye);
		if (s.stage == WaterBlob.HANGING) {
			float r = s.size * 0.53f;
			collector.order(2).submitCustomGeometry(pose,
					net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.CRYSTAL),
					(pp, b) -> com.avatarbending.client.render.organic.Organic.blob(pp, b, 0f, s.size * 0.5f, 0f, r, 0.12f, t * 0.3f, s.seed, 9, 14,
							2f, 0f, 0x80FFFFFF, 0.6f, s.eye, com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords)));
		}
		super.submit(s, pose, collector, camera);
	}
}
