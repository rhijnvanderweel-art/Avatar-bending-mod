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
 * The camera work of the Avatar State moves (decision 109), on this client only: cutscenes (the camera flies a
 * scripted path around the local player for a few seconds, with black bars, and the hand hidden), screen shakes (any
 * number at once, each fading with time and with distance from its centre) and impact frames (a few frames of stark
 * black and white over the whole screen). {@code CameraMixin} applies the camera, {@link #hud} draws the bars and
 * frames, {@code GameRendererMixin} hides the hand while a cutscene plays.
 */
public final class Cinema {
	private record Shake(Vec3 pos, double radius, float strength, long start, int ticks) {
	}

	private static final List<Shake> SHAKES = new ArrayList<>();
	private static String scene;
	private static long sceneStart;
	private static int sceneTicks;
	private static Vec3 anchor = Vec3.ZERO;
	private static float anchorYaw;
	private static long impactStart = -1000;
	private static int impactFrames;

	private Cinema() {
	}

	public static void register() {
		for (String id : new String[] {"sky_maelstrom", "gale_cannon", "comet_fall"}) {
			FxPlayer.register("cutscene." + id, (level, fx, q) -> start(id, fx));
		}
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
		scene = id;
		sceneStart = mc.level.getGameTime();
		sceneTicks = Math.max(1, (int) fx.scale());
		anchor = new Vec3(fx.x(), fx.y(), fx.z());
		anchorYaw = (float) Math.toDegrees(Math.atan2(-fx.dx(), fx.dz()));
	}

	/** 0..1 through the running cutscene, or -1 when none plays. */
	private static float progress(float pt) {
		Minecraft mc = Minecraft.getInstance();
		if (scene == null || mc.level == null || mc.player == null) return -1;
		float t = (mc.level.getGameTime() - sceneStart + pt) / sceneTicks;
		if (t >= 1f || t < 0f) {
			scene = null;
			return -1;
		}
		return t;
	}

	public static boolean inCutscene() {
		return scene != null;
	}

	/** A camera pose: position, yaw and pitch. */
	public record Pose(Vec3 pos, float yaw, float pitch) {
	}

	/** The cutscene camera for this frame, or null when no cutscene plays. */
	public static Pose camera(float pt) {
		float t = progress(pt);
		if (t < 0) return null;
		Minecraft mc = Minecraft.getInstance();
		Entity p = mc.player;
		Vec3 body = new Vec3(Mth.lerp(pt, p.xo, p.getX()), Mth.lerp(pt, p.yo, p.getY()), Mth.lerp(pt, p.zo, p.getZ()));
		double yaw = Math.toRadians(anchorYaw);
		Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
		Vec3 cam;
		Vec3 look;
		switch (scene) {
			case "sky_maelstrom" -> {
				// circling the rising avatar, faster and faster, from below to above
				double a = yaw + Math.PI + t * t * Math.PI * 7;
				double r = 5.5 + 3.5 * t;
				cam = body.add(Math.sin(a) * r, -1.2 + 4.5 * t, -Math.cos(a) * r);
				look = body.add(0, 1.0, 0);
			}
			case "gale_cannon" -> {
				// close on the hands, pulling back as the air streams in
				double s = smooth(t);
				cam = body.add(fwd.scale(1.6 + 2.5 * s)).add(right.scale(1.3 + 2.2 * s)).add(0, 1.5 + 0.8 * s, 0);
				look = body.add(fwd.scale(0.5)).add(right.scale(0.3)).add(0, 1.15, 0);
			}
			default -> { // comet_fall: a low hero shot, then up towards the sky the comet comes from
				double s = smooth(t);
				cam = body.add(fwd.scale(3.2 - 0.8 * s)).add(right.scale(1.2)).add(0, 0.4 + 0.6 * s, 0);
				look = body.add(0, 1.6 + s * s * 9.0, 0).add(fwd.scale(-s * 3.0));
			}
		}
		Vec3 d = look.subtract(cam);
		float camYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float camPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
		return new Pose(cam, camYaw, camPitch);
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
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
		if (total <= 0.001f) return null;
		total = Math.min(total, 3f);
		double k = now * 2.7;
		return new float[] {
				(float) (Math.sin(k * 1.9) + Math.sin(k * 3.7) * 0.5) * total * 1.6f,
				(float) (Math.cos(k * 2.3) + Math.sin(k * 4.1) * 0.5) * total * 1.2f,
				(float) Math.sin(k * 3.1) * total * 0.06f,
				(float) Math.cos(k * 2.9) * total * 0.06f,
				(float) Math.sin(k * 2.2 + 1) * total * 0.06f};
	}

	/** Black bars during cutscenes, and impact frames over everything. */
	public static void hud(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		int w = g.guiWidth(), h = g.guiHeight();
		float pt = delta.getGameTimeDeltaPartialTick(false);
		float t = progress(pt);
		if (t >= 0) {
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
		scene = null;
		synchronized (SHAKES) {
			SHAKES.clear();
		}
	}
}
