package com.avatarbending.client.fx;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.net.Payloads;

/**
 * The camera work of the Avatar State moves and the sanctuary doors (decisions 109, 113, 118), on this client only: cutscenes, screen shakes (any
 * number at once, each fading with time and with distance from its centre) and impact frames (a few frames of stark
 * black and white over the whole screen).
 * <p>
 * A cutscene plays a camera track shot in Blender ({@link CutsceneTrack}): position, look, roll and field of view per
 * tick, with cuts between shots, shots that follow the avatar or stay where they stood, an extra shake, and props (the
 * comet star) drawn by {@code AvatarMovesRenderer}. The server sends how long it lasts; the track is stretched to fit.
 * Over its last {@code blendOut} ticks the camera glides back to the player's own view. {@code CameraMixin} applies
 * the camera, roll and field of view, {@link #hud} draws the black bars and impact frames, {@code GameRendererMixin}
 * hides the hand while a cutscene plays.
 */
public final class Cinema {
	private record Shake(Vec3 pos, double radius, float strength, long start, int ticks) {
	}

	/**
	 * Every shared cutscene the server can start; each has a track in assets/avatarbending/cutscene/. Extensions add their
	 * own with {@link #scene} (decision 138).
	 */
	private static final String[] SCENES = {"sky_maelstrom", "gale_cannon", "comet_fall", "titan_wall", "earthen_moon", "sanctuary_door", "avatar_state"};
	private static final List<Shake> SHAKES = new ArrayList<>();
	private static CutsceneTrack track;
	private static long sceneStart;
	private static int sceneTicks;
	private static Vec3 anchor = Vec3.ZERO;
	private static Vec3 fwd = new Vec3(0, 0, 1);
	private static Vec3 right = new Vec3(-1, 0, 0);
	private static long impactStart = -1000;
	private static int impactFrames;
	/** The roll and field of view of this frame's cutscene camera, for the mixins. */
	private static float frameRoll;
	private static float frameFov = -1;
	private static float frameWeight;

	private Cinema() {
	}

	/** A cutscene an extension adds (its track in assets/avatarbending/cutscene/{@code id}.json). */
	public static void scene(String id) {
		FxPlayer.register("cutscene." + id, (level, fx, q) -> start(id, fx));
	}

	public static void register() {
		for (String id : SCENES) scene(id);
		FxPlayer.register("avatar.shake", (level, fx, q) -> {
			synchronized (SHAKES) {
				if (SHAKES.size() > 12) SHAKES.remove(0);
				SHAKES.add(new Shake(new Vec3(fx.x(), fx.y(), fx.z()), fx.dx(), fx.scale(), level.getGameTime(), (int) fx.dy()));
			}
		});
		FxPlayer.register("avatar.impact_frame", (level, fx, q) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.player.position().distanceTo(new Vec3(fx.x(), fx.y(), fx.z())) > fx.dx()) return;
			impactStart = level.getGameTime();
			impactFrames = Math.max(1, (int) fx.dy());
		});
	}

	private static void start(String id, Payloads.Fx fx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		CutsceneTrack t = CutsceneTrack.get(id);
		if (t == null) return;
		track = t;
		sceneStart = mc.level.getGameTime();
		sceneTicks = Math.max(1, (int) fx.scale());
		anchor = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 look = new Vec3(fx.dx(), 0, fx.dz());
		fwd = look.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : look.normalize();
		right = new Vec3(-fwd.z, 0, fwd.x);
	}

	/** Ticks into the running cutscene, in the track's own time, or -1 when none plays. */
	private static double trackTime(float pt) {
		Minecraft mc = Minecraft.getInstance();
		if (track == null || mc.level == null || mc.player == null) return -1;
		float t = (mc.level.getGameTime() - sceneStart + pt) / sceneTicks;
		if (t >= 1f || t < 0f) {
			track = null;
			return -1;
		}
		return t * track.ticks;
	}

	public static boolean inCutscene() {
		return track != null;
	}

	/** A camera pose: position, yaw, pitch and roll, and whether the player's own body is drawn. */
	public record Pose(Vec3 pos, float yaw, float pitch, float roll, boolean detached) {
	}

	private static Vec3 toWorld(Vec3 local) {
		return right.scale(local.x).add(0, local.y, 0).add(fwd.scale(local.z));
	}

	/**
	 * The cutscene camera for this frame, or null when none plays. {@code own*} is where vanilla put the camera (the
	 * player's view): the cutscene glides back to it over its last ticks.
	 */
	public static Pose camera(float pt, Vec3 ownPos, float ownYaw, float ownPitch) {
		frameFov = -1;
		frameRoll = 0;
		double time = trackTime(pt);
		if (time < 0) return null;
		Minecraft mc = Minecraft.getInstance();
		Entity p = mc.player;
		CutsceneTrack.Sample s = track.sample(time);
		Vec3 body = new Vec3(Mth.lerp(pt, p.xo, p.getX()), Mth.lerp(pt, p.yo, p.getY()), Mth.lerp(pt, p.zo, p.getZ()));
		Vec3 pos = (s.follow() ? body : anchor).add(toWorld(s.pos()));
		Vec3 d = toWorld(s.look());
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
		// the last ticks blend back into the player's own camera
		float w = track.blendOut <= 0 ? 1f : (float) Math.min(1.0, (track.ticks - time) / track.blendOut);
		w = w * w * (3 - 2 * w);
		frameWeight = w;
		frameRoll = s.roll() * w;
		frameFov = s.fov();
		Vec3 at = ownPos.add(pos.subtract(ownPos).scale(w));
		return new Pose(at, Mth.rotLerp(w, ownYaw, yaw), Mth.lerp(w, ownPitch, pitch), frameRoll, w > 0.35f);
	}

	/** The field of view this frame (vanilla's {@code own} blended towards the cutscene's), or null when none plays. */
	public static Float fov(float own) {
		if (track == null || frameFov <= 0) return null;
		return Mth.lerp(frameWeight, own, frameFov);
	}

	/** Where a cutscene prop is this frame (world position) and its radius, or null. */
	public static float[] prop(String name, float pt) {
		double time = trackTime(pt);
		if (time < 0) return null;
		float[] local = track.prop(name, time);
		if (local == null) return null;
		Vec3 at = anchor.add(toWorld(new Vec3(local[0], local[1], local[2])));
		return new float[] {(float) at.x, (float) at.y, (float) at.z, local[3]};
	}

	/** The cutscene's own shake this frame (0 when none plays). */
	private static float trackShake(float pt) {
		double time = trackTime(pt);
		return time < 0 ? 0f : track.sample(time).shake() * frameWeight;
	}

	/** A shake started on this client alone (the glider's charged boost, decision 121). */
	public static void localShake(Vec3 pos, float strength, int ticks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || strength <= 0f) return;
		synchronized (SHAKES) {
			SHAKES.add(new Shake(pos, 8.0, strength, mc.level.getGameTime(), ticks));
		}
	}

	/** [yaw, pitch, dx, dy, dz]: the shake to add to the camera this frame. */
	public static float[] shake(Vec3 camPos, float pt) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		float total = 0;
		double now = mc.level.getGameTime() + pt;
		synchronized (SHAKES) {
			Iterator<Shake> it = SHAKES.iterator();
			while (it.hasNext()) {
				Shake s = it.next();
				double age = now - s.start;
				if (age > s.ticks || age < -2) {
					it.remove();
					continue;
				}
				double d = camPos.distanceTo(s.pos);
				if (d > s.radius) continue;
				float fall = (float) (1 - d / s.radius);
				float time = (float) (1 - age / s.ticks);
				total += s.strength * fall * fall * Math.min(1f, time * 1.5f);
			}
		}
		total += trackShake(pt);
		if (total <= 0.001f) return null;
		// the giant impacts stack several shakes and aftershocks: let them get violent (decision 115)
		total = Math.min(total, 4.5f);
		double k = now * 2.7;
		return new float[] {
				(float) (Math.sin(k * 1.9) + Math.sin(k * 3.7) * 0.5) * total * 1.6f,
				(float) (Math.cos(k * 2.3) + Math.sin(k * 4.1) * 0.5) * total * 1.2f,
				(float) Math.sin(k * 3.1) * total * 0.09f,
				(float) Math.cos(k * 2.9) * total * 0.09f,
				(float) Math.sin(k * 2.2 + 1) * total * 0.09f};
	}

	/** Black bars during cutscenes, and impact frames over everything. */
	public static void hud(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		int w = g.guiWidth(), h = g.guiHeight();
		float pt = delta.getGameTimeDeltaPartialTick(false);
		double time = trackTime(pt);
		if (time >= 0) {
			float t = (float) (time / track.ticks);
			float in = Math.min(1f, Math.min(t, 1f - t) * 8f);
			int bar = Math.round(h * 0.11f * in);
			g.fill(0, 0, w, bar, 0xFF000000);
			g.fill(0, h - bar, w, h, 0xFF000000);
		}
		long age = mc.level.getGameTime() - impactStart;
		if (age >= 0 && age < impactFrames + 4) {
			if (age < impactFrames) {
				// alternating: blinding white, then inverted black
				boolean white = age % 2 == 0;
				g.fill(0, 0, w, h, white ? 0xF2FFFFFF : 0xEE000000);
				if (!white) {
					// a few white speed lines bursting from the middle, like an anime impact frame
					int cx = w / 2, cy = h / 2;
					for (int k = 0; k < 18; k++) {
						double a = k * Math.PI * 2 / 18 + age;
						int x = cx + (int) (Math.cos(a) * w * 0.28), y = cy + (int) (Math.sin(a) * h * 0.28);
						int x2 = cx + (int) (Math.cos(a) * w), y2 = cy + (int) (Math.sin(a) * h);
						line(g, x, y, x2, y2, 0xD0FFFFFF);
					}
				}
			} else {
				g.fill(0, 0, w, h, Ui.alpha(0xFFFFFF, 0.5f * (1f - (age - impactFrames) / 4f)));
			}
		}
	}

	private static void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) / 3;
		for (int i = 0; i <= steps; i++) {
			int x = x0 + (x1 - x0) * i / Math.max(1, steps);
			int y = y0 + (y1 - y0) * i / Math.max(1, steps);
			g.fill(x, y, x + 2, y + 2, color);
		}
	}

	public static void clear() {
		track = null;
		synchronized (SHAKES) {
			SHAKES.clear();
		}
	}
}
