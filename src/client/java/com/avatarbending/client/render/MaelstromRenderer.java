package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.MaelstromEntity;

/**
 * Sky Maelstrom's tornado (decision 109): dozens of stacked rings of wind, a funnel that widens towards the top, each
 * tier spinning fast in alternating directions and swaying, with a dark band of dust and debris at its foot and a
 * wide churning cloud cap at the top. Grows from the ground up as the entity's size (current height) grows.
 */
public class MaelstromRenderer extends EntityRenderer<MaelstromEntity, MaelstromRenderer.State> {
	public static class State extends EntityRenderState {
		float height;
		float base;
		float top;
	}

	public MaelstromRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(MaelstromEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.size();
		state.base = BendingConfig.local().f("abilities.air.sky_maelstrom.baseRadius");
		state.top = BendingConfig.local().f("abilities.air.sky_maelstrom.topRadius");
	}

	@Override
	protected boolean affectedByCulling(MaelstromEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.ageInTicks;
		float h = state.height;
		if (h < 0.5f) return;
		int tiers = Math.max(4, Math.min(40, (int) (h / 2.6f)));
		for (int i = 0; i < tiers; i++) {
			float f = i / (float) (tiers - 1);
			float y = f * h;
			float radius = (float) MaelstromEntity.radiusAt(y, h, state.base, state.top);
			float sway = (float) Math.sin(t * 0.05f + f * 4f) * 1.5f * f;
			pose.pushPose();
			pose.translate(sway, y, (float) Math.cos(t * 0.043f + f * 3f) * 1.2f * f);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(t * (26f + i * 1.3f) * (i % 2 == 0 ? 1 : -1) % 360f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees((float) Math.sin(t * 0.07f + i) * 4f));
			float s = radius / 0.5f;
			pose.scale(s, 2.2f + f * 1.6f, s);
			int alpha = f > 0.9f ? 0xB0 : 0xDC;
			WindModels.submit(collector, WindModels.ring(), state, pose, alpha << 24 | (f < 0.12f ? 0xB8A890 : 0xF2F6FA));
			pose.popPose();
		}
		// the churning cloud cap
		pose.pushPose();
		pose.translate(0, h * 0.97f, 0);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 6f % 360f));
		float cap = state.top * 1.6f / 0.5f;
		pose.scale(cap, 6f, cap);
		WindModels.submit(collector, WindModels.ring(), state, pose, 0x90D8DCE4);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
