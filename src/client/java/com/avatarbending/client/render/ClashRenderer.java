package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/**
 * Beam clashes on the client (decisions 115, 125). Everyone near a clash sees both beams running from their benders'
 * hands to the clash point, drawn live from the meter the server sends, and the two benders themselves get a side view
 * of the whole clash (CameraMixin), the meter across the top of the screen, and every press of the jump key is sent to
 * the server.
 *
 * <p>Decision 125 redrew all of it (it was rows of fire balls):
 * <ul>
 * <li><b>The beams</b> are streams: a sheath of the element's own texture rushing towards the clash point, a hot core,
 * a wide soft glow and wisps twisting round it (rings of wind for air). A beam is as thick as its blast is strong and
 * as the share of the line it holds, so the side that is winning swells while the other thins; the losing beam also
 * wavers, bending under the strain. Every push that moves the point sends a surge of light down the pusher's beam.</li>
 * <li><b>The clash point</b> is where both splash: a white-hot core, each element's glow on its own side, a flat disc
 * of light across the line, shock rings of both elements racing out across it, a crown of spray thrown back towards
 * each bender, and arcs crackling round it. It flares with every surge that arrives.</li>
 * <li><b>The finish</b>: when it is decided the clash stays on screen ({@code finishTicks}). The loser's beam
 * collapses, the winner's swells (more the stronger its blast) and its head drives from the clash point through the
 * loser and on, with a burst where they stood; a draw bursts in the middle. The side view sways gently, leans towards
 * the clash point, and stays to watch the finish.</li>
 * </ul>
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
		/** Surges of light running down a beam after a push: {side (0 = a, 1 = b), game time it left the hands}. */
		final List<double[]> surges = new ArrayList<>();
		/** How hard the clash point flares (a push adds to it, it cools by itself). */
		float heat;
		/** -1 while it lasts; once decided 0 (a draw), 1 (a won) or 2 (b won). */
		int winner = -1;
		long endedAt;
		boolean burst;
	}

	/** How one element's beam looks: its texture, where on it the sheath and the core lie, and its colours. */
	private record Look(String kind, Identifier tex, float u0, float u1, float core0, float core1, int sheath, int sheathAlpha, int core, int glow) {
		static Look of(String kind) {
			return switch (kind.replace("+", "")) {
				case "air" -> new Look("air", WindModels.WIND_TEXTURE, 0f, 1f, 0.3f, 0.7f, 0xFFFFFF, 150, 0x9FB4BC, 0x8FA6B0);
				case "water" -> new Look("water", WaterModels.WATER, 0f, 1f, 0.3f, 0.7f, 0xD8F0FF, 225, 0x7FC0FF, 0x2A7CF0);
				case "blue_fire" -> new Look("blue_fire", FireBowVisuals.FLAME_BLUE, 0.5f, 1f, 0.05f, 0.45f, 0xFFFFFF, 215, 0xD8EEFF, 0x2F6CFF);
				default -> new Look("fire", FireBowVisuals.FLAME, 0.5f, 1f, 0.05f, 0.45f, 0xFFFFFF, 215, 0xFFF2D0, 0xFF5A10);
			};
		}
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
		if (Math.abs(moved) > 0.004f && c.surges.size() < 8) {
			c.surges.add(new double[] {moved > 0 ? 0 : 1, now()});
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

	/** The clash the local player is in (or, with {@code finishing}, was in and is watching the end of), or null. */
	/** True while the local player is in a beam clash that is still being fought (their jump key pushes the beam). */
	public static boolean inClash() {
		return mine(false) != null;
	}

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
			c.surges.removeIf(s -> now - s[1] > SURGE_TICKS + 2);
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

	/** Ticks a surge takes from the hands to the clash point. */
	private static final float SURGE_TICKS = 6f;

	static void render(PoseStack pose, SubmitNodeCollector c, Vec3 cam, float pt, ClientLevel level) {
		float t = (float) ((level.getGameTime() % 24000L) + (double) pt);
		double clock = level.getGameTime() + (double) pt;
		for (Clash clash : CLASHES.values()) {
			Entity a = level.getEntity(clash.userA);
			Entity b = level.getEntity(clash.userB);
			if (a == null || b == null) continue;
			Vec3 oa = hand(a, b, pt).subtract(cam);
			Vec3 ob = hand(b, a, pt).subtract(cam);
			if (oa.distanceToSqr(ob) < 0.25) continue;
			Vec3 point = oa.add(ob.subtract(oa).scale(0.5 + 0.5 * clash.shown));
			Look la = Look.of(clash.kindA), lb = Look.of(clash.kindB);
			if (clash.winner >= 0) {
				finish(pose, c, clash, oa, ob, point, la, lb, t, (float) (clock - clash.endedAt), cam);
				continue;
			}
			float shareA = 0.5f + 0.5f * clash.shown;
			beam(pose, c, oa, point, la, width(clash.strengthA, shareA), wobble(shareA), t, 1f, surges(clash, 0, clock));
			beam(pose, c, ob, point, lb, width(clash.strengthB, 1f - shareA), wobble(1f - shareA), t + 37f, 1f, surges(clash, 1, clock));
			float arrived = 0f;
			for (double[] s : clash.surges) arrived = Math.max(arrived, 1f - Math.abs((float) (clock - s[1]) - SURGE_TICKS) / 2f);
			point(pose, c, clash.id, point, ob.subtract(oa).normalize(), la, lb, t,
					1.5f + 0.6f * (clash.strengthA + clash.strengthB - 2f) + 0.5f * clash.heat + 0.5f * Math.max(0f, arrived));
		}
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
	 * One beam from {@code from} to {@code to} (camera-relative), {@code width} blocks thick: sheath, core, glow, wisps
	 * and the surges running down it; it wavers by {@code wobble} blocks between its ends.
	 */
	private static void beam(PoseStack pose, SubmitNodeCollector c, Vec3 from, Vec3 to, Look look, float width, float wobble, float t, float bright,
			float[] surges) {
		Vec3 d = to.subtract(from);
		double len = d.length();
		if (len < 0.2 || width < 0.02f) return;
		Vec3 dir = d.scale(1 / len);
		Vec3 s1 = dir.cross(new Vec3(0, 1, 0));
		if (s1.lengthSqr() < 1e-6) s1 = dir.cross(new Vec3(1, 0, 0));
		s1 = s1.normalize();
		Vec3 s2 = dir.cross(s1).normalize();
		int n = Mth.clamp((int) (len / 1.2), 4, 48);
		Vec3[] path = new Vec3[n + 1];
		for (int i = 0; i <= n; i++) {
			double s = i / (double) n;
			// the wavering is pinned at both ends and runs along the beam
			double pin = Math.sin(Math.PI * s);
			double wa = wobble * pin * Math.sin(s * 7.0 - t * 0.9), wb = wobble * 0.6 * pin * Math.sin(s * 4.6 + t * 0.7 + 1.3);
			path[i] = from.add(d.scale(s)).add(s1.scale(wa)).add(s2.scale(wb));
		}
		float seg = (float) (len / n);
		float flow = t * 0.24f;
		float flicker = 0.9f + 0.1f * Mth.sin(t * 1.9f);
		// the sheath: the element's own texture rushing towards the point
		c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(look.tex), (p, buffer) -> {
			for (int i = 0; i < n; i++) {
				FireBowVisuals.ribbon(p, buffer, path[i], path[i + 1], width, look.u0, look.u1, seg * 0.3f, i * seg * 0.3f - flow, look.sheath,
						(int) (look.sheathAlpha * bright), false);
			}
		});
		// the core, the same again added on top as glow, and two wisps twisting round the line
		c.order(2).submitCustomGeometry(pose, RenderTypes.eyes(look.tex), (p, buffer) -> {
			for (int i = 0; i < n; i++) {
				FireBowVisuals.ribbon(p, buffer, path[i], path[i + 1], width * 0.42f, look.core0, look.core1, seg * 0.2f, i * seg * 0.2f - flow * 1.7f,
						FireModels.scale(look.core, 0.8f * bright * flicker), 255, false);
				FireBowVisuals.ribbon(p, buffer, path[i], path[i + 1], width * 1.2f, look.u0, look.u1, seg * 0.3f, i * seg * 0.3f - flow,
						FireModels.scale(look.glow, 0.45f * bright), 255, false);
			}
			for (int w = 0; w < 2; w++) {
				FireBowVisuals.helix(p, buffer, from, to, Vec3.ZERO, width * 0.62f, -t * 0.45f + w * (float) Math.PI, width * 0.4f,
						FireModels.scale(look.glow, 0.55f * bright));
			}
		});
		// a wide soft glow along it, a flare at the hands, and the surges
		c.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
			for (int i = 0; i < n; i++) {
				FireBowVisuals.ribbon(p, buffer, path[i], path[i + 1], width * 3.2f, 0f, 1f, 1f, 0f, FireModels.scale(look.glow, 0.3f * bright), 255, true);
			}
			SoftGlow.blob(p, buffer, (float) from.x, (float) from.y, (float) from.z, width * 1.3f, FireModels.scale(look.core, 0.5f * bright));
			for (float f : surges) {
				Vec3 at = path[Math.min(n, (int) (f * n))];
				SoftGlow.blob(p, buffer, (float) at.x, (float) at.y, (float) at.z, width * (1.5f + f), FireModels.scale(look.core, 0.85f * bright));
			}
		});
		if (look.kind.equals("air")) {
			// wind has little to show by itself: rings of it racing down the stream
			double spacing = 2.4;
			for (double s = (t * 0.7) % spacing; s < len; s += spacing) {
				Vec3 at = path[Math.min(n, (int) (s / len * n))];
				pose.pushPose();
				pose.translate(at.x, at.y, at.z);
				pose.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(0f, 1f, 0f, (float) dir.x, (float) dir.y, (float) dir.z)));
				WindModels.rotate(pose, com.mojang.math.Axis.YP.rotationDegrees((t * 24f + (float) s * 40f) % 360f));
				float r = width * 2.1f;
				pose.scale(r, r * 0.9f, r);
				WindModels.submit(c, WindModels.ring(), state(t + (float) s), pose, (int) (200 * bright) << 24 | 0xFFFFFF);
				pose.popPose();
			}
		}
	}

	/**
	 * Where the beams meet ({@code at}; {@code axis} points from a's side to b's): the core, each side's glow, the disc of
	 * light and the shock rings across the line, the spray thrown back and the arcs. {@code size} is its radius in blocks.
	 */
	private static void point(PoseStack pose, SubmitNodeCollector c, int id, Vec3 at, Vec3 axis, Look la, Look lb, float t, float size) {
		float pulse = 1f + 0.12f * Mth.sin(t * 1.7f) + 0.06f * Mth.sin(t * 4.3f);
		float r = size * pulse;
		Vec3 u = axis.cross(new Vec3(0, 1, 0));
		if (u.lengthSqr() < 1e-6) u = axis.cross(new Vec3(1, 0, 0));
		u = u.normalize();
		Vec3 v = axis.cross(u).normalize();
		Vec3 uu = u, vv = v;
		// the spray: a crown of each element thrown out across the line and back towards its own bender
		int rays = 14;
		for (int side = 0; side < 2; side++) {
			Look look = side == 0 ? la : lb;
			double back = side == 0 ? -1 : 1;
			int sd = side;
			c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(look.tex), (p, buffer) -> spray(p, buffer, at, axis, uu, vv, look, t, r,
					rays, sd, back, false));
			c.order(2).submitCustomGeometry(pose, RenderTypes.eyes(look.tex), (p, buffer) -> spray(p, buffer, at, axis, uu, vv, look, t, r, rays, sd, back, true));
		}
		// light: a white-hot heart, each side's colour on its own side
		c.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
			SoftGlow.blob(p, buffer, (float) at.x, (float) at.y, (float) at.z, r * 0.9f, 0xFFFFFF);
			SoftGlow.blob(p, buffer, (float) at.x, (float) at.y, (float) at.z, r * 1.7f, FireModels.scale(0xFFFFFF, 0.45f));
			Vec3 pa = at.subtract(axis.scale(r * 0.5)), pb = at.add(axis.scale(r * 0.5));
			SoftGlow.blob(p, buffer, (float) pa.x, (float) pa.y, (float) pa.z, r * 1.9f, FireModels.scale(la.glow, 0.7f));
			SoftGlow.blob(p, buffer, (float) pb.x, (float) pb.y, (float) pb.z, r * 1.9f, FireModels.scale(lb.glow, 0.7f));
		});
		// across the line: the disc of light and the shock rings racing out, alternately of either element
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		pose.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(0f, 1f, 0f, (float) axis.x, (float) axis.y, (float) axis.z)));
		c.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> SoftGlow.ellipsoid(p, buffer, 0f, 0f, 0f, r * 3.2f, r * 0.3f, r * 3.2f,
				FireModels.scale(0xFFFFFF, 0.5f)));
		for (int k = 0; k < 4; k++) {
			float f = (t * 0.07f + k / 4f) % 1f;
			Look look = k % 2 == 0 ? la : lb;
			float ring = r * (0.9f + 4.2f * f) / 0.5f;
			int alpha = (int) (230 * (1f - f) * (1f - f));
			pose.pushPose();
			pose.translate(0f, (k % 2 == 0 ? -0.25f : 0.25f) * r, 0f);
			WindModels.rotate(pose, com.mojang.math.Axis.YP.rotationDegrees(t * (k % 2 == 0 ? 9f : -7f) + k * 50f));
			pose.scale(ring, 1.2f + 2.2f * (1f - f), ring);
			ringOf(c, look, state(t + k * 13f), pose, alpha);
			pose.popPose();
		}
		pose.popPose();
		// arcs crackling round it, re-drawn every other tick
		int flick = (int) (t / 2f);
		int arcColor = la.kind.contains("fire") || lb.kind.contains("fire") ? 0xFFE8B0 : 0xC8E8FF;
		for (int k = 0; k < 3; k++) {
			float a1 = hash(id * 7 + k, flick) * (float) (Math.PI * 2), a2 = (hash(id * 13 + k, flick + 5) - 0.5f) * 1.6f;
			Vec3 out = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1))).add(axis.scale(a2)).normalize().scale(r * (1.6 + 1.4 * hash(k, flick + 9)));
			FireVisualsRenderer.drawBolt(pose, c, at, at.add(out), id * 31 + flick * 7919 + k, arcColor, 0.85f, t, 1);
		}
	}

	/** One side's share of the spray round the clash point: every other ray, leaning back towards that side. */
	private static void spray(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 at, Vec3 axis, Vec3 u, Vec3 v, Look look, float t,
			float r, int rays, int side, double back, boolean glow) {
		int flick = (int) (t / 2f);
		for (int j = side; j < rays; j += 2) {
			double a = j * Math.PI * 2 / rays + t * 0.04 + (hash(j, flick) - 0.5) * 0.5;
			Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).add(axis.scale(back * (0.35 + 0.45 * hash(j + 31, flick)))).normalize();
			float length = r * (1.5f + 2.2f * hash(j + 77, flick));
			Vec3 tip = at.add(out.scale(length));
			if (glow) FireBowVisuals.ribbon(p, buffer, at, tip, r * 0.5f, look.u0, look.u1, 0.45f, t * 0.2f + j, FireModels.scale(look.glow, 0.5f), 255, false);
			else FireBowVisuals.ribbon(p, buffer, at, tip, r * 0.42f, look.u0, look.u1, 0.45f, t * 0.2f + j, look.sheath, look.sheathAlpha, false);
		}
	}

	/** A ring in an element's look, in the pose's space (flat in its xz plane). */
	private static void ringOf(SubmitNodeCollector c, Look look, EntityRenderState st, PoseStack pose, int alpha) {
		int argb = Mth.clamp(alpha, 0, 255) << 24 | 0xFFFFFF;
		switch (look.kind) {
			case "air" -> WindModels.submit(c, WindModels.ring(), st, pose, argb);
			case "water" -> WaterModels.water(c, WindModels.ring(), st, pose, WindModels.FULL_BRIGHT, argb);
			default -> {
				boolean blue = look.kind.equals("blue_fire");
				FireModels.fire(c, WindModels.ring(), st, pose, blue, argb);
				FireModels.glow(c, WindModels.ring(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(blue), 0.5f * alpha / 255f);
			}
		}
	}

	/**
	 * The finish, {@code tf} ticks after it was decided: the loser's beam collapses, the winner's swells and its head
	 * drives from the clash point through the loser and beyond, then burns out; a draw bursts where the point stood.
	 */
	private static void finish(PoseStack pose, SubmitNodeCollector c, Clash clash, Vec3 oa, Vec3 ob, Vec3 point, Look la, Look lb, float t, float tf,
			Vec3 cam) {
		float total = finishTicks();
		float fade = tf < total * 0.4f ? 1f : Mth.clamp(1f - (tf - total * 0.4f) / (total * 0.6f), 0f, 1f);
		if (clash.winner == 0) {
			float grow = Mth.clamp(tf / 6f, 0f, 1f);
			float r = 2f + 5f * grow;
			if (!clash.burst) {
				clash.burst = true;
				BenderVisualsRenderer.shockwave(point.add(cam), 12f, 18f);
			}
			c.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
				SoftGlow.blob(p, buffer, (float) point.x, (float) point.y, (float) point.z, r, FireModels.scale(0xFFFFFF, fade));
				SoftGlow.blob(p, buffer, (float) point.x, (float) point.y, (float) point.z, r * 1.8f, FireModels.scale(la.glow, 0.6f * fade));
				SoftGlow.blob(p, buffer, (float) point.x, (float) point.y, (float) point.z, r * 1.8f, FireModels.scale(lb.glow, 0.6f * fade));
			});
			return;
		}
		boolean aWon = clash.winner == 1;
		Vec3 from = aWon ? oa : ob, loser = aWon ? ob : oa;
		Look win = aWon ? la : lb, lose = aWon ? lb : la;
		float strength = aWon ? clash.strengthA : clash.strengthB;
		Vec3 dir = loser.subtract(from).normalize();
		Vec3 far = loser.add(dir.scale(12));
		// the loser's beam is driven back into their hands
		float collapse = Mth.clamp(1f - tf / 3f, 0f, 1f);
		if (collapse > 0f) beam(pose, c, loser, loser.add(point.subtract(loser).scale(collapse)), lose, width(1f, 0.2f) * collapse, 0.9f, t + 37f, collapse, new float[0]);
		// the winner's blast: its head goes from the clash point to far beyond the loser in a few ticks
		float reach = Mth.clamp(tf / 5f, 0f, 1f);
		reach = 1f - (1f - reach) * (1f - reach);
		Vec3 head = point.add(far.subtract(point).scale(reach));
		float swell = (1.7f + 1.6f * Math.max(0f, strength - 1f)) * (0.6f + 0.4f * Mth.clamp(tf / 3f, 0f, 1f));
		float w = width(strength, 1f) * swell * (0.25f + 0.75f * fade);
		float[] rush = {(tf * 0.22f) % 1f, (tf * 0.22f + 0.33f) % 1f, (tf * 0.22f + 0.66f) % 1f};
		beam(pose, c, from, head, win, w, 0f, t, fade, rush);
		// where the loser stood: the blast breaking over them
		float hit = Mth.clamp((tf - 2f) / 4f, 0f, 1f);
		if (hit > 0f) {
			float r = (3f + 3.5f * hit) * (0.8f + 0.2f * strength);
			c.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
				SoftGlow.blob(p, buffer, (float) loser.x, (float) loser.y, (float) loser.z, r, FireModels.scale(0xFFFFFF, 0.9f * fade));
				SoftGlow.blob(p, buffer, (float) loser.x, (float) loser.y, (float) loser.z, r * 1.9f, FireModels.scale(win.glow, 0.7f * fade));
			});
		}
		if (!clash.burst && tf >= 2f) {
			clash.burst = true;
			Vec3 at = loser.add(cam);
			switch (win.kind) {
				case "fire", "blue_fire" -> {
					FireVisualsRenderer.fireball(at, 4.5f * (0.8f + 0.2f * strength), 26f, win.kind.equals("blue_fire"));
					FireVisualsRenderer.fireShockwave(at.add(0, -1, 0), 10f, 18f, win.kind.equals("blue_fire"));
				}
				case "water" -> BenderVisualsRenderer.shockwave(at.add(0, -1, 0), 11f, 16f);
				default -> {
					BenderVisualsRenderer.shockwave(at.add(0, -1, 0), 12f, 14f);
					EarthVisualsRenderer.dustRing(at.add(0, -1.2, 0), 9f, 34f);
				}
			}
		}
	}

	/** A repeatable 0..1 number from two integers (the spray and the arcs re-shape themselves from it). */
	private static float hash(int a, int b) {
		int h = a * 374761393 + b * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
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
