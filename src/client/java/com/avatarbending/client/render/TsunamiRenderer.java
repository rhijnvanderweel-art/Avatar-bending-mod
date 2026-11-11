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
 *
 * <p>Decision 122: the wave is drawn by {@link com.avatarbending.client.water.TsunamiClient} from the server's messages
 * (it stayed visible only while vanilla tracked its centre), with a much finer mesh and its own water texture; this
 * entity renderer draws nothing.
 *
 * <p>Decision 125: the wave is 2400 wide (it was 720), finer across (96 x 300) with 129 columns; only the stretch of
 * it within sight of the camera is sent to be drawn.
 */
public class TsunamiRenderer extends EntityRenderer<TsunamiEntity, TsunamiRenderer.State> {
	private static final Identifier MODEL = AvatarBending.id("models/mesh/tsunami.abm");
	/** Its own water (decision 122): near-white detail the model's colours tint. */
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/water/tsunami.png");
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

	/** The wave is drawn from the server's messages by TsunamiClient (decision 122), not from the entity. */
	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, pose, collector, camera);
	}

	/**
	 * Draws a wave {@code size} high and {@code width} wide facing {@code yaw}, at the pose's origin: its shape at
	 * {@code phase} of its life, each column sunk by its {@code power} and its foot reaching down into its {@code gap}.
	 * Only the stretch from {@code from} to {@code to} across it is drawn (model x: shares of the width, -0.5 .. 0.5,
	 * positive to the wave's left).
	 */
	public static void draw(PoseStack pose, SubmitNodeCollector collector, float size, float width, float yaw, float phase, float age, float[] powers,
			float[] gaps, int light, float from, float to) {
		MeshAsset mesh = MeshAsset.get(MODEL);
		if (size < 1f || mesh == null) return;
		float h = size;
		float t = age;
		float frame = phase * (mesh.frames - 1);
		float[] power = powers.clone(), gap = gaps.clone();
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		pose.scale(width, h, h);
		MeshAsset.Warp warp = v -> {
			// model x runs -0.5..0.5 across the width; the columns span 96% of it. The model's +x is the wave's left (the
			// turn by -yaw puts it opposite the entity's right()), so the columns count the other way (decision 125: they
			// were read mirrored, and a cliff on one side sank the water on the other)
			float f = (-v[0] / 0.96f + 0.5f) * (TsunamiEntity.COLUMNS - 1);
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
		// only the stretch within sight is drawn (decision 125): model x from..to, as shares of the width from its middle
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TEXTURE),
				(p, buffer) -> mesh.submitWarped(p, buffer, frame, 0f, -t * 0.03f, 0xFFFFFF, 1f, light, warp, from, to));
		// mist and spray hanging round it: the same shape a little larger, faint white, drifting the other way (its own
		// scale about the wave's middle would slide it sideways at the far ends, so it only grows up and forward)
		pose.scale(1f, 1.025f, 1.035f);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(TEXTURE),
				(p, buffer) -> mesh.submitWarped(p, buffer, frame, 0.37f, t * 0.02f, 0xE8F4FF, 0.16f, light, warp, from, to));
		pose.popPose();
	}
}
