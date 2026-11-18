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
		/**
		 * His spine from the head back (relative to the entity): per point x, y, z, its forward and up, and how far back it
		 * lies (10 floats a point). Decision 131: the joints of a chain his head drags along (decision 130 laid it on the way
		 * his head came, which split him in two whenever he moved while facing elsewhere).
		 */
		float[] spine = new float[0];
		int spineCount;
	}

	/** What one Koh's drawing remembers between frames: his eased turn and feet (decision 130), and his body's chain. */
	private static final class Smooth {
		final Quaternionf turn = new Quaternionf();
		double feetX, feetY, feetZ, lastX = Double.NaN, lastY, lastZ;
		float clock = Float.NaN;
		/** The chain's joints in the world (x, y, z) and their up (x, y, z), the head first; null until first drawn. */
		double[] joints;
		float[] ups;
	}

	private static final Map<Koh, Smooth> SMOOTH = new WeakHashMap<>();
	/**
	 * The chain his body hangs on (decision 131): this many joints this far apart (his body is about 14 long; past the
	 * chain's end it goes straight on), and how quickly the surface he clings to passes from joint to joint.
	 */
	private static final int JOINTS = 44;
	private static final double JOINT_STEP = 0.35;
	private static final float UP_FOLLOW = 0.3f;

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
		// on the floor, a wall or the ceiling: his body's up is the surface's face, his front where he heads (his heading as
		// the server turns it, between ticks; vanilla's own body turning lagged and wobbled)
		net.minecraft.core.Direction n = koh.surface();
		state.surface = n;
		Vec3 feet = Koh.feetOffset(n, Koh.CRAWL_WIDTH, Koh.CRAWL_HEIGHT);
		float yaw = Mth.rotLerp(partialTick, koh.yRotO, koh.getYRot());
		float pitch = n.getAxis() == net.minecraft.core.Direction.Axis.Y ? 0f : Mth.lerp(partialTick, koh.xRotO, koh.getXRot());
		Vec3 fwd = Vec3.directionFromRotation(pitch, yaw);
		Vec3 up = new Vec3(n.getStepX(), n.getStepY(), n.getStepZ());
		fwd = fwd.subtract(up.scale(fwd.dot(up)));
		if (fwd.lengthSqr() < 1e-4) fwd = Math.abs(up.y) > 0.5 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
		fwd = fwd.normalize();
		Vec3 side = up.cross(fwd).normalize();
		org.joml.Matrix3f m = new org.joml.Matrix3f((float) side.x, (float) side.y, (float) side.z, (float) up.x, (float) up.y, (float) up.z,
				(float) fwd.x, (float) fwd.y, (float) fwd.z);
		Quaternionf target = new Quaternionf().setFromNormalized(m);
		// decision 130: he turns and settles onto a new surface over a few ticks (a turn from the floor onto a wall used to
		// snap round in one frame, the glitching the owner saw), and a jump (a blink, a leap's end) is not eased
		Smooth sm = SMOOTH.computeIfAbsent(koh, k -> new Smooth());
		double x = Mth.lerp(partialTick, koh.xo, koh.getX()), y = Mth.lerp(partialTick, koh.yo, koh.getY()), z = Mth.lerp(partialTick, koh.zo, koh.getZ());
		boolean jumped = !Double.isNaN(sm.lastX) && (x - sm.lastX) * (x - sm.lastX) + (y - sm.lastY) * (y - sm.lastY) + (z - sm.lastZ) * (z - sm.lastZ) > 16;
		float clock = koh.tickCount + partialTick;
		float dt = Float.isNaN(sm.clock) ? -1f : clock - sm.clock;
		sm.clock = clock;
		if (dt < 0f || dt > 20f || jumped) {
			sm.turn.set(target);
			sm.feetX = feet.x;
			sm.feetY = feet.y;
			sm.feetZ = feet.z;
			sm.joints = null;
		} else {
			float k = 1f - (float) Math.exp(-dt / 2.5f);
			sm.turn.slerp(target, k);
			sm.feetX += (feet.x - sm.feetX) * k;
			sm.feetY += (feet.y - sm.feetY) * k;
			sm.feetZ += (feet.z - sm.feetZ) * k;
		}
		sm.lastX = x;
		sm.lastY = y;
		sm.lastZ = z;
		state.turn.set(sm.turn);
		state.feetX = (float) sm.feetX;
		state.feetY = (float) sm.feetY;
		state.feetZ = (float) sm.feetZ;
		spine(sm, state, x, y, z);
	}

	/**
	 * Lays out his spine (decision 131): a chain of joints his head drags along. The first joint is his head, the second
	 * always straight behind it along his heading, and every one after keeps its distance from the one ahead, pulled
	 * along the way it lies, so his body trails behind him round corners and up walls whichever way he moves (decision
	 * 130 laid it on the way his head came: moving sideways or backwards while he faced someone, that way lay beside or in
	 * front of his face and his back half was drawn apart from his front). Each joint's up passes back from the head, so
	 * his body turns onto a wall or the ceiling joint by joint.
	 */
	private static void spine(Smooth sm, State state, double x, double y, double z) {
		org.joml.Vector3f f = sm.turn.transform(new org.joml.Vector3f(0, 0, 1)), u = sm.turn.transform(new org.joml.Vector3f(0, 1, 0));
		double hx = x + sm.feetX, hy = y + sm.feetY, hz = z + sm.feetZ;
		int n = JOINTS;
		double step = JOINT_STEP;
		if (sm.joints == null) {
			// drawn for the first time (or after a jump): straight out behind his head
			sm.joints = new double[n * 3];
			sm.ups = new float[n * 3];
			for (int k = 0; k < n; k++) {
				sm.joints[k * 3] = hx - f.x * step * k;
				sm.joints[k * 3 + 1] = hy - f.y * step * k;
				sm.joints[k * 3 + 2] = hz - f.z * step * k;
				sm.ups[k * 3] = u.x;
				sm.ups[k * 3 + 1] = u.y;
				sm.ups[k * 3 + 2] = u.z;
			}
		}
		double[] j = sm.joints;
		float[] up = sm.ups;
		// the head, and its neck straight behind it along his heading
		j[0] = hx;
		j[1] = hy;
		j[2] = hz;
		j[3] = hx - f.x * step;
		j[4] = hy - f.y * step;
		j[5] = hz - f.z * step;
		for (int c = 0; c < 3; c++) {
			up[c] = c == 0 ? u.x : c == 1 ? u.y : u.z;
			up[3 + c] = up[c];
		}
		for (int k = 2; k < n; k++) {
			int a = (k - 1) * 3, b = k * 3;
			double dx = j[b] - j[a], dy = j[b + 1] - j[a + 1], dz = j[b + 2] - j[a + 2];
			double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (len < 1e-6) {
				// right on the joint ahead: on in the line the two before it make
				int c = (k - 2) * 3;
				dx = j[a] - j[c];
				dy = j[a + 1] - j[c + 1];
				dz = j[a + 2] - j[c + 2];
				len = Math.max(1e-6, Math.sqrt(dx * dx + dy * dy + dz * dz));
			}
			j[b] = j[a] + dx / len * step;
			j[b + 1] = j[a + 1] + dy / len * step;
			j[b + 2] = j[a + 2] + dz / len * step;
			float ux = up[b] + (up[a] - up[b]) * UP_FOLLOW, uy = up[b + 1] + (up[a + 1] - up[b + 1]) * UP_FOLLOW,
					uz = up[b + 2] + (up[a + 2] - up[b + 2]) * UP_FOLLOW;
			float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
			if (ul > 1e-5f) {
				up[b] = ux / ul;
				up[b + 1] = uy / ul;
				up[b + 2] = uz / ul;
			}
		}
		float[] sp = state.spine.length >= n * 10 ? state.spine : new float[n * 10];
		put(sp, 0, (float) sm.feetX, (float) sm.feetY, (float) sm.feetZ, f.x, f.y, f.z, u.x, u.y, u.z, 0);
		for (int k = 1; k < n; k++) {
			int a = (k - 1) * 3, b = k * 3;
			// each joint faces the one ahead of it, towards his head
			float fx = (float) (j[a] - j[b]), fy = (float) (j[a + 1] - j[b + 1]), fz = (float) (j[a + 2] - j[b + 2]);
			put(sp, k, (float) (j[b] - x), (float) (j[b + 1] - y), (float) (j[b + 2] - z), fx, fy, fz, up[b], up[b + 1], up[b + 2],
					(float) (step * k));
		}
		state.spine = sp;
		state.spineCount = n;
	}

	private static void put(float[] sp, int i, float x, float y, float z, float fx, float fy, float fz, float ux, float uy, float uz, float s) {
		int k = i * 10;
		sp[k] = x;
		sp[k + 1] = y;
		sp[k + 2] = z;
		sp[k + 3] = fx;
		sp[k + 4] = fy;
		sp[k + 5] = fz;
		sp[k + 6] = ux;
		sp[k + 7] = uy;
		sp[k + 8] = uz;
		sp[k + 9] = s;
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
			if (track == null) load();
			int gb = (int) (255 - 150 * st.hurt);
			int tint = 0xFF0000 | gb << 8 | gb;
			float alpha = 1f - st.death;
			float frame = st.frame;
			int light = st.lightCoords;
			// the entity stands where his head is (that is what is hit and what walks); decision 130: his body is laid
			// back along the way his head came, in the entity's own space. Looming, the head drops and the body behind it
			// arches up into the dark; beaten, he sinks.
			float[] spine = st.spine;
			int count = st.spineCount;
			float drop = 1.8f * st.death + LOOM_DROP * st.loom;
			float arch = (float) Math.sin(Math.toRadians(LOOM_ARCH * st.loom));
			float headZ = rest[2];
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(BODY),
					(p, b) -> body.submitBent(p, b, frame, tint, alpha, light, (v, n) -> bend(spine, count, headZ, drop, arch, v, n)));
			// the face plate on his head, in the head's own frame (his feet on the surface he clings to, decision 129)
			pose.pushPose();
			pose.translate(st.feetX, st.feetY, st.feetZ);
			WindModels.rotate(pose, st.turn);
			pose.translate(0f, -drop, 0f);
			if (st.loom > 0f) WindModels.rotate(pose, Axis.XP.rotationDegrees(LOOM_ARCH * st.loom));
			pose.scale(SCALE, SCALE, SCALE);
			pose.translate(0f, 0f, -rest[2]);
			face(st, pose, collector, animName, frame, tint, alpha, light);
			pose.popPose();
		}
		super.submit(st, pose, collector, camera);
	}

	/**
	 * One vertex of his body (model units: x across, y up, z forward, the head at {@code headZ}) laid along his spine
	 * (entity space), its normal turned with it: as far back along the way his head came as the vertex lies behind his
	 * head, past its end straight on behind.
	 */
	private static void bend(float[] sp, int count, float headZ, float drop, float arch, float[] v, float[] n) {
		float s = (headZ - v[2]) * SCALE;
		float px, py, pz, fx, fy, fz, ux, uy, uz;
		int i = 0;
		if (s > 0f) {
			while (i + 1 < count && sp[(i + 1) * 10 + 9] < s) i++;
		}
		int a = i * 10;
		if (s <= 0f || i + 1 >= count) {
			// ahead of his head (the mandibles), or further back than the way he came: straight on along that point
			float extra = s - sp[a + 9];
			fx = sp[a + 3];
			fy = sp[a + 4];
			fz = sp[a + 5];
			ux = sp[a + 6];
			uy = sp[a + 7];
			uz = sp[a + 8];
			px = sp[a] - fx * extra;
			py = sp[a + 1] - fy * extra;
			pz = sp[a + 2] - fz * extra;
		} else {
			int b = a + 10;
			float span = sp[b + 9] - sp[a + 9];
			float t = span > 1e-4f ? (s - sp[a + 9]) / span : 0f;
			px = sp[a] + (sp[b] - sp[a]) * t;
			py = sp[a + 1] + (sp[b + 1] - sp[a + 1]) * t;
			pz = sp[a + 2] + (sp[b + 2] - sp[a + 2]) * t;
			fx = sp[a + 3] + (sp[b + 3] - sp[a + 3]) * t;
			fy = sp[a + 4] + (sp[b + 4] - sp[a + 4]) * t;
			fz = sp[a + 5] + (sp[b + 5] - sp[a + 5]) * t;
			ux = sp[a + 6] + (sp[b + 6] - sp[a + 6]) * t;
			uy = sp[a + 7] + (sp[b + 7] - sp[a + 7]) * t;
			uz = sp[a + 8] + (sp[b + 8] - sp[a + 8]) * t;
		}
		float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
		if (fl < 1e-5f) {
			fx = 0f;
			fy = 0f;
			fz = 1f;
		} else {
			fx /= fl;
			fy /= fl;
			fz /= fl;
		}
		// up square to forward; side = up x forward (as the head's own turn has it)
		float d = ux * fx + uy * fy + uz * fz;
		ux -= fx * d;
		uy -= fy * d;
		uz -= fz * d;
		float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
		if (ul < 1e-5f) {
			ux = 0f;
			uy = 1f;
			uz = 0f;
		} else {
			ux /= ul;
			uy /= ul;
			uz /= ul;
		}
		float sx = uy * fz - uz * fy, sy = uz * fx - ux * fz, sz = ux * fy - uy * fx;
		float x = v[0] * SCALE, y = v[1] * SCALE + arch * Math.max(0f, s);
		v[0] = px + sx * x + ux * y - sp[6] * drop;
		v[1] = py + sy * x + uy * y - sp[7] * drop;
		v[2] = pz + sz * x + uz * y - sp[8] * drop;
		float nx = n[0], ny = n[1], nz = n[2];
		n[0] = sx * nx + ux * ny + fx * nz;
		n[1] = sy * nx + uy * ny + fy * nz;
		n[2] = sz * nx + uz * ny + fz * nz;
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
