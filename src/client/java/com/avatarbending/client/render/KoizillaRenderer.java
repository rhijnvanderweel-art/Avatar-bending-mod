package com.avatarbending.client.render;

import java.util.Arrays;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.render.model.RigAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;

/**
 * Draws the Koizilla (decision 126): a giant of glowing water, a hundred blocks tall, from a rigged model made in
 * Blender ({@code tools/blender/build_koizilla.py}, {@code models/rig/koizilla.abr}). Every frame the skeleton is
 * posed for what the giant is doing ({@link KoizillaPoser}, {@link KoizillaRig}) and the mesh is moved with it here on
 * the CPU; its surface ripples and its water runs down it.
 *
 * <ul>
 * <li><b>The spirit's glow</b>: the body is drawn see-through and bright (it ignores the world's light), drawn again
 * added on top in light blue, and soft light hangs on its eyes, its mouth, the core in its chest where its rider
 * floats, its striking hands, and round the whole of it.</li>
 * <li><b>In water</b>: nothing below the water's surface is drawn (vertices under it are flattened onto it, triangles
 * wholly under it are left out). Where the body comes out of the water, water clings to it: a second, thicker skin
 * round the body from the surface upwards, swollen at the waterline and thinning into slow, uneven tongues that end by
 * the stomach ({@code clingTop}), like something thick and sticky letting go of it.</li>
 * <li><b>In first person</b> its rider sees only the arms (the camera is inside the chest).</li>
 * <li>What it holds lies in its right palm: a lump of ground as its real blocks; a creature rides there itself.</li>
 * </ul>
 */
public class KoizillaRenderer extends EntityRenderer<KoizillaEntity, KoizillaRenderer.State> {
	private static final Identifier RIG = AvatarBending.id("models/rig/koizilla.abr");
	private static final Identifier WATER = AvatarBending.id("textures/entity/water/tsunami.png");
	/** The first and last arm bones of the rig (upper_l .. fingers_r). */
	private static final int ARM_FIRST = 7, ARM_LAST = 14;

	public static class State extends EntityRenderState {
		RigAsset rig;
		float yaw, scale, seat, time, grow, hurt, strike, jaw;
		/** The water's surface in model space (NaN: not in water), and how far above it water clings. */
		float waterline = Float.NaN, clingBand;
		boolean firstPerson;
		float[] pos, nrm;
		boolean[] under;
		final Vector3f eyeL = new Vector3f(), eyeR = new Vector3f(), core = new Vector3f(), palmL = new Vector3f(), palmR = new Vector3f(),
				mouth = new Vector3f();
		List<int[]> lump = List.of();
		BlockPos at = BlockPos.ZERO;
	}

	public KoizillaRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected boolean affectedByCulling(KoizillaEntity entity) {
		// a hundred blocks of giant round a half-block box
		return false;
	}

	@Override
	public void extractRenderState(KoizillaEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		ConfigTree.Section c = BendingConfig.get().section("koizilla");
		RigAsset rig = RigAsset.get(RIG);
		state.rig = rig;
		state.yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.scale = entity.scale(partialTick);
		state.seat = (float) entity.seat(partialTick);
		state.grow = entity.grow(partialTick);
		state.time = entity.tickCount + partialTick;
		state.at = entity.blockPosition();
		state.lump = entity.hold() == KoizillaEntity.HOLD_LUMP ? entity.lump() : List.of();
		LivingEntity rider = entity.rider();
		state.hurt = rider == null ? 0f : Mth.clamp(rider.hurtTime / 10f, 0f, 1f);
		Minecraft mc = Minecraft.getInstance();
		state.firstPerson = rider != null && rider == mc.player && mc.options.getCameraType().isFirstPerson() && !Cinema.inCutscene();
		state.pos = null;
		if (rig == null || state.scale < 0.02f) return;
		KoizillaRig.Pose pose = KoizillaPoser.pose(entity, partialTick);
		Matrix4f[] bones = KoizillaRig.solve(rig, pose);
		float[] pos = new float[rig.vertices * 3], nrm = new float[rig.vertices * 3];
		rig.skin(bones, pos, nrm);
		state.jaw = pose.jaw;
		// how hard it is striking right now (the hands light up as a blow lands)
		int action = entity.action();
		float age = entity.actionAge(partialTick);
		state.strike = action == KoizillaEntity.PUNCH || action == KoizillaEntity.SMASH || action == KoizillaEntity.SPIKES || action == KoizillaEntity.PUSH
				? Mth.clamp(1f - Math.abs(age - 9f) / 9f, 0f, 1f) : action == KoizillaEntity.DOMAIN || action == KoizillaEntity.RAISE ? Mth.clamp(age / 30f, 0f, 1f) : 0f;
		rig.marker(rig.marker("eye_l"), bones, state.eyeL);
		rig.marker(rig.marker("eye_r"), bones, state.eyeR);
		rig.marker(rig.marker("core"), bones, state.core);
		rig.marker(rig.marker("palm_l"), bones, state.palmL);
		rig.marker(rig.marker("palm_r"), bones, state.palmR);
		rig.marker(rig.marker("mouth"), bones, state.mouth);
		// the surface is alive: it ripples along its normals, most where the model says the water runs
		float t = state.time;
		for (int i = 0; i < rig.vertices; i++) {
			float f = rig.flow[i];
			if (f <= 0.01f) continue;
			int k = i * 3;
			float w = 0.02f * f * (Mth.sin(t * 0.13f + pos[k + 1] * 7f + pos[k] * 5f) + 0.5f * Mth.sin(t * 0.31f + pos[k + 2] * 9f - pos[k + 1] * 4f));
			pos[k] += nrm[k] * w;
			pos[k + 1] += nrm[k + 1] * w * 0.4f;
			pos[k + 2] += nrm[k + 2] * w;
		}
		// in water: nothing below the surface
		boolean[] under = new boolean[rig.vertices];
		state.waterline = Float.NaN;
		if (entity.swimming()) {
			float line = (float) ((entity.waterY() - entity.baseY(partialTick)) / state.scale);
			if (line > 0.02f) {
				state.waterline = line;
				state.clingBand = Math.max(0.02f, Math.min(c.f("clingBand") / state.scale, c.f("clingTop") * KoizillaEntity.MODEL_HEIGHT - line));
				for (int i = 0; i < rig.vertices; i++) {
					if (pos[i * 3 + 1] < line) {
						pos[i * 3 + 1] = line;
						under[i] = true;
					}
				}
			}
		}
		state.pos = pos;
		state.nrm = nrm;
		state.under = under;
	}

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (st.pos == null || st.rig == null) {
			super.submit(st, pose, collector, camera);
			return;
		}
		pose.pushPose();
		pose.translate(0f, -st.seat, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-st.yaw));
		pose.scale(st.scale, st.scale, st.scale);
		// it brightens out of the light it was born in, and flashes pale when it is hurt
		float born = Mth.clamp(st.grow * 1.6f, 0f, 1f);
		float alpha = 0.92f * born;
		int tint = st.hurt > 0f ? mix(0xFFFFFF, 0xFFD0D8, st.hurt) : 0xFFFFFF;
		int glow = scale(st.hurt > 0f ? mix(0x58B4FF, 0xFFC8D4, st.hurt) : 0x58B4FF, (0.34f + 0.12f * Mth.sin(st.time * 0.07f) + 0.5f * (1f - born)) * (st.firstPerson ? 0.5f : 1f));
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> body(st, p, buffer, tint, alpha, true));
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(WATER), (p, buffer) -> body(st, p, buffer, glow, 1f, false));
		if (!Float.isNaN(st.waterline)) {
			collector.order(3).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> cling(st, p, buffer, born));
		}
		collector.order(4).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> lights(st, p, buffer, born));
		if (!st.lump.isEmpty() && (Float.isNaN(st.waterline) || st.palmR.y > st.waterline)) {
			// the lump of ground in its right palm, in blocks again
			pose.pushPose();
			pose.translate(st.palmR.x, st.palmR.y, st.palmR.z);
			pose.scale(1f / st.scale, 1f / st.scale, 1f / st.scale);
			pose.translate(0f, 3.2f, 0f);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(12f));
			BlockCubes.submit(collector, pose, LumpCubes.of(st.lump, st.at), st.lightCoords);
			pose.popPose();
		}
		pose.popPose();
		super.submit(st, pose, collector, camera);
	}

	private static int scale(int rgb, float f) {
		f = Math.max(0f, f);
		int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * f)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * f)), b = Math.min(255, (int) ((rgb & 0xFF) * f));
		return r << 16 | g << 8 | b;
	}

	private static int mix(int a, int b, float t) {
		int r = (int) Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF), g = (int) Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF),
				bl = (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
		return r << 16 | g << 8 | bl;
	}

	/** True if the triangle starting at {@code k} is drawn: not wholly under water, and in first person only the arms. */
	private static boolean shown(State st, int k) {
		RigAsset rig = st.rig;
		int a = rig.tris[k], b = rig.tris[k + 1], c = rig.tris[k + 2];
		if (st.under[a] && st.under[b] && st.under[c]) return false;
		if (!st.firstPerson) return true;
		return arm(rig.bone0[a]) && arm(rig.bone0[b]) && arm(rig.bone0[c]);
	}

	private static boolean arm(int bone) {
		return bone >= ARM_FIRST && bone <= ARM_LAST;
	}

	/**
	 * The body's triangles. {@code sorted}: from the farthest to the nearest as the camera sees them, so the see-through
	 * water blends right from every side (the added glow needs no order).
	 */
	private static void body(State st, PoseStack.Pose p, VertexConsumer buffer, int tint, float alpha, boolean sorted) {
		RigAsset rig = st.rig;
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		// the water runs down the body
		float du = 0.02f * Mth.sin(st.time * 0.02f), dv = -st.time * 0.006f;
		int n = rig.tris.length / 3;
		if (!sorted) {
			for (int k = 0; k < n; k++) {
				if (shown(st, k * 3)) triangle(st, p, buffer, k * 3, du, dv, tr, tg, tb, alpha);
			}
			return;
		}
		Vector3f cam = new Matrix4f(p.pose()).invert().transformPosition(new Vector3f());
		long[] order = new long[n];
		int count = 0;
		float[] pos = st.pos;
		for (int k = 0; k < n; k++) {
			if (!shown(st, k * 3)) continue;
			float d = 0;
			for (int c = 0; c < 3; c++) {
				int s = rig.tris[k * 3 + c] * 3;
				float dx = pos[s] - cam.x, dy = pos[s + 1] - cam.y, dz = pos[s + 2] - cam.z;
				d += dx * dx + dy * dy + dz * dz;
			}
			// the bits of a positive float sort like the float: distance in the high bits, the triangle in the low ones
			order[count++] = (long) Float.floatToIntBits(d) << 32 | k;
		}
		Arrays.sort(order, 0, count);
		for (int o = count - 1; o >= 0; o--) triangle(st, p, buffer, (int) (order[o] & 0xFFFFFFFFL) * 3, du, dv, tr, tg, tb, alpha);
	}

	private static void triangle(State st, PoseStack.Pose p, VertexConsumer buffer, int k, float du, float dv, float tr, float tg, float tb, float alpha) {
		int[] tris = st.rig.tris;
		// the buffer takes quads: a triangle is a quad with its last corner doubled
		vertex(st, p, buffer, tris[k], du, dv, tr, tg, tb, alpha);
		vertex(st, p, buffer, tris[k + 1], du, dv, tr, tg, tb, alpha);
		vertex(st, p, buffer, tris[k + 2], du, dv, tr, tg, tb, alpha);
		vertex(st, p, buffer, tris[k + 2], du, dv, tr, tg, tb, alpha);
	}

	private static void vertex(State st, PoseStack.Pose p, VertexConsumer buffer, int i, float du, float dv, float tr, float tg, float tb, float alpha) {
		RigAsset rig = st.rig;
		int s = i * 3, c = rig.color[i];
		int ca = Math.min(255, (int) (((c >>> 24) & 0xFF) * alpha));
		int cr = (int) (((c >> 16) & 0xFF) * tr), cg = (int) (((c >> 8) & 0xFF) * tg), cb = (int) ((c & 0xFF) * tb);
		buffer.addVertex(p, st.pos[s], st.pos[s + 1], st.pos[s + 2]).setColor(ca << 24 | cr << 16 | cg << 8 | cb).setUv(rig.u[i] + du, rig.v[i] + dv)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, st.nrm[s], st.nrm[s + 1], st.nrm[s + 2]);
	}

	/**
	 * The water that clings to the body where it leaves the sea: the body's own skin again from the waterline up to
	 * {@code clingBand} above it, pushed outwards (most at the waterline, where it also spreads into a foot on the
	 * surface) and fading upwards. How high it reaches differs round the body and creeps slowly, so it hangs on in
	 * tongues and lets go unevenly, like something thick.
	 */
	private static void cling(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		RigAsset rig = st.rig;
		float line = st.waterline, band = st.clingBand, t = st.time;
		float[] pos = st.pos, nrm = st.nrm;
		float dv = -t * 0.0015f; // it runs down far slower than the body's water
		int n = rig.tris.length / 3;
		float[] vx = new float[3], vy = new float[3], vz = new float[3], va = new float[3];
		for (int k = 0; k < n; k++) {
			if (!shown(st, k * 3)) continue;
			boolean any = false;
			for (int c = 0; c < 3; c++) {
				int i = rig.tris[k * 3 + c], s = i * 3;
				float up = Mth.clamp((pos[s + 1] - line) / band, 0f, 1f);
				float round = (float) Math.atan2(pos[s], pos[s + 2]);
				// how far up the water still hangs on at this side of the body: 0.3 .. 1 of the band, creeping
				float reach = 0.3f + 0.7f * (0.5f + 0.5f * Mth.sin(round * 5f + 1.3f * Mth.sin(round * 3f + t * 0.02f) + t * 0.008f));
				float a = up >= reach ? 0f : (float) Math.pow(1f - up / reach, 0.7);
				float bulge = 0.02f + 0.07f * (1f - up) * (1f - up);
				float foot = 0.06f * (1f - up) * (1f - up) * (1f - up);
				float hx = nrm[s], hz = nrm[s + 2];
				float hl = Mth.sqrt(hx * hx + hz * hz);
				if (hl > 1e-4f) {
					hx /= hl;
					hz /= hl;
				}
				vx[c] = pos[s] + nrm[s] * bulge + hx * foot;
				vy[c] = pos[s + 1] + nrm[s + 1] * bulge * 0.3f;
				vz[c] = pos[s + 2] + nrm[s + 2] * bulge + hz * foot;
				va[c] = a;
				if (a > 0.01f) any = true;
			}
			if (!any) continue;
			for (int q = 0; q < 4; q++) {
				int c = Math.min(q, 2);
				int i = rig.tris[k * 3 + c], s = i * 3;
				int alpha = (int) (235 * va[c] * born);
				buffer.addVertex(p, vx[c], vy[c], vz[c]).setColor(alpha << 24 | 0xDDF2FF).setUv(rig.u[i] * 0.6f, rig.v[i] * 0.6f + dv)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, nrm[s], nrm[s + 1], nrm[s + 2]);
			}
		}
	}

	/** Soft light: the eyes, the mouth, the core in the chest, the hands when it strikes or casts, and round all of it. */
	private static void lights(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		float pulse = 0.85f + 0.15f * Mth.sin(st.time * 0.09f);
		float line = Float.isNaN(st.waterline) ? -1e9f : st.waterline;
		if (st.strike > 0.02f) {
			int hand = scale(0xA8E4FF, 0.75f * st.strike * born);
			if (st.palmL.y > line) SoftGlow.blob(p, buffer, st.palmL.x, st.palmL.y, st.palmL.z, 0.3f, hand);
			if (st.palmR.y > line) SoftGlow.blob(p, buffer, st.palmR.x, st.palmR.y, st.palmR.z, 0.3f, hand);
		}
		if (st.firstPerson) return; // the camera sits in the chest: the body's own light would only blind it
		int eye = scale(0xFFFFFF, 0.95f * born);
		SoftGlow.blob(p, buffer, st.eyeL.x, st.eyeL.y, st.eyeL.z, 0.11f, eye);
		SoftGlow.blob(p, buffer, st.eyeR.x, st.eyeR.y, st.eyeR.z, 0.11f, eye);
		SoftGlow.blob(p, buffer, st.mouth.x, st.mouth.y, st.mouth.z, 0.1f + 0.12f * st.jaw, scale(0xBFEAFF, (0.25f + 0.6f * st.jaw) * born));
		// the core, where the one who became it floats
		SoftGlow.blob(p, buffer, st.core.x, st.core.y, st.core.z, 0.2f, scale(0xFFFFFF, 0.9f * pulse * born));
		SoftGlow.blob(p, buffer, st.core.x, st.core.y, st.core.z, 0.55f, scale(0x8FD2FF, 0.7f * pulse * born));
		// the spirit's own light round the whole body (more while it is new)
		float halo = (0.24f + 0.5f * (1f - born)) * pulse;
		float mid = Math.max(1.7f, line + 0.9f);
		SoftGlow.ellipsoid(p, buffer, 0f, mid, 0f, 1.6f, 1.75f, 1.1f, scale(0x2F7BE0, halo));
		SoftGlow.ellipsoid(p, buffer, 0f, mid + 0.5f, 0.1f, 0.9f, 0.9f, 0.8f, scale(0x4FA0FF, halo * 0.8f));
	}
}
