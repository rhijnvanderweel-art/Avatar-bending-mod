package com.avatarbending.client.anim;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.anim.AnimationDef;
import com.avatarbending.anim.AnimationDef.Bone;
import com.avatarbending.anim.AnimationDef.Channel;
import com.avatarbending.anim.AnimationDef.Keyframe;
import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.anim.Easing;
import com.avatarbending.client.look.OwnArm;
import com.avatarbending.client.render.FrozenPoses;
import com.avatarbending.config.BendingConfig;

/**
 * The client half of the animation system. Keeps the animations each visible entity is playing (from the server's
 * small play/stop packets), samples them every frame and writes the result over the vanilla pose of any
 * {@link HumanoidModel}: the local player, other players and NPC benders all go through the same code.
 *
 * <p>Blending: every animation fades in over {@code blend_in} ticks and out over {@code blend_out} ticks with a
 * smoothstep weight, and only touches the bones it defines, so walking, sneaking, swimming and riding stay visible
 * on the rest of the body.
 */
public final class PoseLayer {
	public static final RenderStateDataKey<Pose> POSE = RenderStateDataKey.create(() -> "avatarbending:pose");
	private static final float DEG = (float) (Math.PI / 180.0);

	/**
	 * One playing animation. {@code from} holds what it replaced (same channel, or the FULL / UPPER / LOWER ones it
	 * pushed out): those keep posing the body while this one blends in, so a start to loop to end chain or the next
	 * combo strike crossfades instead of dipping back to the vanilla pose in between.
	 */
	private record Instance(AnimationDef def, long startTick, int seed, int targetId, long stopTick, Instance[] from) {
		Instance stopped(long at) {
			return new Instance(def, startTick, seed, targetId, at, from);
		}

		Instance alone() {
			return cut(0);
		}

		/** This one with only so many generations of what it replaced behind it. */
		Instance cut(int depth) {
			if (from.length == 0) return this;
			Instance[] kept = depth <= 0 ? NONE : from.clone();
			for (int i = 0; i < kept.length; i++) kept[i] = kept[i].cut(depth - 1);
			return new Instance(def, startTick, seed, targetId, stopTick, kept);
		}

		/** This one as it stands when another takes its place: what lies under it only counts while it is blending in. */
		Instance replaced(long at) {
			return at - startTick < def.blendIn ? cut(2) : alone();
		}
	}

	private static final Instance[] NONE = new Instance[0];
	/** Sampling order: lower-priority channels first, so OVERLAY wins where both define a bone. */
	private static final Channel[] ORDER = {Channel.LOWER, Channel.UPPER, Channel.FULL, Channel.OVERLAY};

	private static final Map<Integer, EnumMap<Channel, Instance>> PLAYING = new HashMap<>();
	/** How firmly each of them stands, last tick and now: 1 still on the ground, 0 walking, in the air or carried. */
	private static final Map<Integer, float[]> STANDING = new HashMap<>();

	/** A sampled pose: per bone a rotation (radians), position offset (pixels), blend weight and mode. */
	public static final class Pose {
		final float[][] rot = new float[Bone.values().length][3];
		final float[][] pos = new float[Bone.values().length][3];
		final float[] weight = new float[Bone.values().length];
		final boolean[] additive = new boolean[Bone.values().length];
		final float[][] fpRot = new float[2][3];
		final float[] fpWeight = new float[2];
		/** Weight of the animations that attach the shoulders to the torso (see AnimationDef.attachArms). */
		float attach;
		/** How far the arms follow the head (see AnimationDef.aim). */
		float aim;
		/** How much of the torso's lean comes from animations that bend it at the hips (see AnimationDef.overHips). */
		float hips;
		/** How far the moves shown on a bender's own arms pose the right and the left one (decision 139). */
		final float[] own = new float[2];

		public float own(boolean right) {
			return own[right ? 0 : 1];
		}

		/**
		 * An arm of this pose as its own bender sees it: from the arm's space to the view's (see {@link OwnArm}). The arms
		 * are fixed to the view, so what makes them follow the head on the body is left out.
		 */
		public Matrix4f ownArm(boolean right, boolean main, float down, OwnArm.Hold hold, Matrix4f out) {
			int k = (right ? Bone.RIGHT_ARM : Bone.LEFT_ARM).ordinal(), b = Bone.BODY.ordinal(), root = Bone.ROOT.ordinal();
			float side = right ? -5f : 5f, by = rot[b][1] * weight[b];
			float x = side + (side * Mth.cos(by) - side) * attach, z = -side * Mth.sin(by) * attach;
			// the body's own lunge drives the arm on as well: the eye stays where it is
			z += pos[k][2] + pos[root][2] * weight[root];
			return OwnArm.at(right, main, down, x + pos[k][0], 2f + pos[k][1], z, rot[k][0], rot[k][1] + by * attach, rot[k][2], hold, own(right), out);
		}

		/**
		 * The blade in a fist (decision 125; see {@link Bone#RIGHT_BLADE}): fills {@code out} with swing, plane and roll
		 * in degrees, then stretch and flare, and returns how strongly the playing animations pose it (0: not at all).
		 */
		public float blade(boolean right, float[] out) {
			int k = (right ? Bone.RIGHT_BLADE : Bone.LEFT_BLADE).ordinal();
			for (int a = 0; a < 3; a++) out[a] = rot[k][a] / DEG;
			out[3] = pos[k][0];
			out[4] = pos[k][1];
			return weight[k];
		}

		public boolean isEmpty() {
			for (float w : weight) if (w > 0) return false;
			for (float w : fpWeight) if (w > 0) return false;
			return true;
		}
	}

	private PoseLayer() {
	}

	// ------------------------------------------------------------------ state from packets

	public static void play(int entityId, String animId, long startTick, int seed, int targetId) {
		AnimationDef def = AnimationRegistry.get(animId);
		if (def == null) return;
		EnumMap<Channel, Instance> map = PLAYING.computeIfAbsent(entityId, id -> new EnumMap<>(Channel.class));
		List<Instance> from = new java.util.ArrayList<>(2);
		Instance same = map.remove(def.channel);
		if (same != null) from.add(same.replaced(startTick));
		if (def.channel == Channel.FULL) {
			Instance upper = map.remove(Channel.UPPER);
			Instance lower = map.remove(Channel.LOWER);
			if (lower != null) from.add(lower.replaced(startTick));
			if (upper != null) from.add(upper.replaced(startTick));
		} else if (def.channel == Channel.UPPER || def.channel == Channel.LOWER) {
			Instance full = map.remove(Channel.FULL);
			if (full != null) from.add(full.replaced(startTick));
		}
		map.put(def.channel, new Instance(def, startTick, seed, targetId, Long.MAX_VALUE, from.toArray(NONE)));
	}

	public static void stop(int entityId, String channel) {
		EnumMap<Channel, Instance> map = PLAYING.get(entityId);
		if (map == null) return;
		long now = now();
		Channel c = Channel.byName(channel.toUpperCase(Locale.ROOT));
		Instance i = map.get(c);
		if (i != null && i.stopTick == Long.MAX_VALUE) map.put(c, i.stopped(now));
	}

	public static void clear() {
		PLAYING.clear();
		STANDING.clear();
	}

	private static float standing(Entity e) {
		if (!(e instanceof LivingEntity l)) return 1f;
		if (!l.onGround() || l.isPassenger() || l.isVisuallySwimming() || l.isCrouching()) return 0f;
		return 1f - Mth.clamp((l.walkAnimation.speed(1f) - 0.08f) * 4f, 0f, 1f);
	}

	private static long now() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level == null ? 0 : mc.level.getGameTime();
	}

	/** Drops finished animations and those of entities that are gone. Called once per client tick. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			clear();
			return;
		}
		long now = mc.level.getGameTime();
		STANDING.keySet().removeIf(id -> !PLAYING.containsKey(id));
		for (Iterator<Map.Entry<Integer, EnumMap<Channel, Instance>>> it = PLAYING.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Integer, EnumMap<Channel, Instance>> e = it.next();
			Entity entity = mc.level.getEntity(e.getKey());
			if (entity == null) {
				it.remove();
				continue;
			}
			float firm = standing(entity);
			float[] stood = STANDING.computeIfAbsent(e.getKey(), id -> new float[] {firm, firm});
			stood[0] = stood[1];
			stood[1] += Mth.clamp(firm - stood[1], -0.34f, 0.25f);
			// a frozen creature is drawn at the frame it froze in, so its animations must outlive their real end
			if (entity instanceof LivingEntity living && FrozenPoses.frozen(living)) continue;
			if (entity instanceof LivingEntity living) face(living, e.getValue().values());
			e.getValue().values().removeIf(i -> weight(i, now, 0) <= 0 && now - i.startTick > i.def.blendIn + 1);
			// once blended in, what it replaced is no longer needed
			e.getValue().replaceAll((c, i) -> i.from.length > 0 && now - i.startTick > i.def.blendIn ? i.alone() : i);
			if (e.getValue().isEmpty()) it.remove();
		}
	}

	/**
	 * Turns the body to where its bender looks while they do a move (decision 139), as a swing of the hand does in the game
	 * itself: a stance and a blow go along the look. A guard they merely stand in leaves the body to the game.
	 */
	private static void face(LivingEntity e, Iterable<Instance> playing) {
		if (e.isPassenger()) return;
		for (Instance i : playing) {
			if (i.stopTick != Long.MAX_VALUE || !(i.def.aims() || i.def.stance && !i.def.loop)) continue;
			e.yBodyRot += Mth.wrapDegrees(e.yHeadRot - e.yBodyRot) * 0.5f;
			return;
		}
	}

	// ------------------------------------------------------------------ sampling

	/** An animation playing on one channel: its definition, time since it started (ticks) and current weight. */
	public record Playing(AnimationDef def, float time, float weight) {
	}

	/** What an entity plays on a channel right now (first-person combat arms follow the strike), or null. */
	public static Playing playing(Entity entity, Channel channel, float partialTick) {
		EnumMap<Channel, Instance> map = PLAYING.get(entity.getId());
		Instance inst = map == null ? null : map.get(channel);
		if (inst == null) return null;
		long now = now();
		float w = weight(inst, now, partialTick);
		return w <= 0 ? null : new Playing(inst.def, time(inst, now, partialTick), w);
	}

	/** The animation an entity plays whose id starts with {@code prefix} ("air/"), on any channel, or null. */
	public static Playing playing(Entity entity, String prefix, float partialTick) {
		EnumMap<Channel, Instance> map = PLAYING.get(entity.getId());
		if (map == null) return null;
		long now = now();
		for (Instance inst : map.values()) {
			if (!inst.def.id.startsWith(prefix)) continue;
			float w = weight(inst, now, partialTick);
			if (w > 0) return new Playing(inst.def, time(inst, now, partialTick), w);
		}
		return null;
	}

	/** Current pose of an entity, or null if it plays nothing. */
	public static Pose sample(Entity entity, float partialTick) {
		return sampleAt(entity, now(), partialTick);
	}

	/** The pose at a given game time (a frozen creature keeps the pose it had when the ice closed in). */
	public static Pose sampleAt(Entity entity, long now, float partialTick) {
		EnumMap<Channel, Instance> map = PLAYING.get(entity.getId());
		if (map == null || map.isEmpty()) return null;
		Pose pose = new Pose();
		float[] r = SCRATCH_R.get();
		float[] p = SCRATCH_P.get();
		float maxArmPitch = BendingConfig.get().f("animation.maxArmPitchDegrees");
		float maxBodyYaw = BendingConfig.get().f("animation.maxBodyYawDegrees");
		float[] stood = STANDING.get(entity.getId());
		float firm = stood == null ? standing(entity) : Mth.lerp(partialTick, stood[0], stood[1]);
		for (Channel c : ORDER) {
			Instance inst = map.get(c);
			if (inst == null) continue;
			float w = weight(inst, now, partialTick);
			// one that carries the legs (a ride) keeps them: no stance over it
			if (c == Channel.LOWER && !inst.def.stance) firm *= 1f - w;
			if (w < 1) under(pose, inst, w, KEPT, 1f, now, partialTick, firm, r, p, maxArmPitch, maxBodyYaw);
			if (w > 0) layer(pose, inst, KEPT, 1f, now, partialTick, w, firm, r, p, maxArmPitch, maxBodyYaw);
		}
		return pose.isEmpty() ? null : pose;
	}

	private static final ThreadLocal<float[]> SCRATCH_R = ThreadLocal.withInitial(() -> new float[3]);
	private static final ThreadLocal<float[]> SCRATCH_P = ThreadLocal.withInitial(() -> new float[3]);

	/** Every bone kept whole: nothing takes the place of the animation on top. */
	private static final float[] KEPT = new float[Bone.values().length];

	static {
		java.util.Arrays.fill(KEPT, 1f);
	}

	/**
	 * Adds what an animation took the place of, as strongly as it stood at that very moment: on the bones both pose, the new
	 * one blends over it, so nothing sinks back to the game's own pose in between; on the bones only the old one posed it
	 * fades out as the new one ({@code w}) comes in. {@code keep}: what is left of each bone (and {@code whole}: of the
	 * rest) under the animations further up.
	 */
	private static void under(Pose pose, Instance inst, float w, float[] keep, float whole, long now, float partialTick, float firm,
			float[] r, float[] p, float maxArmPitch, float maxBodyYaw) {
		if (inst.from.length == 0) return;
		float[] left = keep.clone();
		for (Bone bone : Bone.values()) if (!inst.def.bones.containsKey(bone)) left[bone.ordinal()] *= 1 - w;
		for (Instance old : inst.from) {
			float ow = weight(old, inst.startTick, 0f);
			if (ow < 1) under(pose, old, ow, left, whole * (1 - w), now, partialTick, firm, r, p, maxArmPitch, maxBodyYaw);
			if (ow > 0) layer(pose, old, left, whole * (1 - w), now, partialTick, ow, firm, r, p, maxArmPitch, maxBodyYaw);
		}
	}

	/**
	 * Adds one animation to a pose with weight {@code w}; for one that is being replaced, {@code keep} is what is left of each
	 * bone and {@code whole} what is left of the animation itself. {@code firm}: how firmly the entity stands, for the moves
	 * whose legs take a stance.
	 */
	private static void layer(Pose pose, Instance inst, float[] keep, float whole, long now, float partialTick, float w,
			float firm, float[] r, float[] p, float maxArmPitch, float maxBodyYaw) {
		float t = time(inst, now, partialTick);
		for (Bone bone : inst.def.bones.keySet()) {
			if (!inst.def.sample(inst.def.bones, bone, t, r, p)) continue;
			float bw = w * keep[bone.ordinal()];
			if (inst.def.stance) {
				if (bone == Bone.RIGHT_LEG || bone == Bone.LEFT_LEG) bw *= firm;
				else if (bone == Bone.ROOT) for (int a = 0; a < 3; a++) p[a] *= firm;
			}
			if (bw <= 0) continue;
			int k = bone.ordinal();
			clamp(bone, r, maxArmPitch, maxBodyYaw);
			// a higher channel fades in over what a lower channel already posed, instead of snapping to it
			boolean layered = pose.weight[k] > 0, limb = bone == Bone.RIGHT_ARM || bone == Bone.LEFT_ARM || bone == Bone.RIGHT_LEG || bone == Bone.LEFT_LEG;
			if (layered && limb) Limb.blend(pose.rot[k], r[0] * DEG, r[1] * DEG, r[2] * DEG, bw);
			for (int a = 0; a < 3; a++) {
				float nr = r[a] * DEG;
				if (!layered) pose.rot[k][a] = nr;
				else if (!limb) pose.rot[k][a] += (nr - pose.rot[k][a]) * bw;
				pose.pos[k][a] = layered ? pose.pos[k][a] + (p[a] - pose.pos[k][a]) * bw : p[a];
			}
			pose.weight[k] = Math.max(pose.weight[k], bw);
			pose.additive[k] = inst.def.additive.contains(bone);
			if (bone == Bone.BODY) pose.hips += ((inst.def.overHips ? 1f : 0f) - pose.hips) * (layered ? bw : 1f);
			if (bone == Bone.RIGHT_ARM || bone == Bone.LEFT_ARM) {
				int arm = bone == Bone.RIGHT_ARM ? 0 : 1;
				if (arm == 0 || !inst.def.bones.containsKey(Bone.RIGHT_ARM)) pose.aim += (inst.def.aim(t) - pose.aim) * bw;
				pose.own[arm] = shownOnOwnArms(inst.def.id) ? Math.max(pose.own[arm], bw) : pose.own[arm] * (1 - bw);
			}
		}
		// shoulders on the torso: as for the bones, kept while the next one attaches them as well
		if (inst.def.attachArms) pose.attach += (1f - pose.attach) * w * Math.max(keep[Bone.RIGHT_ARM.ordinal()], keep[Bone.LEFT_ARM.ordinal()]);
		else if (inst.def.bones.containsKey(Bone.RIGHT_ARM) && inst.def.bones.containsKey(Bone.LEFT_ARM)) pose.attach *= 1f - w;
		sampleFirstPerson(inst, t, w * whole, pose, r, p);
	}

	private static void sampleFirstPerson(Instance inst, float t, float w, Pose pose, float[] r, float[] p) {
		Map<Bone, List<Keyframe>> track = inst.def.firstPerson.isEmpty() ? inst.def.bones : inst.def.firstPerson;
		float scale = inst.def.firstPerson.isEmpty() ? BendingConfig.local().f("client.animation.firstPersonArmScale") : 1f;
		Bone[] arms = {Bone.RIGHT_ARM, Bone.LEFT_ARM};
		for (int k = 0; k < 2; k++) {
			if (!inst.def.sample(track, arms[k], t, r, p)) continue;
			for (int a = 0; a < 3; a++) pose.fpRot[k][a] = r[a] * DEG * scale;
			pose.fpWeight[k] = Math.max(pose.fpWeight[k], w);
		}
	}

	/**
	 * The moves whose real animation is seen on one's own arms (decision 139): those of the four elements and the beam
	 * clash. The glider, the sub-elements and the Avatar State keep the game's hand with their {@code first_person} keys.
	 */
	private static boolean shownOnOwnArms(String id) {
		return id.startsWith("air/") && !id.startsWith("air/staff_glide") && !id.startsWith("air/staff_boost") || id.startsWith("water/") || id.startsWith("fire/")
				|| id.startsWith("earth/") || id.startsWith("common/clash_") || id.startsWith("common/stance_");
	}

	private static float time(Instance inst, long now, float partialTick) {
		return (now - inst.startTick) + partialTick;
	}

	private static float weight(Instance inst, long now, float partialTick) {
		AnimationDef d = inst.def;
		float t = time(inst, now, partialTick);
		if (t < 0) return 0;
		float w = d.blendIn <= 0 ? 1 : (float) Easing.smoothstep(t / d.blendIn);
		if (!d.loop && !d.hold && t > d.length) {
			w = Math.min(w, d.blendOut <= 0 ? 0 : 1 - (float) Easing.smoothstep((t - d.length) / d.blendOut));
		}
		if (inst.stopTick != Long.MAX_VALUE) {
			float since = (now - inst.stopTick) + partialTick;
			w = Math.min(w, d.blendOut <= 0 ? 0 : 1 - (float) Easing.smoothstep(since / d.blendOut));
		}
		return Math.max(0, w);
	}

	/** Keeps rotations in a range that cannot fold arms through the torso (limits in the config). */
	private static void clamp(Bone bone, float[] r, float maxArmPitch, float maxBodyYaw) {
		if (bone == Bone.RIGHT_ARM || bone == Bone.LEFT_ARM) {
			r[0] = Math.clamp(r[0], -maxArmPitch, maxArmPitch * 0.5f);
		} else if (bone == Bone.BODY) {
			r[1] = Math.clamp(r[1], -maxBodyYaw, maxBodyYaw);
		}
	}

	// ------------------------------------------------------------------ applying

	/** How much of the look's own bow the torso takes over in a move whose arms aim. */
	private static final float NOD = 0.3f;

	/** Writes a pose over a humanoid model after vanilla's setupAnim. */
	public static void apply(HumanoidModel<?> model, Pose pose) {
		float up = model.head.xRot * pose.aim, aside = model.head.yRot * pose.aim, nod = up * NOD * pose.hips;
		applyPart(model.root(), pose, Bone.ROOT);
		applyPart(model.head, pose, Bone.HEAD);
		applyPart(model.body, pose, Bone.BODY);
		model.body.xRot += nod;
		// attached shoulders: the arms hang where the torso's turn takes its shoulders, and its twist carries them along
		float a = pose.attach;
		float by = model.body.yRot;
		if (a > 0) {
			shoulder(model.rightArm, model.body, -5f, a);
			shoulder(model.leftArm, model.body, 5f, a);
		}
		applyPart(model.rightArm, pose, Bone.RIGHT_ARM);
		applyPart(model.leftArm, pose, Bone.LEFT_ARM);
		if (a > 0) {
			model.rightArm.yRot += by * a;
			model.leftArm.yRot += by * a;
		}
		if (pose.aim > 0) {
			aim(model.rightArm, up, aside);
			aim(model.leftArm, up, aside);
		}
		applyPart(model.rightLeg, pose, Bone.RIGHT_LEG);
		applyPart(model.leftLeg, pose, Bone.LEFT_LEG);
		if (pose.hips > 0) bendAtHips(model, pose, nod);
	}

	/** Turns an arm about its shoulder the way the look turns from straight ahead: {@code up} its pitch, {@code aside} its yaw. */
	private static void aim(ModelPart arm, float up, float aside) {
		Matrix3f m = new Matrix3f().rotationY(aside).rotateX(up).rotateZ(arm.zRot).rotateY(arm.yRot).rotateX(arm.xRot);
		// back to a part's own turns: about x, then y, then z
		arm.xRot = (float) Math.atan2(m.m12, m.m22);
		arm.yRot = (float) Math.asin(Math.clamp(-m.m02, -1f, 1f));
		arm.zRot = (float) Math.atan2(m.m01, m.m00);
	}

	/** The model's torso turns about the neck: moves it and what hangs on it so it turns about its lower end instead. */
	private static void bendAtHips(HumanoidModel<?> model, Pose pose, float nod) {
		int k = Bone.BODY.ordinal();
		float w = pose.weight[k], x = pose.rot[k][0] * w + nod, y = pose.rot[k][1] * w, z = pose.rot[k][2] * w;
		// where the turn takes the middle of the hips, 12 pixels under the neck
		float down = 12f * Mth.cos(x), back = 12f * Mth.sin(x), side = back * Mth.sin(y);
		float dx = (Mth.sin(z) * down - Mth.cos(z) * side) * pose.hips, dy = (12f - Mth.cos(z) * down - Mth.sin(z) * side) * pose.hips, dz = -back * Mth.cos(y) * pose.hips;
		shift(model.head, dx, dy, dz);
		shift(model.body, dx, dy, dz);
		shift(model.rightArm, dx, dy, dz);
		shift(model.leftArm, dx, dy, dz);
	}

	/** Moves an arm's pivot to where it is on the turned torso: {@code side} pixels beside and 2 under the neck. */
	private static void shoulder(ModelPart arm, ModelPart body, float side, float w) {
		float sx = Mth.sin(body.xRot), cx = Mth.cos(body.xRot), sy = Mth.sin(body.yRot), cy = Mth.cos(body.yRot), sz = Mth.sin(body.zRot), cz = Mth.cos(body.zRot);
		float x = cy * side + sy * sx * 2f, y = cx * 2f, z = cy * sx * 2f - sy * side;
		arm.x += (body.x + cz * x - sz * y - arm.x) * w;
		arm.y += (body.y + sz * x + cz * y - arm.y) * w;
		arm.z += (body.z + z - arm.z) * w;
	}

	private static void shift(ModelPart part, float x, float y, float z) {
		part.x += x;
		part.y += y;
		part.z += z;
	}

	private static void applyPart(ModelPart part, Pose pose, Bone bone) {
		int k = bone.ordinal();
		float w = pose.weight[k];
		if (w <= 0) return;
		float[] r = pose.rot[k];
		float[] p = pose.pos[k];
		if (pose.additive[k]) {
			part.xRot += r[0] * w;
			part.yRot += r[1] * w;
			part.zRot += r[2] * w;
		} else {
			part.xRot = lerpAngle(part.xRot, r[0], w);
			part.yRot = lerpAngle(part.yRot, r[1], w);
			part.zRot = lerpAngle(part.zRot, r[2], w);
		}
		part.x += p[0] * w;
		part.y += p[1] * w;
		part.z += p[2] * w;
	}

	/** First-person arm: index 0 = right arm, 1 = left arm. */
	public static void applyFirstPersonArm(ModelPart arm, Pose pose, boolean right) {
		int k = right ? 0 : 1;
		float w = pose.fpWeight[k];
		if (w <= 0) return;
		arm.xRot = lerpAngle(arm.xRot, pose.fpRot[k][0], w);
		arm.yRot = lerpAngle(arm.yRot, pose.fpRot[k][1], w);
		arm.zRot = lerpAngle(arm.zRot, pose.fpRot[k][2], w);
	}

	/** Linear, not shortest-path: a keyframe of -200 degrees must swing the long way round, as authored. */
	private static float lerpAngle(float from, float to, float w) {
		return from + (to - from) * w;
	}

	/** True if the local player currently has a first-person arm animation (so both arms should be drawn). */
	public static boolean localHasArmAnimation(float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return false;
		Pose p = sample(mc.player, partialTick);
		return p != null && (p.fpWeight[0] > 0 || p.fpWeight[1] > 0);
	}
}
