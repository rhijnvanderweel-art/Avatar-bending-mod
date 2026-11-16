package com.avatarbending.client.render;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Quaternionf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.spirit.koh.Koh;

/**
 * Draws Koh (decision 128) from his Blender meshes ({@code tools/blender/build_koh.py}): his body resting
 * ({@code koh_idle}), crawling ({@code koh_crawl}, the loop following the ground he covers so his feet do not slide),
 * striking and lunging (from the tick the blow began, so it lands on the server's frame), and on his head the face
 * plate ({@code koh_face}) placed on every frame by {@code koh_head_track.json}, painted with the face he wears: his
 * own, the monkey's, the monster's or the bender's (with its glowing marks). When he changes faces the plate turns
 * edge-on and back with the new face; hurt, he flashes red; beaten, he sinks into the ground and fades.
 */
public class KohRenderer extends EntityRenderer<Koh, KohRenderer.State> {
	private static final Identifier IDLE = mesh("koh_idle"), CRAWL = mesh("koh_crawl"), STRIKE = mesh("koh_strike"), LUNGE = mesh("koh_lunge"),
			FACE = mesh("koh_face");
	private static final Identifier BODY = AvatarBending.id("textures/entity/koh/koh.png");
	private static final Identifier BENDER_GLOW = AvatarBending.id("textures/entity/koh/koh_face_bender_glow.png");
	private static final Identifier TRACK = AvatarBending.id("models/mesh/koh_head_track.json");
	private static final float SCALE = 3.0f;
	private static final float CHANGE_TICKS = 10f;
	private static final Map<Koh, Integer> SHOWN = new WeakHashMap<>();
	private static Map<String, float[][]> track;
	private static float[] rest;

	public static class State extends EntityRenderState {
		int anim, face, oldFace;
		float yaw, frame, change = 1f, hurt, death, loom;
		/** Decision 129: the surface he clings to, his feet on it (from his entity position) and his body's turn. */
		net.minecraft.core.Direction surface = net.minecraft.core.Direction.UP;
		float feetX, feetY, feetZ;
		final Quaternionf turn = new Quaternionf();
	}

	/** The ground each Koh has covered, for his crawl loop: x, y, z last seen and the distance so far. */
	private static final Map<Koh, double[]> COVERED = new WeakHashMap<>();

	/** How far his face drops when he looms face to face (to a player's eyes), and how far his body arches up. */
	private static final float LOOM_DROP = 1.55f, LOOM_ARCH = 22f;

	private static Identifier mesh(String name) {
		return AvatarBending.id("models/mesh/" + name + ".abm");
	}

	private static Identifier faceTexture(int face) {
		return AvatarBending.id("textures/entity/koh/koh_face_" + Koh.FACE_NAMES[Mth.clamp(face, 0, 3)] + ".png");
	}

	public KohRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 2.2f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Koh koh, State state, float partialTick) {
		super.extractRenderState(koh, state, partialTick);
		state.anim = koh.anim();
		state.yaw = Mth.rotLerp(partialTick, koh.yBodyRotO, koh.yBodyRot);
		float since = (float) (koh.level().getGameTime() - koh.animAt()) + partialTick;
		state.frame = switch (state.anim) {
			case Koh.STRIKE -> Mth.clamp(since, 0f, 11f);
			case Koh.LUNGE -> Mth.clamp(since, 0f, 7f);
			case Koh.LOOM -> ((koh.tickCount + partialTick) / 3f) % 16f;
			// a planted foot slides back 1.25 blocks per loop: the loop follows the ground he covers, up walls too
			case Koh.CRAWL -> (float) (covered(koh, partialTick) / 1.25 * 16.0) % 16f;
			default -> ((koh.tickCount + partialTick) / 3f) % 16f;
		};
		// a face change: the plate turns edge-on with the old face, and back with the new one
		int face = koh.face();
		Integer shown = SHOWN.get(koh);
		float sinceChange = (float) (koh.level().getGameTime() - koh.faceAt()) + partialTick;
		if (shown == null || sinceChange >= CHANGE_TICKS) SHOWN.put(koh, face);
		state.face = face;
		state.oldFace = shown == null ? face : shown;
		state.change = sinceChange < 0 ? 1f : Math.min(1f, sinceChange / CHANGE_TICKS);
		state.loom = state.anim == Koh.LOOM ? Math.min(1f, since / 4f) : 0f;
		state.hurt = koh.hurtTime > 0 ? koh.hurtTime / 10f : 0f;
		state.death = koh.deathTime > 0 ? Math.min(1f, (koh.deathTime + partialTick) / 20f) : 0f;
		// on the floor, a wall or the ceiling: his body's up is the surface's face, his front where he heads
		net.minecraft.core.Direction n = koh.surface();
		state.surface = n;
		Vec3 feet = Koh.feetOffset(n, koh.getBbWidth(), koh.getBbHeight());
		state.feetX = (float) feet.x;
		state.feetY = (float) feet.y;
		state.feetZ = (float) feet.z;
		float yaw = n.getAxis() == net.minecraft.core.Direction.Axis.Y ? state.yaw : koh.getYRot();
		Vec3 fwd = Vec3.directionFromRotation(n.getAxis() == net.minecraft.core.Direction.Axis.Y ? 0f : koh.getXRot(), yaw);
		Vec3 up = new Vec3(n.getStepX(), n.getStepY(), n.getStepZ());
		fwd = fwd.subtract(up.scale(fwd.dot(up)));
		if (fwd.lengthSqr() < 1e-4) fwd = Math.abs(up.y) > 0.5 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
		fwd = fwd.normalize();
		Vec3 side = up.cross(fwd).normalize();
		org.joml.Matrix3f m = new org.joml.Matrix3f((float) side.x, (float) side.y, (float) side.z, (float) up.x, (float) up.y, (float) up.z,
				(float) fwd.x, (float) fwd.y, (float) fwd.z);
		state.turn.setFromNormalized(m);
	}

	/** The distance this Koh has covered on this client (any direction: over the floor, up a wall, along the ceiling). */
	private static double covered(Koh koh, float partialTick) {
		double x = Mth.lerp(partialTick, koh.xo, koh.getX()), y = Mth.lerp(partialTick, koh.yo, koh.getY()), z = Mth.lerp(partialTick, koh.zo, koh.getZ());
		double[] c = COVERED.computeIfAbsent(koh, k -> new double[] {x, y, z, 0});
		double d = Math.sqrt((x - c[0]) * (x - c[0]) + (y - c[1]) * (y - c[1]) + (z - c[2]) * (z - c[2]));
		if (d < 4) c[3] += d;
		c[0] = x;
		c[1] = y;
		c[2] = z;
		return c[3];
	}

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		String animName = switch (st.anim) {
			case Koh.CRAWL -> "crawl";
			case Koh.STRIKE -> "strike";
			case Koh.LUNGE -> "lunge";
			default -> "idle";
		};
		MeshAsset body = MeshAsset.get(switch (st.anim) {
			case Koh.CRAWL -> CRAWL;
			case Koh.STRIKE -> STRIKE;
			case Koh.LUNGE -> LUNGE;
			default -> IDLE;
		});
		if (body != null) {
			pose.pushPose();
			// his feet on the surface he clings to, his body turned to it (decision 129)
			pose.translate(st.feetX, st.feetY, st.feetZ);
			WindModels.rotate(pose, st.turn);
			pose.translate(0f, -1.8f * st.death - LOOM_DROP * st.loom, 0f);
			// looming: the head stays at the front, low, and the body behind it arches up into the dark
			if (st.loom > 0f) WindModels.rotate(pose, Axis.XP.rotationDegrees(LOOM_ARCH * st.loom));
			pose.scale(SCALE, SCALE, SCALE);
			// the entity stands where his head is (that is what is hit and what walks); the body trails behind it
			if (track == null) load();
			pose.translate(0f, 0f, -rest[2]);
			int gb = (int) (255 - 150 * st.hurt);
			int tint = 0xFF0000 | gb << 8 | gb;
			float alpha = 1f - st.death;
			float frame = st.frame;
			int light = st.lightCoords;
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(BODY), (p, b) -> body.submit(p, b, frame, 0f, 0f, tint, alpha, light));
			face(st, pose, collector, animName, frame, tint, alpha, light);
			pose.popPose();
		}
		super.submit(st, pose, collector, camera);
	}

	/** The face plate where the head track puts it on this frame (blended between frames as the body is). */
	private void face(State st, PoseStack pose, SubmitNodeCollector collector, String anim, float frame, int tint, float alpha, int light) {
		MeshAsset face = MeshAsset.get(FACE);
		float[] at = headAt(anim, frame);
		if (face == null || at == null) return;
		pose.pushPose();
		pose.translate(at[0], at[1], at[2]);
		WindModels.rotate(pose, new Quaternionf(at[3], at[4], at[5], at[6]));
		// changing faces: edge-on at the middle of the change, the old face before it and the new one after
		float c = st.change;
		boolean newFace = c >= 0.5f;
		float squeeze = c >= 1f ? 1f : Math.max(0.04f, Math.abs(c - 0.5f) * 2f);
		pose.scale(squeeze, 1f, 1f);
		int which = newFace ? st.face : st.oldFace;
		collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(faceTexture(which)),
				(p, b) -> face.submit(p, b, 0f, 0f, 0f, tint, alpha, light));
		if (which == Koh.FACE_BENDER) {
			float pulse = 0.75f + 0.25f * Mth.sin(st.ageInTicks * 0.2f);
			int glow = KoizillaRenderer.scale(0xFFFFFF, pulse * alpha);
			collector.order(2).submitCustomGeometry(pose, RenderTypes.energySwirl(BENDER_GLOW, 0f, 0f),
					(p, b) -> face.submit(p, b, 0f, 0f, 0f, glow, 1f, WindModels.FULL_BRIGHT));
		}
		pose.popPose();
	}

	/** Position (x, y, z) and turn (quaternion) of the face plate on this frame of this animation, or the rest place. */
	private static float[] headAt(String anim, float frame) {
		if (track == null) load();
		float[][] frames = track.get(anim);
		if (frames == null || frames.length == 0) return rest;
		int n = frames.length;
		int f0 = Math.floorMod((int) Math.floor(frame), n), f1 = (f0 + 1) % n;
		float t = frame - (float) Math.floor(frame);
		float[] a = frames[f0], b = frames[f1];
		Quaternionf qa = new Quaternionf(a[3], a[4], a[5], a[6]), qb = new Quaternionf(b[3], b[4], b[5], b[6]);
		Quaternionf q = qa.slerp(qb, t, new Quaternionf());
		return new float[] {Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]), q.x, q.y, q.z, q.w};
	}

	private static void load() {
		track = new HashMap<>();
		rest = new float[] {0f, 1.078f, 2.235f, 0.04f, 0f, 0f, 0.9992f};
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(TRACK)) {
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			if (root.has("rest")) rest = entry(root.getAsJsonObject("rest"));
			JsonObject anims = root.getAsJsonObject("animations");
			for (String name : anims.keySet()) {
				JsonArray list = anims.getAsJsonArray(name);
				float[][] frames = new float[list.size()][];
				for (int i = 0; i < list.size(); i++) frames[i] = entry(list.get(i).getAsJsonObject());
				track.put(name, frames);
			}
		} catch (Exception e) {
			AvatarBending.LOGGER.warn("Koh's head track could not be read: {}", e.toString());
		}
	}

	private static float[] entry(JsonObject o) {
		JsonArray pos = o.getAsJsonArray("pos"), rot = o.getAsJsonArray("rot");
		float[] out = new float[7];
		for (int i = 0; i < 3; i++) out[i] = number(pos.get(i));
		for (int i = 0; i < 4; i++) out[3 + i] = number(rot.get(i));
		return out;
	}

	private static float number(JsonElement e) {
		return e.getAsFloat();
	}
}
