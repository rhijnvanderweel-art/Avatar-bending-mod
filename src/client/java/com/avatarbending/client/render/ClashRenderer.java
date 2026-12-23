package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.look.Duel;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.game.Looks;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/**
 * Beam clashes on the client (decisions 115, 125). Everyone near a clash sees both beams running from their benders'
 * hands to the clash point, drawn live from the meter the server sends, and the two benders themselves get a side view
 * of the whole clash (CameraMixin), the meter across the top of the screen, and every press of the jump key is sent to
 * the server.
 *
 * <p>A beam is as thick as its blast is strong and as the share of the line it holds, so the side that is winning swells
 * while the other thins and wavers. Every push that moves the point sends a swelling down the pusher's beam, and the point
 * flares when it arrives. When it is decided the clash stays on screen ({@code finishTicks}): the loser's beam collapses,
 * the winner's head drives from the point through the loser and on, bursting where they stood; a draw bursts in the middle.
 * The side view sways gently, leans towards the point, and stays to watch the finish.
 *
 * <p>Decision 139 draws all of it anew: this class knows what is going on in a clash, {@link Duel} is what it looks like.
 */
public final class ClashRenderer {
	private static final class Clash {
		int id;
		int userA, userB;
		String kindA = "air", kindB = "air";
		float strengthA = 1f, strengthB = 1f;
		float progress;
		float shown;
		long since;
		long lastPacket;
		/** Swellings running down a beam after a push: {side (0 = a, 1 = b), game time it left the hands}. */
		final List<double[]> surges = new ArrayList<>();
		/** How hard the clash point flares (a push adds to it, it cools by itself). */
		float heat;
		/** -1 while it lasts; once decided 0 (a draw), 1 (a won) or 2 (b won). */
		int winner = -1;
		long endedAt;
		/** The beams have met: their first burst was shown. */
		boolean met;
		/** The end's burst was shown. */
		boolean burst;
	}

	private static Duel.Kind kind(String kind) {
		return switch (kind.replace("+", "")) {
			case "air" -> Duel.Kind.AIR;
			case "water" -> Duel.Kind.WATER;
			case "blue_fire" -> Duel.Kind.BLUE_FIRE;
			default -> Duel.Kind.FIRE;
		};
	}

	private static final Map<Integer, Clash> CLASHES = new HashMap<>();

	private ClashRenderer() {
	}

	private static long now() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}

	private static float finishTicks() {
		return Math.max(8f, BendingConfig.get().f("combat.beamClash.finishTicks"));
	}

	public static void onPacket(Payloads.Clash p) {
		if (!p.active()) {
			// decided: it stays to play its finish
			Clash c = CLASHES.get(p.id());
			if (c != null && c.winner < 0) {
				c.winner = p.winner();
				c.endedAt = now();
			}
			return;
		}
		Clash c = CLASHES.computeIfAbsent(p.id(), id -> {
			Clash n = new Clash();
			n.id = id;
			n.since = now();
			n.shown = p.progress();
			n.progress = p.progress();
			return n;
		});
		if (c.winner >= 0) return;
		c.userA = p.userA();
		c.userB = p.userB();
		c.kindA = p.kindA();
		c.kindB = p.kindB();
		c.strengthA = p.strengthA();
		c.strengthB = p.strengthB();
		// a push that moved the point: a surge runs down the pusher's beam and the point flares when it arrives
		float moved = p.progress() - c.progress;
		int side = moved > 0 ? 0 : 1;
		if (Math.abs(moved) > 0.004f && c.surges.stream().noneMatch(s -> (int) s[0] == side && now() - s[1] < SURGE_EVERY)) {
			c.surges.add(new double[] {side, now()});
			c.heat = Math.min(1.6f, c.heat + 0.3f);
		}
		c.progress = p.progress();
		c.lastPacket = now();
	}

	public static void clear() {
		CLASHES.clear();
	}

	/** True while this entity is in a clash (its normal beam visuals step aside for the clash's). */
	public static boolean inClash(Entity e) {
		for (Clash c : CLASHES.values()) {
			if (c.winner < 0 && (c.userA == e.getId() || c.userB == e.getId())) return true;
		}
		return false;
	}

	/** True while the local player is in a beam clash that is still being fought (their jump key pushes the beam). */
	public static boolean inClash() {
		return mine(false) != null;
	}

	/** The clash the local player is in (or, with {@code finishing}, was in and is watching the end of), or null. */
	private static Clash mine(boolean finishing) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		for (Clash c : CLASHES.values()) {
			if ((finishing || c.winner < 0) && (c.userA == mc.player.getId() || c.userB == mc.player.getId())) return c;
		}
		return null;
	}

	/** Once per client tick: the meter eases towards the server's value, finished and stale clashes go, jump presses are sent. */
	public static void tick(Minecraft mc) {
		long now = now();
		float finish = finishTicks();
		Iterator<Clash> it = CLASHES.values().iterator();
		while (it.hasNext()) {
			Clash c = it.next();
			if (c.winner >= 0 ? now - c.endedAt > finish : now - c.lastPacket > 40) {
				it.remove();
				continue;
			}
			c.shown += (c.progress - c.shown) * 0.35f;
			c.heat *= 0.88f;
			c.surges.removeIf(s -> now - s[1] > SURGE_TICKS + Duel.RING);
			if (mc.level != null && !mc.isPaused()) emit(c, mc.level, now);
		}
		boolean in = mine(false) != null;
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

	/** Ticks a surge takes from the hands to the clash point, and the fewest between two of one side's. */
	private static final float SURGE_TICKS = 6f, SURGE_EVERY = 4f;

	/** Where a clash's two ends and its point are this tick (world space), or null if a bender is out of sight. */
	private static Vec3[] ends(Clash clash, ClientLevel level, float pt) {
		Entity a = level.getEntity(clash.userA);
		Entity b = level.getEntity(clash.userB);
		if (a == null || b == null) return null;
		Vec3 oa = hand(a, b, pt), ob = hand(b, a, pt);
		if (oa.distanceToSqr(ob) < 0.25) return null;
		return new Vec3[] {oa, ob, oa.add(ob.subtract(oa).scale(0.5 + 0.5 * clash.shown))};
	}

	/** Once a tick: what is thrown off the point, and the bursts of the beams meeting, of a push arriving and of the end. */
	private static void emit(Clash clash, ClientLevel level, long now) {
		Vec3[] e = ends(clash, level, 1f);
		if (e == null) return;
		Vec3 point = e[2];
		Vector3f axis = way(e[0], e[1]);
		Duel.Kind a = kind(clash.kindA), b = kind(clash.kindB);
		if (clash.winner >= 0) {
			end(clash, e, axis, now - clash.endedAt);
			return;
		}
		float size = size(clash);
		if (!clash.met) {
			clash.met = true;
			Looks.play(Duel.burst(a, 1.5f * size, -axis.x, -axis.y, -axis.z), point.x, point.y, point.z);
			Looks.play(Duel.burst(b, 1.5f * size, axis.x, axis.y, axis.z), point.x, point.y, point.z);
			Cinema.localShake(point, 0.4f, 10);
		}
		Duel.tick(Looks.stage(), point.x, point.y, point.z, axis, a, b, size);
		for (double[] s : clash.surges) {
			if ((int) (now - s[1]) == (int) SURGE_TICKS) Duel.pushed(Looks.stage(), point.x, point.y, point.z, (int) s[0] == 0 ? a : b, size);
		}
	}

	/** It is decided, {@code tf} ticks ago: the blast breaks over the one who lost, or both burst in the middle. */
	private static void end(Clash clash, Vec3[] e, Vector3f axis, long tf) {
		if (clash.burst || clash.winner > 0 && tf < 2) return;
		clash.burst = true;
		if (clash.winner == 0) {
			Looks.play(Duel.burst(kind(clash.kindA), 3.4f, -axis.x, -axis.y + 0.5f, -axis.z), e[2].x, e[2].y, e[2].z);
			Looks.play(Duel.burst(kind(clash.kindB), 3.4f, axis.x, axis.y + 0.5f, axis.z), e[2].x, e[2].y, e[2].z);
			return;
		}
		boolean aWon = clash.winner == 1;
		Vec3 loser = aWon ? e[1] : e[0];
		float on = aWon ? 1f : -1f, strength = aWon ? clash.strengthA : clash.strengthB;
		Looks.play(Duel.burst(kind(aWon ? clash.kindA : clash.kindB), 2.8f + 0.7f * strength, on * axis.x, on * axis.y + 0.6f, on * axis.z), loser.x, loser.y, loser.z);
	}

	/** Draws every clash near by; {@code p} is a brush begun at the camera (decision 139). */
	public static void draw(Paint p, ClientLevel level, float pt, Vec3 cam) {
		double clock = level.getGameTime() + (double) pt;
		for (Clash clash : CLASHES.values()) {
			Vec3[] e = ends(clash, level, pt);
			if (e == null) continue;
			p.light = Looks.ground().light(e[2].x, e[2].y, e[2].z);
			Vector3f oa = e[0].subtract(cam).toVector3f(), ob = e[1].subtract(cam).toVector3f(), point = e[2].subtract(cam).toVector3f();
			Duel.Kind a = kind(clash.kindA), b = kind(clash.kindB);
			int seed = clash.id * 131;
			if (clash.winner >= 0) {
				finish(p, clash, oa, ob, point, a, b, (float) (clock - clash.endedAt), seed);
				continue;
			}
			float shareA = 0.5f + 0.5f * clash.shown;
			Duel.beam(p, oa, point, a, 0.5f * width(clash.strengthA, shareA), wobble(shareA), 1f, false, surges(clash, 0, clock), seed + 5);
			Duel.beam(p, ob, point, b, 0.5f * width(clash.strengthB, 1f - shareA), wobble(1f - shareA), 1f, false, surges(clash, 1, clock), seed + 9);
			Vector3f axis = way(e[0], e[1]);
			float size = size(clash), shock = 0f;
			for (double[] s : clash.surges) {
				float since = (float) (clock - s[1]) - SURGE_TICKS;
				if (since < 0f) continue;
				shock = Math.max(shock, 1f - since / Duel.RING);
				Duel.ring(p, point, axis, (int) s[0] == 0 ? a : b, size, since, seed + (int) (s[1] % 100));
			}
			Duel.meet(p, point, axis, a, b, size, shock, seed);
		}
	}

	/** How big the point is, in blocks: by how strong the blasts are and how hard they push. */
	private static float size(Clash clash) {
		return 1.15f + 0.35f * (clash.strengthA + clash.strengthB - 2f) + 0.25f * clash.heat;
	}

	private static Vector3f way(Vec3 from, Vec3 to) {
		return to.subtract(from).normalize().toVector3f();
	}

	/** How thick a beam is: by how strong its blast is and by how much of the line it holds. */
	private static float width(float strength, float share) {
		return (0.55f + 0.75f * Mth.clamp(share, 0f, 1f)) * (0.7f + 0.3f * strength + 0.9f * Math.max(0f, strength - 1f));
	}

	/** How much a beam wavers: not at all while it holds half the line or more, more and more as it is driven back. */
	private static float wobble(float share) {
		return 0.9f * Mth.clamp((0.5f - share) * 2f, 0f, 1f);
	}

	/** Where the surges on one side's beam are right now, as shares of the way from the hands to the point. */
	private static float[] surges(Clash clash, int side, double clock) {
		float[] out = new float[clash.surges.size()];
		int n = 0;
		for (double[] s : clash.surges) {
			float f = (float) (clock - s[1]) / SURGE_TICKS;
			if ((int) s[0] == side && f >= 0f && f <= 1f) out[n++] = f;
		}
		return java.util.Arrays.copyOf(out, n);
	}

	/**
	 * The finish, {@code tf} ticks after it was decided: the loser's beam collapses into their hands, the winner's swells
	 * and its head drives from the point through the loser and beyond, then burns out. A draw is only its bursts.
	 */
	private static void finish(Paint p, Clash clash, Vector3f oa, Vector3f ob, Vector3f point, Duel.Kind a, Duel.Kind b, float tf, int seed) {
		if (clash.winner == 0) return;
		float total = finishTicks(), fade = tf < total * 0.4f ? 1f : Mth.clamp(1f - (tf - total * 0.4f) / (total * 0.6f), 0f, 1f);
		boolean aWon = clash.winner == 1;
		Vector3f from = aWon ? oa : ob, loser = aWon ? ob : oa;
		float strength = aWon ? clash.strengthA : clash.strengthB, collapse = Mth.clamp(1f - tf / 3f, 0f, 1f);
		if (collapse > 0f) {
			Duel.beam(p, loser, new Vector3f(point).sub(loser).mul(collapse).add(loser), aWon ? b : a, 0.5f * width(1f, 0.2f) * collapse, 0.9f, collapse, false, new float[0], seed + (aWon ? 9 : 5));
		}
		float reach = Mth.clamp(tf / 5f, 0f, 1f);
		reach = 1f - (1f - reach) * (1f - reach);
		Vector3f head = new Vector3f(loser).sub(from).normalize().mul(12f).add(loser).sub(point).mul(reach).add(point);
		float swell = (1.7f + 1.6f * Math.max(0f, strength - 1f)) * (0.6f + 0.4f * Mth.clamp(tf / 3f, 0f, 1f));
		Duel.beam(p, from, head, aWon ? a : b, 0.5f * width(strength, 1f) * swell * (0.25f + 0.75f * fade), 0f, fade, true,
				new float[] {(tf * 0.22f) % 1f, (tf * 0.22f + 0.5f) % 1f}, seed + (aWon ? 5 : 9));
	}

	// ------------------------------------------------------------------ camera

	/**
	 * For a bender in a clash: a camera off to the side of the line between the two, far enough back to see both ends,
	 * easing in over half a second, swaying a little, looking between the middle and the clash point; it stays for the
	 * finish (looking after the winner's blast) and eases back over the finish's last ticks. Returns {position, look
	 * target} or null.
	 */
	public static Vec3[] camera(float pt, Vec3 normalPos) {
		Clash clash = mine(true);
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
		double time = mc.level.getGameTime() + (double) pt;
		// a slow sway along the line and up and down, so the picture is never quite still
		Vec3 sway = axis.normalize().scale(Math.sin(time * 0.021) * len * 0.07).add(0, Math.sin(time * 0.033) * 0.45, 0);
		Vec3 target = mid.add(side.scale(dist)).add(0, 1.5 + len * 0.08, 0).add(sway);
		float ease = Mth.clamp((float) ((time - clash.since) / 10.0), 0f, 1f);
		Vec3 point = oa.add(axis.scale(0.5 + 0.5 * clash.shown));
		Vec3 look = mid.add(point.subtract(mid).scale(0.45));
		if (clash.winner >= 0) {
			float tf = (float) (time - clash.endedAt);
			float left = finishTicks() - tf;
			ease = Math.min(ease, Mth.clamp(left / 8f, 0f, 1f));
			// watch the blast go through the one who lost
			if (clash.winner > 0) look = look.add((clash.winner == 1 ? ob : oa).subtract(look).scale(0.6 * Mth.clamp(tf / 6f, 0f, 1f)));
		}
		ease = ease * ease * (3 - 2 * ease);
		return new Vec3[] {normalPos.add(target.subtract(normalPos).scale(ease)), look};
	}

	// ------------------------------------------------------------------ HUD

	/**
	 * The meter: each bender's colour from their side of the screen, meeting at the clash point; "mash jump"; who has
	 * the stronger blast; and for the finish, how it went.
	 */
	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Clash clash = mine(true);
		Minecraft mc = Minecraft.getInstance();
		if (clash == null || mc.level == null || mc.player == null) return;
		Entity a = mc.level.getEntity(clash.userA);
		Entity b = mc.level.getEntity(clash.userB);
		if (a == null || b == null) return;
		boolean meA = mc.player.getId() == clash.userA;
		int w = g.guiWidth();
		if (clash.winner >= 0) {
			boolean won = clash.winner == (meA ? 1 : 2);
			String key = clash.winner == 0 ? "gui.avatarbending.clash.draw" : won ? "gui.avatarbending.clash.won" : "gui.avatarbending.clash.lost";
			g.centeredText(mc.font, Component.translatable(key), w / 2, 30, clash.winner == 0 ? Ui.TEXT : won ? Ui.TEXT_GOLD : Ui.TEXT_BAD);
			return;
		}
		// which of the two stands on the left of the screen, seen from the side camera
		double yaw = Math.toRadians(mc.gameRenderer.mainCamera().yRot());
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		boolean aLeft = a.position().subtract(b.position()).dot(right) < 0;
		float f = 0.5f + 0.5f * clash.shown; // share of the line held by a
		float leftShare = aLeft ? f : 1 - f;
		int bw = Math.min(260, w - 40);
		int x = (w - bw) / 2;
		int y = 26;
		int leftColor = color(aLeft ? clash.kindA : clash.kindB);
		int rightColor = color(aLeft ? clash.kindB : clash.kindA);
		int split = x + Math.round(bw * leftShare);
		g.fill(x - 2, y - 2, x + bw + 2, y + 12, 0xC0000000);
		g.fill(x, y, split, y + 10, leftColor);
		g.fill(split, y, x + bw, y + 10, rightColor);
		// the clash point on the meter: it flares with every push
		int flare = 1 + Math.round(2 * Math.min(1f, clash.heat));
		g.fill(split - flare, y - 3, split + flare, y + 13, Ui.alpha(0xFFFFFF, 0.6f + 0.4f * Ui.pulse(300)));
		boolean meLeft = meA == aLeft;
		g.centeredText(mc.font, Component.translatable("gui.avatarbending.clash.you"), meLeft ? x + 16 : x + bw - 16, y + 16, Ui.TEXT_GOLD);
		g.centeredText(mc.font, Component.translatable("gui.avatarbending.clash.mash", mc.options.keyJump.getTranslatedKeyMessage()),
				w / 2, y + 16, Ui.alpha(0xFFFFFF, 0.7f + 0.3f * Ui.pulse(400)));
		float own = meA ? clash.strengthA : clash.strengthB, theirs = meA ? clash.strengthB : clash.strengthA;
		if (Math.abs(own - theirs) > 0.01f) {
			g.centeredText(mc.font, Component.translatable(own > theirs ? "gui.avatarbending.clash.stronger" : "gui.avatarbending.clash.weaker"),
					w / 2, y + 28, own > theirs ? Ui.TEXT_GOOD : Ui.TEXT_BAD);
		}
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
