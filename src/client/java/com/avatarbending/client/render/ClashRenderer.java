package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/**
 * Beam clashes on the client (decision 115). Everyone near a clash sees both beams running from their benders' hands to
 * the clash point, drawn live from the meter the server sends (so the winning side's beam fills most of the line), and a
 * churning burst of both colours where they meet. The two benders themselves get a side view of the whole clash
 * (CameraMixin), the meter across the top of the screen with each side where it stands on screen, and every press of the
 * jump key is sent to the server.
 */
public final class ClashRenderer {
	private static final class Clash {
		int userA, userB;
		String kindA, kindB;
		float progress;
		float shown;
		long since;
		long lastPacket;
	}

	private record Flash(Vec3 from, Vec3 dir, float length, String kind, long start) {
	}

	private static final Map<Integer, Clash> CLASHES = new HashMap<>();
	private static Flash flash;

	private ClashRenderer() {
	}

	private static long now() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}

	public static void onPacket(Payloads.Clash p) {
		if (!p.active()) {
			Clash old = CLASHES.remove(p.id());
			if (old != null && p.winner() != 0) {
				// the winner's beam blasts through: a short, thick beam on past the loser (drawn by the "clash.win" fx too)
				ClientLevel level = Minecraft.getInstance().level;
				Entity w = level == null ? null : level.getEntity(p.winner() == 1 ? p.userA() : p.userB());
				Entity l = level == null ? null : level.getEntity(p.winner() == 1 ? p.userB() : p.userA());
				if (w != null && l != null) {
					Vec3 from = hand(w, l, 1f);
					Vec3 d = l.getEyePosition().subtract(from);
					flash = new Flash(from, d.normalize(), (float) d.length() + 8f, p.winner() == 1 ? p.kindA() : p.kindB(), now());
				}
			}
			return;
		}
		Clash c = CLASHES.computeIfAbsent(p.id(), id -> {
			Clash n = new Clash();
			n.since = now();
			n.shown = p.progress();
			return n;
		});
		c.userA = p.userA();
		c.userB = p.userB();
		c.kindA = p.kindA();
		c.kindB = p.kindB();
		c.progress = p.progress();
		c.lastPacket = now();
	}

	public static void clear() {
		CLASHES.clear();
		flash = null;
	}

	/** True while this entity is in a clash (its normal beam visuals step aside for the clash's). */
	public static boolean inClash(Entity e) {
		for (Clash c : CLASHES.values()) {
			if (c.userA == e.getId() || c.userB == e.getId()) return true;
		}
		return false;
	}

	/** The clash the local player is in, or null. */
	private static Clash mine() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		for (Clash c : CLASHES.values()) {
			if (c.userA == mc.player.getId() || c.userB == mc.player.getId()) return c;
		}
		return null;
	}

	/** Once per client tick: the meter eases towards the server's value, stale clashes go, jump presses are sent. */
	public static void tick(Minecraft mc) {
		long now = now();
		Iterator<Clash> it = CLASHES.values().iterator();
		while (it.hasNext()) {
			Clash c = it.next();
			if (now - c.lastPacket > 40) it.remove();
			else c.shown += (c.progress - c.shown) * 0.35f;
		}
		boolean in = mine() != null;
		while (mc.options.keyJump.consumeClick()) {
			if (in) ClientPlayNetworking.send(new Payloads.ClashPush());
		}
	}

	private static Vec3 hand(Entity of, Entity toward, float pt) {
		Vec3 from = of.getEyePosition(pt).add(0, -0.25, 0);
		Vec3 to = toward.getEyePosition(pt).add(0, -0.25, 0);
		Vec3 d = to.subtract(from);
		return d.lengthSqr() < 1e-4 ? from : from.add(d.normalize().scale(0.8));
	}

	// ------------------------------------------------------------------ world

	static void render(PoseStack pose, SubmitNodeCollector c, Vec3 cam, float pt, ClientLevel level) {
		double t = level.getGameTime() + (double) pt;
		for (Clash clash : CLASHES.values()) {
			Entity a = level.getEntity(clash.userA);
			Entity b = level.getEntity(clash.userB);
			if (a == null || b == null) continue;
			Vec3 oa = hand(a, b, pt);
			Vec3 ob = hand(b, a, pt);
			Vec3 point = oa.add(ob.subtract(oa).scale(0.5 + 0.5 * clash.shown));
			beam(pose, c, oa, point, clash.kindA, cam, (float) t);
			beam(pose, c, ob, point, clash.kindB, cam, (float) t);
			burst(pose, c, point, clash.kindA, clash.kindB, cam, (float) t);
		}
		if (flash != null) {
			float f = (float) ((t - flash.start) / 12.0);
			if (f >= 1f) flash = null;
			else beam(pose, c, flash.from, flash.from.add(flash.dir.scale(flash.length)), flash.kind + "!", cam, (float) t);
		}
	}

	/** One side's beam from {@code from} to {@code to}, in its element's look; "+" thicker (empowered), "!" the win blast. */
	private static void beam(PoseStack pose, SubmitNodeCollector c, Vec3 from, Vec3 to, String kind, Vec3 cam, float t) {
		Vec3 d = to.subtract(from);
		double len = d.length();
		if (len < 0.05) return;
		float r = kind.contains("!") ? 1.6f : kind.contains("+") ? 1.1f : 0.8f;
		String k = kind.replace("+", "").replace("!", "");
		float yaw = (float) Math.toDegrees(Math.atan2(d.x, d.z));
		float pitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(d.y / len, -1, 1)));
		double spacing = 0.7;
		for (double s = (t * 0.6) % spacing; s < len; s += spacing) {
			Vec3 p = from.add(d.scale(s / len)).subtract(cam);
			EntityRenderState st = state(t + (float) s * 3f);
			float size = r * (0.85f + 0.15f * Mth.sin(t * 0.8f + (float) s));
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(yaw));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
			WindModels.rotate(pose, Axis.ZP.rotationDegrees((float) (t * 20 + s * 50) % 360f));
			switch (k) {
				case "air" -> {
					pose.scale(size * 1.8f, size * 1.8f, size * 1.2f);
					WindModels.submit(c, WindModels.ring(), st, pose, 0xE0FFFFFF);
					pose.scale(0.7f, 0.7f, 0.7f);
					WindModels.submit(c, WindModels.ball(), st, pose, 0xC0FFFFFF);
				}
				case "water" -> {
					pose.scale(size * 1.6f, size * 1.6f, size * 1.6f);
					WaterModels.water(c, WindModels.ball(), st, pose, WindModels.FULL_BRIGHT, 0xE8FFFFFF);
				}
				default -> {
					boolean blue = k.equals("blue_fire");
					pose.scale(size * 1.7f, size * 1.7f, size * 1.7f);
					FireModels.fire(c, WindModels.ball(), st, pose, blue, 0xF0FFFFFF);
					pose.scale(1.3f, 1.3f, 1.3f);
					FireModels.glow(c, WindModels.ball(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(blue), 0.5f);
				}
			}
			pose.popPose();
		}
	}

	/** Where the beams meet: both elements churning into each other around a white-hot core. */
	private static void burst(PoseStack pose, SubmitNodeCollector c, Vec3 at, String kindA, String kindB, Vec3 cam, float t) {
		Vec3 p = at.subtract(cam);
		float pulse = 2.6f + 0.5f * Mth.sin(t * 1.3f);
		for (int i = 0; i < 2; i++) {
			String k = (i == 0 ? kindA : kindB).replace("+", "");
			EntityRenderState st = state(t + i * 17);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((t * (i == 0 ? 23f : -31f)) % 360f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees((t * 17f + i * 90f) % 360f));
			float s = pulse * (i == 0 ? 1f : 0.85f);
			pose.scale(s, s, s);
			switch (k) {
				case "air" -> WindModels.submit(c, WindModels.ball(), st, pose, 0xB0FFFFFF);
				case "water" -> WaterModels.water(c, WindModels.ball(), st, pose, WindModels.FULL_BRIGHT, 0xC0FFFFFF);
				default -> FireModels.fire(c, WindModels.ball(), st, pose, k.equals("blue_fire"), 0xD0FFFFFF);
			}
			pose.scale(1.4f, 0.25f, 1.4f);
			WindModels.submit(c, WindModels.ring(), st, pose, 0xA0FFFFFF);
			pose.popPose();
		}
		EntityRenderState st = state(t);
		pose.pushPose();
		pose.translate(p.x, p.y, p.z);
		float core = 1.1f + 0.3f * Mth.sin(t * 2.1f);
		pose.scale(core, core, core);
		FireModels.glow(c, WindModels.ball(), st, pose, FireModels.FIRE, 0xFFFFFF, 0.8f);
		pose.popPose();
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}

	// ------------------------------------------------------------------ camera

	/**
	 * For a bender in a clash: a camera off to the side of the line between the two, far enough back to see both ends,
	 * easing in over half a second. Returns {position, look target} or null.
	 */
	public static Vec3[] camera(float pt, Vec3 normalPos) {
		Clash clash = mine();
		Minecraft mc = Minecraft.getInstance();
		if (clash == null || mc.level == null) return null;
		Entity a = mc.level.getEntity(clash.userA);
		Entity b = mc.level.getEntity(clash.userB);
		if (a == null || b == null) return null;
		Vec3 oa = a.getEyePosition(pt);
		Vec3 ob = b.getEyePosition(pt);
		Vec3 mid = oa.add(ob).scale(0.5);
		Vec3 axis = ob.subtract(oa);
		double len = Math.max(2, axis.length());
		Vec3 side = axis.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		double dist = Math.max(6, len * BendingConfig.get().d("combat.beamClash.sideViewDistance"));
		Vec3 target = mid.add(side.scale(dist)).add(0, 1.5 + len * 0.08, 0);
		float ease = Mth.clamp((float) ((mc.level.getGameTime() + pt - clash.since) / 10.0), 0f, 1f);
		ease = ease * ease * (3 - 2 * ease);
		return new Vec3[] {normalPos.add(target.subtract(normalPos).scale(ease)), mid};
	}

	// ------------------------------------------------------------------ HUD

	/** The meter: each bender's colour from their side of the screen, meeting at the clash point; "mash jump". */
	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Clash clash = mine();
		Minecraft mc = Minecraft.getInstance();
		if (clash == null || mc.level == null || mc.player == null) return;
		Entity a = mc.level.getEntity(clash.userA);
		Entity b = mc.level.getEntity(clash.userB);
		if (a == null || b == null) return;
		// which of the two stands on the left of the screen, seen from the side camera
		double yaw = Math.toRadians(mc.gameRenderer.mainCamera().yRot());
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		boolean aLeft = a.position().subtract(b.position()).dot(right) < 0;
		float f = 0.5f + 0.5f * clash.shown; // share of the line held by a
		float leftShare = aLeft ? f : 1 - f;
		int w = g.guiWidth();
		int bw = Math.min(260, w - 40);
		int x = (w - bw) / 2;
		int y = 26;
		int leftColor = color(aLeft ? clash.kindA : clash.kindB);
		int rightColor = color(aLeft ? clash.kindB : clash.kindA);
		int split = x + Math.round(bw * leftShare);
		g.fill(x - 2, y - 2, x + bw + 2, y + 12, 0xC0000000);
		g.fill(x, y, split, y + 10, leftColor);
		g.fill(split, y, x + bw, y + 10, rightColor);
		g.fill(split - 1, y - 3, split + 1, y + 13, Ui.alpha(0xFFFFFF, 0.6f + 0.4f * Ui.pulse(300)));
		boolean meLeft = (mc.player.getId() == clash.userA) == aLeft;
		g.centeredText(mc.font, Component.translatable("gui.avatarbending.clash.you"), meLeft ? x + 16 : x + bw - 16, y + 16, Ui.TEXT_GOLD);
		g.centeredText(mc.font, Component.translatable("gui.avatarbending.clash.mash", mc.options.keyJump.getTranslatedKeyMessage()),
				w / 2, y + 16, Ui.alpha(0xFFFFFF, 0.7f + 0.3f * Ui.pulse(400)));
	}

	private static int color(String kind) {
		return switch (kind.replace("+", "")) {
			case "air" -> 0xFFE8E4D8;
			case "water" -> 0xFF3F8FE8;
			case "blue_fire" -> 0xFF3F8CF0;
			default -> 0xFFFF6A10;
		};
	}
}
