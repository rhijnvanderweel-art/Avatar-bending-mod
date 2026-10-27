package com.avatarbending.client.fx;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * A cutscene shot in Blender (decision 113), read from {@code assets/avatarbending/cutscene/<id>.json} (written by
 * {@code tools/blender/build_cutscenes.py}). One sample per game tick: the camera position and look direction in the
 * avatar's frame (x right, y up, z forward of where they faced when it began), roll, vertical field of view and an
 * extra shake; the shots (where the cuts are and whether a shot follows the avatar or stays where they stood); and
 * props, things only this client draws for the scene (the comet star). Between ticks positions and directions follow
 * a Catmull-Rom curve within a shot, never across a cut.
 */
public final class CutsceneTrack {
	private static final Map<String, CutsceneTrack> CACHE = new HashMap<>();

	/** A camera sample: position and look in the avatar's frame, roll and field of view in degrees, shake. */
	public record Sample(Vec3 pos, Vec3 look, float roll, float fov, float shake, boolean follow) {
	}

	public final int ticks;
	public final int blendOut;
	private final float[][] frames;
	private final int[] shotOf;
	private final boolean[] shotFollows;
	private final Map<String, float[][]> props;

	private CutsceneTrack(int ticks, int blendOut, float[][] frames, int[] shotOf, boolean[] shotFollows, Map<String, float[][]> props) {
		this.ticks = ticks;
		this.blendOut = blendOut;
		this.frames = frames;
		this.shotOf = shotOf;
		this.shotFollows = shotFollows;
		this.props = props;
	}

	/** The track called {@code id}, or null when it cannot be read (reported once). */
	public static CutsceneTrack get(String id) {
		if (CACHE.containsKey(id)) return CACHE.get(id);
		CutsceneTrack track = null;
		try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(AvatarBending.id("cutscene/" + id + ".json"))) {
			track = parse(JsonParser.parseReader(in).getAsJsonObject());
		} catch (IOException | RuntimeException e) {
			AvatarBending.LOGGER.warn("Could not read the cutscene {}: {}", id, e.toString());
		}
		CACHE.put(id, track);
		return track;
	}

	private static CutsceneTrack parse(JsonObject json) {
		int ticks = json.get("ticks").getAsInt();
		int blendOut = json.has("blendOut") ? json.get("blendOut").getAsInt() : 0;
		JsonArray rows = json.getAsJsonArray("frames");
		if (ticks < 1 || rows.size() != ticks + 1) throw new IllegalArgumentException("expected " + (ticks + 1) + " frames");
		float[][] frames = new float[rows.size()][];
		for (int i = 0; i < frames.length; i++) frames[i] = floats(rows.get(i).getAsJsonArray(), 9);
		JsonArray shots = json.getAsJsonArray("shots");
		int[] shotOf = new int[frames.length];
		boolean[] follows = new boolean[shots.size()];
		for (int s = 0; s < shots.size(); s++) {
			JsonArray shot = shots.get(s).getAsJsonArray();
			int start = shot.get(0).getAsInt();
			follows[s] = shot.get(1).getAsInt() != 0;
			for (int t = Math.max(0, start); t < frames.length; t++) shotOf[t] = s;
		}
		Map<String, float[][]> props = new HashMap<>();
		if (json.has("props")) {
			for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("props").entrySet()) {
				JsonArray list = e.getValue().getAsJsonArray();
				float[][] track = new float[list.size()][];
				for (int i = 0; i < track.length; i++) track[i] = floats(list.get(i).getAsJsonArray(), 4);
				props.put(e.getKey(), track);
			}
		}
		return new CutsceneTrack(ticks, blendOut, frames, shotOf, follows, props);
	}

	private static float[] floats(JsonArray a, int n) {
		if (a.size() < n) throw new IllegalArgumentException("short row");
		float[] out = new float[n];
		for (int i = 0; i < n; i++) out[i] = a.get(i).getAsFloat();
		return out;
	}

	/** The camera at {@code time} ticks into the track (fractions between ticks). */
	public Sample sample(double time) {
		double t = Math.max(0, Math.min(ticks, time));
		int i = Math.min(ticks, (int) t);
		float f = (float) (t - i);
		int j = Math.min(ticks, i + 1);
		int shot = shotOf[i];
		if (shotOf[j] != shot) {
			j = i; // the next tick is a cut: hold this shot's last frame
			f = 0;
		}
		int h = i > 0 && shotOf[i - 1] == shot ? i - 1 : i;
		int k = j < ticks && shotOf[j + 1] == shot ? j + 1 : j;
		float[] a = frames[h], b = frames[i], c = frames[j], d = frames[k];
		Vec3 pos = new Vec3(cr(a[0], b[0], c[0], d[0], f), cr(a[1], b[1], c[1], d[1], f), cr(a[2], b[2], c[2], d[2], f));
		Vec3 look = new Vec3(cr(a[3], b[3], c[3], d[3], f), cr(a[4], b[4], c[4], d[4], f), cr(a[5], b[5], c[5], d[5], f));
		if (look.lengthSqr() < 1e-6) look = new Vec3(0, 0, 1);
		return new Sample(pos, look.normalize(), lerp(b[6], c[6], f), lerp(b[7], c[7], f), lerp(b[8], c[8], f), shotFollows[shot]);
	}

	/** A prop's position (in the frame of where the avatar stood) and radius at {@code time}, or null. */
	public float[] prop(String name, double time) {
		float[][] track = props.get(name);
		if (track == null || track.length == 0) return null;
		double t = Math.max(0, Math.min(track.length - 1, time));
		int i = (int) t, j = Math.min(track.length - 1, i + 1);
		float f = (float) (t - i);
		float[] out = new float[4];
		for (int k = 0; k < 4; k++) out[k] = lerp(track[i][k], track[j][k], f);
		return out;
	}

	private static float lerp(float a, float b, float f) {
		return a + (b - a) * f;
	}

	/** Catmull-Rom between b and c. */
	private static double cr(float a, float b, float c, float d, float t) {
		float t2 = t * t, t3 = t2 * t;
		return 0.5 * (2 * b + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3);
	}
}
