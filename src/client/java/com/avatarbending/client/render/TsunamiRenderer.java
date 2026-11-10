package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.entity.TsunamiEntity;

/**
 * Ocean's Wrath's tsunami (decisions 109, 113, 121), modelled in Blender ({@code tools/blender/build_tsunami.py},
 * {@code models/mesh/tsunami.abm}): a mountain of water, scaled to the wave's width and current height, that swells,
 * steepens, pitches its crest forward, curls into an open barrel and plunges over its life (nine frames, blended). The
 * crest and lip carry foam, foam streaks run down the face and whitewater rolls along its foot; the water texture
 * scrolls up the face so the water visibly climbs into the curl.
 *
 * <p>Decision 121: every vertex is moved by the wave's own measurements of the ground ({@link TsunamiEntity#power},
 * {@link TsunamiEntity#gap}): across the width, where a column ran into a cliff the water sinks, and where the ground
 * falls away below the wave's level its foot reaches down to fill the gap, so the wave never hangs in the air. A second,
 * slightly larger pass of the same mesh in faint white is the mist and spray hanging round it, which makes it read as
 * real water from far away.
 */
public class TsunamiRenderer extends EntityRenderer<TsunamiEntity, TsunamiRenderer.State> {
	private static final Identifier MODEL = AvatarBending.id("models/mesh/tsunami.abm");
	/** Model space: a vertex this low is part of the foot (it is stretched down into gaps). */
	private static final float FOOT = 0.08f;

	public static class State extends EntityRenderState {
		float height;
		float width;
		float yaw;
		float phase;
		final float[] power = new float[TsunamiEntity.COLUMNS];
		final float[] gap = new float[TsunamiEntity.COLUMNS];
	}

	public TsunamiRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TsunamiEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.size();
		state.width = entity.width();
		state.yaw = entity.getYRot();
		// the shape curls over through most of its life and plunges at the end
		state.phase = Math.min(1f, (entity.tickCount + partialTick) / (Math.max(20, entity.lifeTicks()) * 0.85f));
		for (int i = 0; i < TsunamiEntity.COLUMNS; i++) {
			state.power[i] = entity.power(i);
			state.gap[i] = entity.gap(i);
		}
	}

	@Override
	protected boolean affectedByCulling(TsunamiEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		MeshAsset mesh = MeshAsset.get(MODEL);
		if (state.height < 1f || mesh == null) return;
		float h = state.height;
		float w = state.width;
		float t = state.ageInTicks;
		int light = state.lightCoords;
		float frame = state.phase * (mesh.frames - 1);
		float[] power = state.power.clone(), gap = state.gap.clone();
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		pose.scale(w, h, h);
		MeshAsset.Warp warp = v -> {
			// model x runs -0.5..0.5 across the width; the columns span 96% of it
			float f = (v[0] / 0.96f + 0.5f) * (TsunamiEntity.COLUMNS - 1);
			int i = Math.max(0, Math.min(TsunamiEntity.COLUMNS - 2, (int) f));
			float k = Math.max(0f, Math.min(1f, f - i));
			float p = power[i] + (power[i + 1] - power[i]) * k;
			float g = (gap[i] + (gap[i + 1] - gap[i]) * k) / h;
			float y = v[1] * p;
			// the foot reaches down into the gap below the wave's level
			if (v[1] < FOOT && g > 0f) y -= g * (1f - v[1] / FOOT);
			v[1] = y;
			v[2] *= 0.35f + 0.65f * p;
		};
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WaterModels.WATER),
				(p, buffer) -> mesh.submitWarped(p, buffer, frame, 0f, -t * 0.045f, 0xFFFFFF, 1f, light, warp));
		// mist and spray hanging round it: the same shape a little larger, faint white, drifting the other way
		pose.scale(1.012f, 1.03f, 1.04f);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(WaterModels.WATER),
				(p, buffer) -> mesh.submitWarped(p, buffer, frame, 0.37f, t * 0.03f, 0xE8F4FF, 0.22f, light, warp));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
