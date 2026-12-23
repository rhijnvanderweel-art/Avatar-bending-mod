package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.PhoenixEntity;

/**
 * Phoenix Dive's firebird (decisions 109, 125): a phoenix modelled in Blender ({@code tools/blender/build_phoenix.py},
 * {@code models/mesh/phoenix.abm}): a hooked beak on a long curved neck, a crest, great wings of separate flame
 * feathers and a train of tail plumes, drawn as see-through emissive fire and again added on top as glow, with soft
 * light round the body and the wings (blue for a blue-fire bender). Drawn for its flyer too: their camera always sits
 * behind it (decision 115), so the bird is what they steer by.
 *
 * <p>How it moves (decision 125): the mesh holds a wing beat and a stoop (wings half folded and swept back), and this
 * renderer flies it from what the bird is doing. It beats faster when it climbs and slower as it levels out; the more
 * steeply it dives the further it folds into the stoop and the less it beats; it banks into its turns, rolling with
 * how fast it is turning; and when it is first shaped it swells out of the avatar's hands and opens its wings. Each
 * client keeps this per bird and eases it from frame to frame, so nothing snaps.
 */
public class PhoenixRenderer extends EntityRenderer<PhoenixEntity, PhoenixRenderer.State> {
	private static final Identifier MODEL = AvatarBending.id("models/mesh/phoenix.abm");
	private static final Identifier FLAME = AvatarBending.id("textures/entity/fire/phoenix_flame.png");
	private static final Identifier FLAME_BLUE = AvatarBending.id("textures/entity/fire/phoenix_flame_blue.png");
	/** The frames of the wing beat and of the stoop in the mesh (tools/blender/build_phoenix.py: FLAP, DIVE). */
	public static final int BEAT_FRAMES = 24, STOOP_FRAMES = 12;

	public static class State extends EntityRenderState {
		float yaw;
		float pitch;
		float roll;
		float beat;
		float stoop;
		float grow;
		float scale;
		boolean blue;
	}

	/** What a bird was doing in the last frame it was drawn (this client only). */
	private static final class Flight {
		float age;
		float roll;
		float beat;
		/** New-born: wings folded, opening as it is shaped. */
		float stoop = 1f;
	}

	private static final Map<Integer, Flight> FLIGHTS = new HashMap<>();

	public PhoenixRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected boolean affectedByCulling(PhoenixEntity entity) {
		// its wings and train reach far beyond its small box
		return false;
	}

	@Override
	public void extractRenderState(PhoenixEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		state.blue = FireModels.isBlue(entity.color());
		state.scale = BendingConfig.get().f("abilities.fire.phoenix_dive.birdScale");
		float age = entity.tickCount + partialTick;
		if (FLIGHTS.size() > 64) FLIGHTS.clear();
		Flight fl = FLIGHTS.computeIfAbsent(entity.getId(), id -> new Flight());
		float dt = Mth.clamp(age - fl.age, 0f, 3f);
		fl.age = age;
		// banking: it rolls into a turn by how fast it is turning (a right turn drops the right wing)
		float turning = Mth.wrapDegrees(entity.getYRot() - entity.yRotO);
		float wantRoll = Mth.clamp(turning * 5.5f, -58f, 58f);
		fl.roll += (wantRoll - fl.roll) * (1f - (float) Math.exp(-dt * 0.22f));
		// the stoop: the steeper it dives, the further the wings fold back
		float diving = Mth.clamp((state.pitch - 16f) / 34f, 0f, 1f);
		diving = diving * diving * (3f - 2f * diving);
		fl.stoop += (diving - fl.stoop) * (1f - (float) Math.exp(-dt * 0.2f));
		// the beat: quicker in a climb, slow and shallow in a stoop
		float climbing = Mth.clamp(-state.pitch / 40f, 0f, 1f);
		fl.beat += dt * (1.55f + 1.1f * climbing) * (1f - 0.55f * fl.stoop);
		if (fl.beat > BEAT_FRAMES * STOOP_FRAMES * 100f) fl.beat = 0f;
		state.roll = fl.roll;
		state.stoop = fl.stoop;
		state.beat = fl.beat;
		// shaped out of the hands: a quick swell with a little overshoot
		float g = Mth.clamp(age / 9f, 0f, 1f);
		state.grow = g >= 1f ? 1f : (float) (1 - Math.pow(1 - g, 3) * Math.cos(g * 4.0));
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.ageInTicks;
		pose.pushPose();
		pose.translate(0, 0.6f, 0);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(state.pitch));
		MeshAsset mesh = MeshAsset.get(MODEL);
		if (mesh == null || mesh.frames < BEAT_FRAMES + STOOP_FRAMES) {
			oldBird(pose, collector, state, t);
			pose.popPose();
			super.submit(state, pose, collector, camera);
			return;
		}
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(state.roll));
		float s = Math.max(0.05f, state.scale * (0.15f + 0.85f * state.grow));
		pose.scale(s, s, s);
		Identifier tex = state.blue ? FLAME_BLUE : FLAME;
		float beat = state.beat, stoop = state.stoop;
		// the stoop's tremble runs at its own, quicker pace
		float tremble = t * 0.9f;
		float scroll = t * 0.045f;
		float heat = 0.86f + 0.1f * Mth.sin(t * 0.7f) + 0.04f * Mth.sin(t * 2.9f);
		int glow = FireModels.scale(state.blue ? 0x8CB4FF : 0xFFB070, heat * state.grow);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(tex), (p, buffer) -> mesh.submitLoops(p, buffer,
				0, BEAT_FRAMES, beat, BEAT_FRAMES, STOOP_FRAMES, tremble, stoop, 0f, -scroll, 0xFFFFFF, 0.95f, WindModels.FULL_BRIGHT, false));
		collector.order(2).submitCustomGeometry(pose, SoftGlow.over(tex), (p, buffer) -> mesh.submitLoops(p, buffer,
				0, BEAT_FRAMES, beat, BEAT_FRAMES, STOOP_FRAMES, tremble, stoop, 0f, -scroll, glow, 1f, WindModels.FULL_BRIGHT, true));
		// soft light: the body's heart, the spread of the wings, the train behind
		int halo = FireModels.scale(state.blue ? 0x3F7CFF : 0xFF7A20, 0.3f * state.grow * heat);
		float span = 1.25f - 0.55f * stoop;
		collector.order(3).submitCustomGeometry(pose, SoftGlow.overType(), (p, buffer) -> {
			SoftGlow.blobOver(p, buffer, 0f, 0.02f, 0.1f, 0.5f, halo);
			SoftGlow.ellipsoidOver(p, buffer, 0f, 0.06f, 0f, span, 0.42f, 0.55f, FireModels.scale(halo, 0.7f));
			SoftGlow.ellipsoidOver(p, buffer, 0f, -0.05f, -1.05f, 0.5f, 0.3f, 0.95f, FireModels.scale(halo, 0.55f));
			SoftGlow.blobOver(p, buffer, 0f, 0.25f - 0.2f * stoop, 0.62f, 0.2f, FireModels.scale(halo, 0.9f));
		});
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	/** The look before decision 125 (a body, two beating wings and a tail of fire balls), if the mesh cannot be read. */
	private static void oldBird(PoseStack pose, SubmitNodeCollector collector, State state, float t) {
		part(pose, collector, state, 0, 0, 0, 0.9f, 0.8f, 2.2f);
		part(pose, collector, state, 0, 0.35f, 1.3f, 0.6f, 0.6f, 0.7f);
		float beat = (float) Math.sin(t * 0.45f) * 35f;
		for (int side = -1; side <= 1; side += 2) {
			pose.pushPose();
			pose.translate(side * 0.4f, 0.1f, 0.2f);
			WindModels.rotate(pose, Axis.ZP.rotationDegrees(side * beat));
			part(pose, collector, state, side * 1.9f, 0, 0, 3.8f, 0.25f, 1.6f);
			part(pose, collector, state, side * 3.8f, -0.1f, -0.6f, 1.8f, 0.2f, 1.1f);
			pose.popPose();
		}
		for (int k = 0; k < 4; k++) {
			float sway = (float) Math.sin(t * 0.3f + k) * 0.25f * k;
			part(pose, collector, state, sway, -0.1f * k, -1.4f - k * 0.9f, 0.7f - k * 0.1f, 0.25f, 1.2f);
		}
	}

	private static void part(PoseStack pose, SubmitNodeCollector c, State st, float x, float y, float z, float sx, float sy, float sz) {
		pose.pushPose();
		pose.translate(x, y, z);
		pose.scale(sx, sy, sz);
		FireModels.fire(c, WindModels.ball(), st, pose, st.blue, 0xF4FFFFFF);
		pose.scale(1.4f, 1.6f, 1.3f);
		FireModels.glow(c, WindModels.ball(), st, pose, st.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(st.blue), 0.6f);
		pose.popPose();
	}
}
