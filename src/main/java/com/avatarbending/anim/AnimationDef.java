package com.avatarbending.anim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * One data-driven animation (data/avatarbending/bending_animation/&lt;id&gt;.json).
 *
 * <p>Shared by server and client: the server uses {@link #length}, {@link #events} and {@link #cues} to time gameplay
 * and sounds on the release frame; the client samples the bone keyframes. The server sends the raw JSON of every
 * definition to each client, so both sides always use the same timings.
 */
public final class AnimationDef {
	/**
	 * The parts an animation can pose. {@code RIGHT_BLADE} and {@code LEFT_BLADE} are not parts of the body but the
	 * blade held in that fist (decision 125, Fire Daggers): {@code rot} = [swing, plane, roll] in degrees (swing 0: the
	 * blade runs on along the arm, 90: straight out of the fist, towards 180: back along the forearm; plane: which side
	 * of the fist it swings to, 0 the little-finger side, 90 the outside of the arm, 180 the thumb side) and {@code pos}
	 * = [stretch, flare, 0] (how much longer and how much hotter than at rest).
	 */
	public enum Bone {
		ROOT, HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG, RIGHT_BLADE, LEFT_BLADE;

		public static Bone byName(String name) {
			return valueOf(name.toUpperCase(Locale.ROOT));
		}
	}

	/** Which slot of the pose layer an animation occupies; a new animation replaces the old one in the same channel. */
	public enum Channel {
		UPPER, LOWER, FULL, OVERLAY;

		public static Channel byName(String name) {
			try {
				return valueOf(name.toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				return UPPER;
			}
		}
	}

	public record Keyframe(float t, float[] rot, float[] pos, Easing ease) {
	}

	/** The groups whose leaning torsos stay on their legs by themselves (see {@link #overHips}). */
	private static final Set<String> ELEMENTS = Set.of("air/", "water/", "fire/", "earth/", "common/");

	public final String id;
	public final String rawJson;
	public final float length;
	public final Channel channel;
	public final float blendIn;
	public final float blendOut;
	public final boolean loop;
	/** Keeps the last frame after the end until stopped (charge poses); otherwise the animation fades out at its end. */
	public final boolean hold;
	public final Map<String, Float> events;
	public final Map<String, String> cues;
	public final Map<Bone, List<Keyframe>> bones;
	public final Map<Bone, List<Keyframe>> firstPerson;
	public final Set<Bone> additive;
	/**
	 * The shoulders follow the torso's twist (like vanilla's attack swing) and arm yaw is read relative to the torso, so
	 * punches that turn the body keep the arms on the shoulders.
	 */
	public final boolean attachArms;
	/**
	 * How far the arms follow where the head looks, over time: ticks and weights in turn, empty when they do not (decisions
	 * 121 and 139). Both arms turn about their shoulders as the look does, so a pose authored looking straight ahead aims
	 * up, down and aside. {@code "aim_arms"} is true, a weight, or a list of [tick, weight] pairs.
	 */
	private final float[] aim;
	/**
	 * A torso that leans bends at the hips instead of the neck (decision 139): it, the head and the arms are moved along
	 * so its lower end stays on the legs. So in every animation of the four elements that does not place the legs itself.
	 */
	public final boolean overHips;
	/**
	 * The legs take a stance of this move only while the bender stands still on the ground (decision 139): walking, they
	 * walk under it. So the move can be done on the run and still has its footwork.
	 */
	public final boolean stance;

	private AnimationDef(String id, String rawJson, JsonObject o) {
		this.id = id;
		this.rawJson = rawJson;
		this.length = num(o, "length", 20);
		this.channel = Channel.byName(str(o, "layer", "upper"));
		this.blendIn = num(o, "blend_in", 3);
		this.blendOut = num(o, "blend_out", 4);
		this.loop = o.has("loop") && o.get("loop").getAsBoolean();
		this.hold = o.has("hold") && o.get("hold").getAsBoolean();
		this.attachArms = o.has("attach_arms") && o.get("attach_arms").getAsBoolean();
		this.aim = weights(o.get("aim_arms"));
		this.stance = o.has("stance") && o.get("stance").getAsBoolean();

		Map<String, Float> ev = new HashMap<>();
		if (o.has("events")) {
			for (var e : o.getAsJsonObject("events").entrySet()) ev.put(e.getKey(), e.getValue().getAsFloat());
		}
		this.events = Collections.unmodifiableMap(ev);

		Map<String, String> cu = new HashMap<>();
		if (o.has("cues")) {
			for (var e : o.getAsJsonObject("cues").entrySet()) cu.put(e.getKey(), e.getValue().getAsString());
		}
		this.cues = Collections.unmodifiableMap(cu);

		this.bones = parseBones(o.getAsJsonObject("bones"));
		this.firstPerson = parseBones(o.getAsJsonObject("first_person"));

		Set<Bone> add = new HashSet<>();
		if (o.has("additive")) {
			for (JsonElement e : o.getAsJsonArray("additive")) add.add(Bone.byName(e.getAsString()));
		}
		this.additive = Collections.unmodifiableSet(add);
		this.overHips = o.has("over_hips") ? o.get("over_hips").getAsBoolean() : ELEMENTS.contains(id.substring(0, id.indexOf('/') + 1)) && !placed(Bone.RIGHT_LEG) && !placed(Bone.LEFT_LEG);
	}

	/** Whether this animation moves a bone from where it is, not only turns it. */
	private boolean placed(Bone bone) {
		for (Keyframe k : bones.getOrDefault(bone, List.of())) {
			for (float v : k.pos()) if (Math.abs(v) > 0.01f) return true;
		}
		return false;
	}

	public static AnimationDef parse(String id, String rawJson, JsonObject o) {
		return new AnimationDef(id, rawJson, o);
	}

	/** Tick of a named event, or -1 if the animation has no such event. */
	public float event(String name) {
		Float t = events.get(name);
		return t == null ? -1 : t;
	}

	/** The release frame: where the effect spawns. Defaults to the middle of the animation. */
	public float releaseTick() {
		Float t = events.get("release");
		return t == null ? length / 2 : t;
	}

	/** Whether the arms ever follow the look. */
	public boolean aims() {
		return aim.length > 0;
	}

	/** How far the arms follow the look at time {@code t} (0 to 1). */
	public float aim(float t) {
		if (aim.length == 0) return 0f;
		if (loop && length > 0) t = t % length;
		if (t <= aim[0]) return aim[1];
		for (int k = 2; k < aim.length; k += 2) {
			if (t <= aim[k]) return aim[k - 1] + (aim[k + 1] - aim[k - 1]) * (t - aim[k - 2]) / Math.max(1e-4f, aim[k] - aim[k - 2]);
		}
		return aim[aim.length - 1];
	}

	public boolean owns(Bone bone) {
		return bones.containsKey(bone);
	}

	/**
	 * Samples a bone at time {@code t} (ticks). Writes rotation (degrees) into {@code rotOut} and position offset
	 * (model pixels) into {@code posOut}. Returns false if the animation does not animate that bone.
	 */
	public boolean sample(Map<Bone, List<Keyframe>> track, Bone bone, float t, float[] rotOut, float[] posOut) {
		List<Keyframe> keys = track.get(bone);
		if (keys == null || keys.isEmpty()) return false;
		if (loop && length > 0) t = t % length;
		Keyframe first = keys.getFirst();
		if (t <= first.t || keys.size() == 1) {
			copy(first, rotOut, posOut);
			return true;
		}
		for (int k = 1; k < keys.size(); k++) {
			Keyframe b = keys.get(k);
			if (t <= b.t) {
				Keyframe a = keys.get(k - 1);
				float span = Math.max(1e-4f, b.t - a.t);
				float w = (float) b.ease.apply((t - a.t) / span);
				for (int c = 0; c < 3; c++) {
					rotOut[c] = a.rot[c] + (b.rot[c] - a.rot[c]) * w;
					posOut[c] = a.pos[c] + (b.pos[c] - a.pos[c]) * w;
				}
				return true;
			}
		}
		copy(keys.getLast(), rotOut, posOut);
		return true;
	}

	private static void copy(Keyframe k, float[] rot, float[] pos) {
		System.arraycopy(k.rot, 0, rot, 0, 3);
		System.arraycopy(k.pos, 0, pos, 0, 3);
	}

	private static Map<Bone, List<Keyframe>> parseBones(JsonObject obj) {
		Map<Bone, List<Keyframe>> out = new EnumMap<>(Bone.class);
		if (obj == null) return Collections.unmodifiableMap(out);
		for (var e : obj.entrySet()) {
			Bone bone = Bone.byName(e.getKey());
			List<Keyframe> keys = new ArrayList<>();
			for (JsonElement k : e.getValue().getAsJsonArray()) {
				JsonObject ko = k.getAsJsonObject();
				keys.add(new Keyframe(num(ko, "t", 0), vec(ko.getAsJsonArray("rot")), vec(ko.getAsJsonArray("pos")),
						Easing.byName(str(ko, "ease", "ease_in_out_sine"))));
			}
			keys.sort((a, b) -> Float.compare(a.t, b.t));
			out.put(bone, List.copyOf(keys));
		}
		return Collections.unmodifiableMap(out);
	}

	/** A weight over time as ticks and weights in turn: from true, a number or a list of pairs. */
	private static float[] weights(JsonElement e) {
		if (e == null) return new float[0];
		if (!e.isJsonArray()) {
			float w = e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() ? 1f : 0f : e.getAsFloat();
			return w == 0 ? new float[0] : new float[] {0f, w};
		}
		JsonArray a = e.getAsJsonArray();
		float[] out = new float[a.size() * 2];
		for (int k = 0; k < a.size(); k++) {
			out[2 * k] = a.get(k).getAsJsonArray().get(0).getAsFloat();
			out[2 * k + 1] = a.get(k).getAsJsonArray().get(1).getAsFloat();
		}
		return out;
	}

	private static float[] vec(JsonArray a) {
		float[] v = new float[3];
		if (a != null) {
			for (int k = 0; k < Math.min(3, a.size()); k++) v[k] = a.get(k).getAsFloat();
		}
		return v;
	}

	private static float num(JsonObject o, String key, float def) {
		return o.has(key) ? o.get(key).getAsFloat() : def;
	}

	private static String str(JsonObject o, String key, String def) {
		return o.has(key) ? o.get(key).getAsString() : def;
	}
}
