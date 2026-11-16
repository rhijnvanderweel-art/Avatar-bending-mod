package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
 * Draws the Koizilla (decisions 126, 127): a giant of glowing water, a hundred blocks tall, from a rigged model made in
 * Blender ({@code tools/blender/build_koizilla.py}, {@code models/rig/koizilla.abr}) with a painted texture. Every frame
 * the skeleton is posed for what the giant is doing ({@link KoizillaPoser}, {@link KoizillaRig}) and the mesh is moved
 * with it here on the CPU.
 *
 * <p>Decision 127: the body is solid. It used to be drawn see-through, and 26.3's see-through entity drawing neither
 * hides what is behind nor what is drawn after it (clouds, water), so the sky and the sea showed through the giant. Now:
 * <ul>
 * <li><b>The body</b>, opaque ({@code entitySolid}), with its painted skin: spots, the face's mask and markings, the
 * crest, the whiskers. Every normal points up, so vanilla's directional light leaves it at full brightness, and the
 * shading (a soft light from above and the front, and the occlusion baked into the model) is done here.</li>
 * <li><b>The spirit's glow</b>, added on top as light: the glow map (the eyes, the markings, the whiskers, the crest's
 * edges, the claws, the swirl in the chest; pulsing slowly), a light-blue rim wherever the surface turns away from the
 * camera (the glowing outline of the pictures), and a shimmer of water caustics running down the body.</li>
 * <li><b>The water</b>, see-through: the skirt of curling waves at its foot and the skin of water over the hollow in its
 * chest where its rider floats, both flowing; a soft halo of light round the whole giant.</li>
 * <li><b>In water</b> nothing below the surface is drawn; where the body leaves the water, water clings to it up to its
 * stomach, and a skin of foam closes the cut at the waterline.</li>
 * <li><b>In first person</b> its rider sees only its arms.</li>
 * </ul>
 */
public class KoizillaRenderer extends EntityRenderer<KoizillaEntity, KoizillaRenderer.State> {
	private static final Identifier RIG = AvatarBending.id("models/rig/koizilla.abr");
	private static final Identifier BODY = AvatarBending.id("textures/entity/koizilla/body.png");
	private static final Identifier GLOW = AvatarBending.id("textures/entity/koizilla/glow.png");
	private static final Identifier RIM = AvatarBending.id("textures/entity/koizilla/rim.png");
	private static final Identifier CAUSTICS = AvatarBending.id("textures/entity/koizilla/caustics.png");
	private static final Identifier CORE = AvatarBending.id("textures/entity/koizilla/core.png");
	private static final Identifier WATER = AvatarBending.id("textures/entity/water/tsunami.png");

	/** Arrays reused from frame to frame for each giant (the skinned mesh is large). */
	private static final class Buffers {
		float[] pos, nrm, shade, rim, facing;
		boolean[] under, arm;
		/** Where each palm has been while striking, in model space: x, y, z, the time it was there. */
		final java.util.ArrayDeque<float[]> trailL = new java.util.ArrayDeque<>(), trailR = new java.util.ArrayDeque<>();
	}

	private static final Map<Integer, Buffers> BUFFERS = new HashMap<>();

	public static class State extends EntityRenderState {
		RigAsset rig;
		Buffers buf;
		float yaw, scale, seat, time, grow, hurt, strike, jaw;
		/** Decision 129: how far it has melted into water as it ends (0..1), and how much water still runs off it after it stood up out of its water form. */
		float melt, wet;
		/** The water's surface in model space (NaN: not in water), and how far above it water clings. */
		float waterline = Float.NaN, clingBand;
		boolean firstPerson;
		/** The camera in model space. */
		final Vector3f cam = new Vector3f();
		final Vector3f eyeL = new Vector3f(), eyeR = new Vector3f(), core = new Vector3f(), palmL = new Vector3f(), palmR = new Vector3f(),
				mouth = new Vector3f(), crown = new Vector3f(), chestFront = new Vector3f();
		List<int[]> lump = List.of();
		BlockPos at = BlockPos.ZERO;
		boolean rimPass, shimmerPass, bubble;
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
		// decision 129: ending, it no longer shrinks away: it keeps its size and slumps into a great pool of water
		state.melt = entity.melt(partialTick);
		if (state.melt > 0f) {
			state.scale = entity.fullHeight() * entity.risen(partialTick) / KoizillaEntity.MODEL_HEIGHT;
			state.seat = (float) Math.max(0.9, KoizillaEntity.CHEST * state.scale);
			state.grow = 1f;
		}
		float risenAge = entity.risenAge(partialTick);
		state.wet = risenAge < 0f ? 0f : Mth.clamp(1f - risenAge / 30f, 0f, 1f);
		state.time = entity.tickCount + partialTick;
		state.at = entity.blockPosition();
		state.lump = entity.hold() == KoizillaEntity.HOLD_LUMP ? entity.lump() : List.of();
		LivingEntity rider = entity.rider();
		state.hurt = rider == null ? 0f : Mth.clamp(rider.hurtTime / 10f, 0f, 1f);
		Minecraft mc = Minecraft.getInstance();
		state.firstPerson = rider != null && rider == mc.player && mc.options.getCameraType().isFirstPerson() && !Cinema.inCutscene();
		state.buf = null;
		if (rig == null || state.scale < 0.02f) return;
		if (BUFFERS.size() > 8) BUFFERS.clear();
		Buffers buf = BUFFERS.computeIfAbsent(entity.getId(), id -> new Buffers());
		if (buf.pos == null || buf.pos.length != rig.vertices * 3) {
			buf.pos = new float[rig.vertices * 3];
			buf.nrm = new float[rig.vertices * 3];
			buf.shade = new float[rig.vertices];
			buf.rim = new float[rig.vertices];
			buf.facing = new float[rig.vertices];
			buf.under = new boolean[rig.vertices];
			buf.arm = new boolean[rig.vertices];
			String[] armBones = {"upper_l", "fore_l", "hand_l", "fingers_l", "thumb_l", "upper_r", "fore_r", "hand_r", "fingers_r", "thumb_r"};
			boolean[] isArm = new boolean[rig.bones];
			for (String b : armBones) {
				int i = rig.bone(b);
				if (i >= 0) isArm[i] = true;
			}
			for (int i = 0; i < rig.vertices; i++) buf.arm[i] = isArm[rig.bone[i * 4]];
		}
		state.buf = buf;
		KoizillaRig.Pose pose = KoizillaPoser.pose(rig, entity, partialTick);
		Matrix4f[] bones = KoizillaRig.solve(rig, pose);
		float[] pos = buf.pos, nrm = buf.nrm;
		rig.skin(bones, pos, nrm);
		state.jaw = pose.jaw;
		// how hard it is striking right now (the hands light up as a blow lands, and trail light behind them)
		int action = entity.action();
		float age = entity.actionAge(partialTick);
		ConfigTree.Section fists = BendingConfig.get().section("abilities.koizilla.fists");
		float hit = switch (action) {
			case KoizillaEntity.PUNCH -> fists.f("punchHitTick");
			case KoizillaEntity.SMASH -> fists.f("smashHitTick");
			case KoizillaEntity.THROW -> fists.f("throwReleaseTick");
			case KoizillaEntity.SPIKES -> BendingConfig.get().f("abilities.koizilla.ice_spikes.castTicks") + 2f;
			case KoizillaEntity.PUSH -> 5f;
			default -> -1f;
		};
		state.strike = hit > 0f ? Mth.clamp(1f - Math.abs(age - hit) / Math.max(2f, hit * 0.6f), 0f, 1f)
				: action == KoizillaEntity.DOMAIN || action == KoizillaEntity.RAISE ? Mth.clamp(age / 30f, 0f, 1f) : 0f;
		state.bubble = entity.hold() == KoizillaEntity.HOLD_ENTITY;
		marker(rig, bones, "eye_l", state.eyeL);
		marker(rig, bones, "eye_r", state.eyeR);
		marker(rig, bones, "core", state.core);
		marker(rig, bones, "palm_l", state.palmL);
		marker(rig, bones, "palm_r", state.palmR);
		marker(rig, bones, "mouth", state.mouth);
		marker(rig, bones, "crown", state.crown);
		marker(rig, bones, "chest_front", state.chestFront);
		// the rider and a held creature follow the pose on this client
		entity.posed(state.core, state.palmR);
		int side = entity.arm();
		boolean drive = state.strike > 0.15f && age <= hit + 2f;
		boolean both = side == KoizillaEntity.BOTH;
		trail(buf.trailL, state.palmL, state.time, drive && (side == KoizillaEntity.LEFT || both));
		trail(buf.trailR, state.palmR, state.time, drive && (side == KoizillaEntity.RIGHT || both));
		// the surface is alive: it ripples along its normals, most where the model says the water runs
		float t = state.time;
		for (int i = 0; i < rig.vertices; i++) {
			float f = rig.flow[i];
			if (f <= 0.01f) continue;
			int k = i * 3;
			float w = 0.012f * f * (Mth.sin(t * 0.13f + pos[k + 1] * 7f + pos[k] * 5f) + 0.5f * Mth.sin(t * 0.31f + pos[k + 2] * 9f - pos[k + 1] * 4f));
			pos[k] += nrm[k] * w;
			pos[k + 1] += nrm[k + 1] * w * 0.4f;
			pos[k + 2] += nrm[k + 2] * w;
		}
		// the camera in model space: for the rim and for which side faces it
		{
			net.minecraft.world.phys.Vec3 cw = mc.gameRenderer.mainCamera().position();
			double ex = Mth.lerp(partialTick, entity.xo, entity.getX()), ey = Mth.lerp(partialTick, entity.yo, entity.getY()) - state.seat,
					ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
			double dx = cw.x - ex, dy = cw.y - ey, dz = cw.z - ez;
			double yaw = Math.toRadians(state.yaw);
			// undo the giant's turn (drawn with a turn of -yaw about y) and its size
			double mx = dx * Math.cos(yaw) + dz * Math.sin(yaw), mz = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
			state.cam.set((float) (mx / state.scale), (float) (dy / state.scale), (float) (mz / state.scale));
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			state.rimPass = dist < c.d("glowDistance");
			state.shimmerPass = c.b("shimmer") && dist < c.d("glowDistance") * 0.6;
		}
		// shading and rim, per vertex: a soft light from above and the front, the occlusion baked into the model
		float lx = 0.30f, ly = 0.85f, lz = 0.43f;
		for (int i = 0; i < rig.vertices; i++) {
			int k = i * 3;
			float nl = nrm[k] * lx + nrm[k + 1] * ly + nrm[k + 2] * lz;
			buf.shade[i] = 0.80f + 0.20f * Math.max(0f, nl);
			float vx = state.cam.x - pos[k], vy = state.cam.y - pos[k + 1], vz = state.cam.z - pos[k + 2];
			float vl = Mth.sqrt(vx * vx + vy * vy + vz * vz);
			float facing = vl > 1e-6f ? (nrm[k] * vx + nrm[k + 1] * vy + nrm[k + 2] * vz) / vl : 1f;
			float edge = 1f - Math.abs(facing);
			buf.facing[i] = facing;
			buf.rim[i] = facing < -0.3f ? 0f : edge * edge * edge;
		}
		// melting (decision 129): it sinks into itself and spreads out over the ground like spilt water
		if (state.melt > 0f) {
			float m = state.melt * state.melt * (3f - 2f * state.melt);
			float down = 1f - 0.93f * m, out = 1f + 0.55f * m;
			for (int i = 0; i < rig.vertices; i++) {
				int k = i * 3;
				pos[k] *= out;
				pos[k + 1] *= down;
				pos[k + 2] *= out;
			}
			for (Vector3f v : new Vector3f[] {state.eyeL, state.eyeR, state.core, state.palmL, state.palmR, state.mouth, state.crown, state.chestFront}) {
				v.set(v.x * out, v.y * down, v.z * out);
			}
		}
		// in water: nothing below the surface
		boolean[] under = buf.under;
		java.util.Arrays.fill(under, false);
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
	}

	/** How long a striking palm's trail lasts, in ticks. */
	private static final float TRAIL_TICKS = 3f;

	/** Remembers where a striking palm is (dropping what is older than {@link #TRAIL_TICKS}). */
	private static void trail(java.util.ArrayDeque<float[]> t, Vector3f palm, float time, boolean on) {
		while (!t.isEmpty() && time - t.peekFirst()[3] > TRAIL_TICKS) t.pollFirst();
		if (t.size() > 0 && time < t.peekLast()[3]) t.clear(); // time went back: a new giant with the same id
		if (!on) return;
		float[] last = t.peekLast();
		if (last != null && Math.abs(last[0] - palm.x) + Math.abs(last[1] - palm.y) + Math.abs(last[2] - palm.z) < 0.01f) return;
		if (t.size() > 32) t.pollFirst();
		t.addLast(new float[] {palm.x, palm.y, palm.z, time});
	}

	private static void marker(RigAsset rig, Matrix4f[] bones, String name, Vector3f out) {
		int m = rig.marker(name);
		if (m >= 0) rig.marker(m, bones, out);
	}

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (st.buf == null || st.rig == null) {
			super.submit(st, pose, collector, camera);
			return;
		}
		pose.pushPose();
		pose.translate(0f, -st.seat, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-st.yaw));
		pose.scale(st.scale, st.scale, st.scale);
		if (st.melt > 0f) {
			// decision 129: it has become water: no solid body any more, only water slumping into a pool, La's light dimming
			float a = 0.9f * (1f - st.melt * st.melt * st.melt);
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> waterBody(st, p, buffer, a));
			collector.order(4).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> lights(st, p, buffer, 1f - st.melt));
			pose.popPose();
			super.submit(st, pose, collector, camera);
			return;
		}
		// it brightens out of the light it was born in, and flashes pale when it is hurt
		float born = Mth.clamp(st.grow * 1.6f, 0f, 1f);
		int tint = st.hurt > 0f ? mix(0xFFFFFF, 0xFFC4CF, st.hurt * 0.8f) : 0xFFFFFF;
		float pulse = 0.82f + 0.18f * Mth.sin(st.time * 0.09f);
		collector.order(0).submitCustomGeometry(pose, RenderTypes.entitySolid(BODY), (p, buffer) -> body(st, p, buffer, tint));
		if (st.wet > 0f) {
			// just stood up out of its water form (decision 129): the water it was made of runs off it
			float a = 0.85f * st.wet;
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> waterBody(st, p, buffer, a));
		}
		int glowTint = scale(0xFFFFFF, pulse * born * (st.firstPerson ? 0.7f : 1f));
		collector.order(1).submitCustomGeometry(pose, RenderTypes.energySwirl(GLOW, 0f, 0f), (p, buffer) -> glow(st, p, buffer, glowTint));
		if (st.rimPass && !st.firstPerson) {
			int rimColor = scale(0x59C2FF, (0.85f + 0.3f * (1f - born)) * born);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.energySwirl(RIM, 0f, 0f), (p, buffer) -> rim(st, p, buffer, rimColor));
		}
		if (st.shimmerPass && !st.firstPerson) {
			float t = st.time;
			collector.order(1).submitCustomGeometry(pose, RenderTypes.energySwirl(CAUSTICS, 0.08f * Mth.sin(t * 0.013f), (-t * 0.0045f) % 1f),
					(p, buffer) -> shimmer(st, p, buffer, scale(0x2E5C78, born)));
		}
		if (st.buf.trailL.size() > 1 || st.buf.trailR.size() > 1) {
			collector.order(1).submitCustomGeometry(pose, RenderTypes.energySwirl(RIM, 0f, 0f), (p, buffer) -> {
				ribbon(st, p, buffer, st.buf.trailL);
				ribbon(st, p, buffer, st.buf.trailR);
			});
		}
		if (st.bubble) {
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> bubble(st, p, buffer, born));
		}
		if (!st.firstPerson) {
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> skirt(st, p, buffer, born));
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(CORE), (p, buffer) -> membrane(st, p, buffer, born));
			if (!Float.isNaN(st.waterline)) {
				collector.order(3).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> cling(st, p, buffer, born));
			}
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

	static int scale(int rgb, float f) {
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
	private static boolean shown(State st, int[] tris, int k) {
		boolean[] under = st.buf.under;
		int a = tris[k], b = tris[k + 1], c = tris[k + 2];
		if (under[a] && under[b] && under[c]) return false;
		if (!st.firstPerson) return true;
		boolean[] arm = st.buf.arm;
		return arm[a] && arm[b] && arm[c];
	}

	private static void quad(VertexConsumer buffer, PoseStack.Pose p, float x, float y, float z, int argb, float u, float v, float nx, float ny,
			float nz) {
		buffer.addVertex(p, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT)
				.setNormal(p, nx, ny, nz);
	}

	/** The opaque body, shaded here (every normal up, so the game's own light leaves it at full brightness). */
	private static void body(State st, PoseStack.Pose p, VertexConsumer buffer, int tint) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("body");
		float[] pos = st.buf.pos, shade = st.buf.shade;
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		for (int k = 0; k < tris.length; k += 3) {
			if (!shown(st, tris, k)) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				int c = rig.color[i];
				float sh = shade[i];
				int r = Math.min(255, (int) (((c >> 16) & 0xFF) * sh * tr)), g = Math.min(255, (int) (((c >> 8) & 0xFF) * sh * tg)),
						b = Math.min(255, (int) ((c & 0xFF) * sh * tb));
				quad(buffer, p, pos[s], pos[s + 1], pos[s + 2], 0xFF000000 | r << 16 | g << 8 | b, rig.u[i], rig.v[i], 0f, 1f, 0f);
			}
		}
	}

	/** The body as water (decision 129): see-through, blue-green, its pattern the water's, slowly flowing upwards. */
	private static void waterBody(State st, PoseStack.Pose p, VertexConsumer buffer, float alpha) {
		waterMesh(st.rig, st.buf.pos, st.buf.nrm, p, buffer, alpha, st.time, st.buf.under);
	}

	private static void waterMesh(RigAsset rig, float[] pos, float[] nrm, PoseStack.Pose p, VertexConsumer buffer, float alpha, float time,
			boolean[] under) {
		int[] tris = rig.group("body");
		int a = Mth.clamp((int) (alpha * 255f), 0, 255);
		float flow = (time * 0.004f) % 1f;
		for (int k = 0; k < tris.length; k += 3) {
			if (under != null && under[tris[k]] && under[tris[k + 1]] && under[tris[k + 2]]) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				// lighter where the surface faces up, deeper blue on the flanks
				float up = Math.max(0f, nrm[s + 1]);
				int r = (int) (70 + 60 * up), g = (int) (170 + 50 * up), b = 230;
				buffer.addVertex(p, pos[s], pos[s + 1], pos[s + 2]).setColor(a << 24 | r << 16 | g << 8 | b)
						.setUv(pos[s] * 0.35f + pos[s + 2] * 0.2f, pos[s + 1] * 0.35f - flow).setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(WindModels.FULL_BRIGHT).setNormal(p, nrm[s], nrm[s + 1], nrm[s + 2]);
			}
		}
	}

	/** The giant's shape at rest, skinned once: what its water form swells into before it stands up again (decision 129). */
	private static float[] restPos, restNrm;

	/**
	 * Draws the giant's shape as water, {@code height} blocks tall, at the pose's origin (its foot), turned to {@code yaw}
	 * (degrees): the water form taking the giant's shape before the giant stands up out of it (decision 129).
	 */
	public static void submitWaterGiant(PoseStack pose, SubmitNodeCollector collector, float height, float yaw, float alpha, float time) {
		RigAsset rig = RigAsset.get(RIG);
		if (rig == null || alpha <= 0.01f) return;
		if (restPos == null || restPos.length != rig.vertices * 3) {
			float[] pos = new float[rig.vertices * 3], nrm = new float[rig.vertices * 3];
			rig.skin(KoizillaRig.solve(rig, new KoizillaRig.Pose()), pos, nrm);
			restPos = pos;
			restNrm = nrm;
		}
		float s = height / KoizillaEntity.MODEL_HEIGHT;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		pose.scale(s, s, s);
		float[] pos = restPos, nrm = restNrm;
		collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER),
				(p, buffer) -> waterMesh(rig, pos, nrm, p, buffer, alpha, time, null));
		pose.popPose();
	}

	/** The glow map, added as light over the parts of the body that have any. */
	private static void glow(State st, PoseStack.Pose p, VertexConsumer buffer, int tint) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("glow");
		float[] pos = st.buf.pos, nrm = st.buf.nrm;
		int argb = 0xFF000000 | tint;
		for (int k = 0; k < tris.length; k += 3) {
			if (!shown(st, tris, k)) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				quad(buffer, p, pos[s], pos[s + 1], pos[s + 2], argb, rig.u[i], rig.v[i], nrm[s], nrm[s + 1], nrm[s + 2]);
			}
		}
	}

	/** The glowing outline: light added where the surface turns away from the camera. */
	private static void rim(State st, PoseStack.Pose p, VertexConsumer buffer, int rgb) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("body");
		float[] pos = st.buf.pos, nrm = st.buf.nrm, rim = st.buf.rim;
		float cr = ((rgb >> 16) & 0xFF), cg = ((rgb >> 8) & 0xFF), cb = (rgb & 0xFF);
		for (int k = 0; k < tris.length; k += 3) {
			int a = tris[k], b = tris[k + 1], c = tris[k + 2];
			if (rim[a] < 0.04f && rim[b] < 0.04f && rim[c] < 0.04f) continue;
			if (!shown(st, tris, k)) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				float f = rim[i];
				int col = 0xFF000000 | Math.min(255, (int) (cr * f)) << 16 | Math.min(255, (int) (cg * f)) << 8 | Math.min(255, (int) (cb * f));
				quad(buffer, p, pos[s], pos[s + 1], pos[s + 2], col, 0.5f, 0.5f, nrm[s], nrm[s + 1], nrm[s + 2]);
			}
		}
	}

	/** Water caustics running down the body (a tiling texture laid on by the resting position, so it sticks to the body). */
	private static void shimmer(State st, PoseStack.Pose p, VertexConsumer buffer, int rgb) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("body");
		float[] pos = st.buf.pos, nrm = st.buf.nrm, facing = st.buf.facing;
		int argb = 0xFF000000 | rgb;
		for (int k = 0; k < tris.length; k += 3) {
			// only what faces the camera (the rest is hidden behind the body anyway)
			if (facing[tris[k]] < -0.15f && facing[tris[k + 1]] < -0.15f && facing[tris[k + 2]] < -0.15f) continue;
			if (!shown(st, tris, k)) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				float u = (rig.pos[s] * 1.6f + rig.pos[s + 2] * 1.25f), v = rig.pos[s + 1] * 1.4f;
				quad(buffer, p, pos[s], pos[s + 1], pos[s + 2], argb, u, v, nrm[s], nrm[s + 1], nrm[s + 2]);
			}
		}
	}

	/** The trail of light and water a striking fist leaves behind it, facing the camera, thinning and fading as it ages. */
	private static void ribbon(State st, PoseStack.Pose p, VertexConsumer buffer, java.util.ArrayDeque<float[]> trail) {
		if (trail.size() < 2) return;
		float[][] pts = trail.toArray(new float[0][]);
		Vector3f dir = new Vector3f(), view = new Vector3f(), side = new Vector3f();
		for (int i = 0; i < pts.length - 1; i++) {
			float[] a = pts[i], b = pts[i + 1];
			// a smear of the last moment of the blow: widest and brightest at the fist, thinning to nothing behind it
			float fa = Mth.clamp(1f - (st.time - a[3]) / TRAIL_TICKS, 0f, 1f), fb = Mth.clamp(1f - (st.time - b[3]) / TRAIL_TICKS, 0f, 1f);
			if (fa <= 0f && fb <= 0f) continue;
			dir.set(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
			view.set(st.cam.x - a[0], st.cam.y - a[1], st.cam.z - a[2]);
			dir.cross(view, side);
			if (side.lengthSquared() < 1e-12f) continue;
			side.normalize();
			float wa = 0.045f * fa, wb = 0.045f * fb;
			int ca = 0xFF000000 | scale(0x3C8CC8, fa * fa), cb = 0xFF000000 | scale(0x3C8CC8, fb * fb);
			quad(buffer, p, a[0] - side.x * wa, a[1] - side.y * wa, a[2] - side.z * wa, ca, 0.5f, 0.5f, 0f, 1f, 0f);
			quad(buffer, p, a[0] + side.x * wa, a[1] + side.y * wa, a[2] + side.z * wa, ca, 0.5f, 0.5f, 0f, 1f, 0f);
			quad(buffer, p, b[0] + side.x * wb, b[1] + side.y * wb, b[2] + side.z * wb, cb, 0.5f, 0.5f, 0f, 1f, 0f);
			quad(buffer, p, b[0] - side.x * wb, b[1] - side.y * wb, b[2] - side.z * wb, cb, 0.5f, 0.5f, 0f, 1f, 0f);
		}
	}

	/** A bubble of water round the creature in its hand, swirling. */
	private static void bubble(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		float cx = st.palmR.x, cy = st.palmR.y + 0.04f, cz = st.palmR.z, r = 0.065f;
		int rings = 10, sides = 18;
		float t = st.time * 0.01f;
		for (int i = 0; i < rings; i++) {
			for (int j = 0; j < sides; j++) {
				for (int q = 0; q < 4; q++) {
					int ii = i + (q >= 2 ? 1 : 0), jj = j + (q == 1 || q == 2 ? 1 : 0);
					double th = Math.PI * ii / rings, ph = 2 * Math.PI * jj / sides;
					float x = (float) (Math.sin(th) * Math.cos(ph)), y = (float) Math.cos(th), z = (float) (Math.sin(th) * Math.sin(ph));
					float wob = 1f + 0.06f * Mth.sin(st.time * 0.2f + (float) ph * 3f + (float) th * 2f);
					int alpha = (int) ((90 + 80 * Math.abs(y)) * born);
					quad(buffer, p, cx + x * r * wob, cy + y * r * wob, cz + z * r * wob, alpha << 24 | 0xBFE8FF, jj / (float) sides + t, ii / (float) rings,
							x, y, z);
				}
			}
		}
	}

	/** The skirt of curling waves at its foot: flowing, rippling, foaming at the lips. */
	private static void skirt(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("skirt");
		float[] pos = st.buf.pos;
		float t = st.time;
		float du = t * 0.004f, dv = -t * 0.012f;
		for (int k = 0; k < tris.length; k += 3) {
			if (st.buf.under[tris[k]] && st.buf.under[tris[k + 1]] && st.buf.under[tris[k + 2]]) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				int c = rig.color[i];
				int a = (int) (((c >>> 24) & 0xFF) * born);
				// the waves heave and run round
				float ang = (float) Math.atan2(pos[s + 2], pos[s]);
				float heave = 0.02f * Mth.sin(t * 0.15f + ang * 6f) * rig.flow[i];
				quad(buffer, p, pos[s], pos[s + 1] + heave, pos[s + 2], a << 24 | (c & 0xFFFFFF), rig.u[i] + du, rig.v[i] + dv, 0f, 1f, 0f);
			}
		}
	}

	/** The skin of water over the hollow in its chest, its swirl turning slowly. */
	private static void membrane(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("membrane");
		float[] pos = st.buf.pos;
		float ang = st.time * 0.03f, cs = Mth.cos(ang), sn = Mth.sin(ang);
		for (int k = 0; k < tris.length; k += 3) {
			if (!shown(st, tris, k)) continue;
			for (int q = 0; q < 4; q++) {
				int i = tris[k + Math.min(q, 2)], s = i * 3;
				int c = rig.color[i];
				int a = (int) (((c >>> 24) & 0xFF) * born);
				float u0 = rig.u[i] - 0.5f, v0 = rig.v[i] - 0.5f;
				quad(buffer, p, pos[s], pos[s + 1], pos[s + 2], a << 24 | (c & 0xFFFFFF), 0.5f + u0 * cs - v0 * sn, 0.5f + u0 * sn + v0 * cs, 0f, 1f, 0f);
			}
		}
	}

	/**
	 * The water that clings to the body where it leaves the sea: the body's own skin again from the waterline up to
	 * {@code clingBand} above it, pushed outwards (most at the waterline, where it also spreads into a foot on the
	 * surface) and fading upwards. How high it reaches differs round the body and creeps slowly, so it hangs on in
	 * tongues and lets go unevenly, like something thick. A disc of foam closes the cut at the waterline.
	 */
	private static void cling(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		RigAsset rig = st.rig;
		int[] tris = rig.group("body");
		float line = st.waterline, band = st.clingBand, t = st.time;
		float[] pos = st.buf.pos, nrm = st.buf.nrm;
		float dv = -t * 0.0015f;
		float[] vx = new float[3], vy = new float[3], vz = new float[3], va = new float[3];
		// the foam that closes the cut: the widest reach of the body at the waterline, round the axis
		int sectors = 40;
		float[] reach = new float[sectors];
		for (int i = 0; i < rig.vertices; i++) {
			int s = i * 3;
			if (Math.abs(pos[s + 1] - line) > 0.03f) continue;
			float r = Mth.sqrt(pos[s] * pos[s] + pos[s + 2] * pos[s + 2]);
			if (r > 0.9f) continue; // an arm dipping in the water, not the body
			int sec = Math.floorMod((int) Math.floor((Math.atan2(pos[s + 2], pos[s]) + Math.PI) / (2 * Math.PI) * sectors), sectors);
			reach[sec] = Math.max(reach[sec], r);
		}
		for (int sec = 0; sec < sectors; sec++) {
			float r0 = reach[sec], r1 = reach[(sec + 1) % sectors];
			if (r0 <= 0f || r1 <= 0f) continue;
			double a0 = sec * 2 * Math.PI / sectors - Math.PI, a1 = (sec + 1) * 2 * Math.PI / sectors - Math.PI;
			int foam = (int) (220 * born) << 24 | 0xE6F6FF;
			float y = line + 0.002f;
			quad(buffer, p, 0f, y, 0f, foam, 0.5f, 0.5f, 0f, 1f, 0f);
			quad(buffer, p, (float) Math.cos(a1) * r1 * 1.04f, y, (float) Math.sin(a1) * r1 * 1.04f, foam, 0.9f, 0.6f, 0f, 1f, 0f);
			quad(buffer, p, (float) Math.cos(a0) * r0 * 1.04f, y, (float) Math.sin(a0) * r0 * 1.04f, foam, 0.6f, 0.9f, 0f, 1f, 0f);
			quad(buffer, p, (float) Math.cos(a0) * r0 * 1.04f, y, (float) Math.sin(a0) * r0 * 1.04f, foam, 0.6f, 0.9f, 0f, 1f, 0f);
		}
		for (int k = 0; k < tris.length; k += 3) {
			if (!shown(st, tris, k)) continue;
			boolean any = false;
			for (int c = 0; c < 3; c++) {
				int i = tris[k + c], s = i * 3;
				float up = Mth.clamp((pos[s + 1] - line) / band, 0f, 1f);
				float round = (float) Math.atan2(pos[s], pos[s + 2]);
				// how far up the water still hangs on at this side of the body: 0.3 .. 1 of the band, creeping
				float reachUp = 0.3f + 0.7f * (0.5f + 0.5f * Mth.sin(round * 5f + 1.3f * Mth.sin(round * 3f + t * 0.02f) + t * 0.008f));
				float a = up >= reachUp ? 0f : (float) Math.pow(1f - up / reachUp, 0.7);
				float bulge = 0.012f + 0.04f * (1f - up) * (1f - up);
				float foot = 0.035f * (1f - up) * (1f - up) * (1f - up);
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
				int i = tris[k + c], s = i * 3;
				int alpha = (int) (235 * va[c] * born);
				buffer.addVertex(p, vx[c], vy[c], vz[c]).setColor(alpha << 24 | 0xCDEBFF).setUv(rig.u[i] * 6f, rig.v[i] * 6f + dv)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, nrm[s], nrm[s + 1], nrm[s + 2]);
			}
		}
	}

	/** Soft light: the eyes, the mouth, the core in the chest, the hands when it strikes or casts, a halo round it all. */
	private static void lights(State st, PoseStack.Pose p, VertexConsumer buffer, float born) {
		float pulse = 0.85f + 0.15f * Mth.sin(st.time * 0.09f);
		float line = Float.isNaN(st.waterline) ? -1e9f : st.waterline;
		if (st.strike > 0.02f) {
			// light in the striking hand: blue, not a white sun that hides the blow (seen in the game's own screenshots)
			int hand = scale(0x8FD8FF, 0.6f * st.strike * born);
			if (st.palmL.y > line) SoftGlow.blob(p, buffer, st.palmL.x, st.palmL.y, st.palmL.z, 0.26f, hand);
			if (st.palmR.y > line) SoftGlow.blob(p, buffer, st.palmR.x, st.palmR.y, st.palmR.z, 0.26f, hand);
		}
		if (st.firstPerson) return; // the camera sits in the chest: the body's own light would only blind it
		int eye = scale(0xFFFFFF, 0.95f * born);
		SoftGlow.blob(p, buffer, st.eyeL.x, st.eyeL.y, st.eyeL.z, 0.10f, eye);
		SoftGlow.blob(p, buffer, st.eyeR.x, st.eyeR.y, st.eyeR.z, 0.10f, eye);
		SoftGlow.blob(p, buffer, st.mouth.x, st.mouth.y, st.mouth.z, 0.08f + 0.1f * st.jaw, scale(0xCFF0FF, (0.15f + 0.5f * st.jaw) * born));
		// the core, where the one who became it floats
		SoftGlow.blob(p, buffer, st.core.x, st.core.y, st.core.z, 0.13f, scale(0xFFFFFF, 0.95f * pulse * born));
		SoftGlow.blob(p, buffer, st.core.x, st.core.y, st.core.z, 0.36f, scale(0x9FDCFF, 0.55f * pulse * born));
		// the spirit's own light round the whole body (more while it is new): a faint haze, never a veil
		float halo = (0.16f + 0.4f * (1f - born)) * pulse;
		float mid = Math.max(1.75f, line + 0.9f);
		SoftGlow.ellipsoid(p, buffer, 0f, mid, 0f, 1.75f, 1.85f, 1.2f, scale(0x7FC8FF, halo));
		SoftGlow.ellipsoid(p, buffer, st.crown.x * 0.5f, st.crown.y - 0.45f, st.crown.z * 0.5f, 0.85f, 0.7f, 0.75f, scale(0xA8DDFF, halo * 0.9f));
	}

	/** Forgets the giants that are gone (the arrays of a skinned mesh are large). */
	public static void clear() {
		BUFFERS.clear();
		KoizillaPoser.clear();
	}
}
