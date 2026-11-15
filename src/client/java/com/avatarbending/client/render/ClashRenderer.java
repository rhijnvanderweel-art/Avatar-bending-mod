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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.fx.AirClientFx;
import com.avatarbending.client.fx.FireClientFx;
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
 * <li><b>Decision 128</b> rebuilt the drawing from soft shapes ({@link Vfx}): a fire beam is curtains of flame rushing
 * to the point round a white-hot core line, an air beam bands of wind wound round each other; the point is a turning
 * star of light with rings of both colours racing out across the line and sprays of sparks, flame and wind thrown off it
 * every tick; a surge bursts in a ring and a shower where it arrives; the finish blasts the loser with its element's
 * fireball, rings, streaks, embers and smoke.</li>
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

	/** How one element looks in a clash (decision 128): its kind, its white-hot core colour and its glow. */
	private record Look(String kind, int core, int glow) {
		static Look of(String kind) {
			return switch (kind.replace("+", "")) {
				case "air" -> new Look("air", 0xF2FAFF, 0xBFE4FF);
				case "water" -> new Look("water", 0xD8F0FF, 0x2A7CF0);
				case "blue_fire" -> new Look("blue_fire", 0xDCF2FF, 0x2F6CFF);
				default -> new Look("fire", 0xFFF0C8, 0xFF5A10);
			};
		}

		boolean fire() {
			return kind.equals("fire") || kind.equals("blue_fire");
		}

		boolean blue() {
			return kind.equals("blue_fire");
		}
	}

	private static final RandomSource RANDOM = RandomSource.create();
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

	/** Ticks a surge takes from the hands to the clash point. */
	private static final float SURGE_TICKS = 6f;

	/** Where a clash's two ends and its point are this tick (world space), or null if a bender is out of sight. */
	private static Vec3[] ends(Clash clash, ClientLevel level, float pt) {
		Entity a = level.getEntity(clash.userA);
		Entity b = level.getEntity(clash.userB);
		if (a == null || b == null) return null;
		Vec3 oa = hand(a, b, pt), ob = hand(b, a, pt);
		if (oa.distanceToSqr(ob) < 0.25) return null;
		return new Vec3[] {oa, ob, oa.add(ob.subtract(oa).scale(0.5 + 0.5 * clash.shown))};
	}

	/**
	 * Once a tick (decision 128): what is thrown off a clash as sprites. Flames lick off a fire beam and stream to the
	 * point, streaks of wind race down an air beam; at the point sparks and each side's element spray out across the
	 * line and back towards its bender, smoke rises off fire; a surge arriving there bursts in a ring and a shower.
	 */
	private static void emit(Clash clash, ClientLevel level, long now) {
		Vec3[] e = ends(clash, level, 0f);
		if (e == null || clash.winner >= 0) return;
		Vec3 oa = e[0], ob = e[1], point = e[2];
		Vec3 axis = ob.subtract(oa).normalize();
		Look la = Look.of(clash.kindA), lb = Look.of(clash.kindB);
		float shareA = 0.5f + 0.5f * clash.shown;
		for (int side = 0; side < 2; side++) {
			Look look = side == 0 ? la : lb;
			Vec3 from = side == 0 ? oa : ob;
			Vec3 dir = point.subtract(from);
			double len = dir.length();
			if (len < 0.3) continue;
			dir = dir.scale(1 / len);
			float w = width(side == 0 ? clash.strengthA : clash.strengthB, side == 0 ? shareA : 1f - shareA);
			if (look.fire()) {
				int n = Vfx.count(3);
				for (int k = 0; k < n; k++) {
					Vec3 at = from.add(dir.scale(len * RANDOM.nextDouble())).add(rnd(w * 0.3), rnd(w * 0.3), rnd(w * 0.3));
					FireClientFx.fireSprite(look.blue(), at, w * 0.4f, 1.5f, 6 + RANDOM.nextInt(3)).vel(dir.scale(0.35).add(0, 0.03, 0)).drag(0.9f, 0.01f);
				}
				if (RANDOM.nextFloat() < 0.6f) FireClientFx.emberSprite(look.blue(), from.add(dir.scale(len * RANDOM.nextDouble())), dir.scale(0.3).add(rnd(0.1), 0.08, rnd(0.1)), 12);
			} else if (look.kind.equals("air")) {
				int n = Vfx.count(3);
				for (int k = 0; k < n; k++) {
					Vec3 at = from.add(dir.scale(len * RANDOM.nextDouble())).add(rnd(w * 0.5), rnd(w * 0.5), rnd(w * 0.5));
					AirClientFx.streak(at, dir.scale(0.7), 0.04f, 6, 0.75f);
				}
			}
		}
		// the spray at the point: across the line and back towards each side
		Vec3 u = axis.cross(new Vec3(0, 1, 0));
		if (u.lengthSqr() < 1e-6) u = axis.cross(new Vec3(1, 0, 0));
		u = u.normalize();
		Vec3 v = axis.cross(u).normalize();
		int sparks = Vfx.count(6);
		for (int k = 0; k < sparks; k++) {
			int side = k % 2;
			Look look = side == 0 ? la : lb;
			double a = RANDOM.nextDouble() * Math.PI * 2;
			Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).scale(0.35 + 0.35 * RANDOM.nextDouble()).add(axis.scale((side == 0 ? -1 : 1) * (0.1 + 0.2 * RANDOM.nextDouble())));
			Vfx.spawn(Vfx.Kind.SPARK, point, 8 + RANDOM.nextInt(8)).vel(out).size(0.04f, 0.6f).stretch(2f).drag(0.9f, -0.015f)
					.color(look.core, look.glow).fade(0f, 0.4f);
			if (look.fire() && k < 4) FireClientFx.fireSprite(look.blue(), point, 0.3f, 1.8f, 7).vel(out.scale(0.6)).drag(0.85f, 0.01f);
			if (look.kind.equals("air") && k < 4) AirClientFx.streak(point, out.scale(1.1), 0.05f, 6, 0.8f);
		}
		if ((la.fire() || lb.fire()) && RANDOM.nextFloat() < 0.5f) {
			FireClientFx.smokeSprite(la.blue() || lb.blue(), point.add(rnd(0.5), 0.3, rnd(0.5)), 0.6f, 34, 0.35f).vel(rnd(0.03), 0.06, rnd(0.03));
		}
		// a surge arriving: a ring of each pusher's element bursting across the line, and a shower of sparks
		for (double[] s : clash.surges) {
			if ((int) (now - s[1]) != (int) SURGE_TICKS) continue;
			Look look = (int) s[0] == 0 ? la : lb;
			Vfx.spawn(Vfx.Kind.RING_LIGHT, point, 9).normal(axis).size(0.5f, 7f).color(look.glow, look.glow).alpha(0.9f).fade(0f, 0.3f);
			Vfx.spawn(Vfx.Kind.FLARE, point, 5).size(1.6f, 1.5f).color(look.core, look.core).alpha(1f).fade(0f, 0.2f);
			int n = Vfx.count(10);
			for (int k = 0; k < n; k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).scale(0.5 + 0.4 * RANDOM.nextDouble());
				Vfx.spawn(Vfx.Kind.SPARK, point, 10 + RANDOM.nextInt(6)).vel(out).size(0.05f, 0.6f).stretch(2.2f).drag(0.9f, -0.01f)
						.color(look.core, look.glow).fade(0f, 0.4f);
			}
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector c, Vec3 cam, float pt, ClientLevel level) {
		float t = (float) ((level.getGameTime() % 24000L) + (double) pt);
		double clock = level.getGameTime() + (double) pt;
		for (Clash clash : CLASHES.values()) {
			Vec3[] e = ends(clash, level, pt);
			if (e == null) continue;
			Vec3 oa = e[0].subtract(cam), ob = e[1].subtract(cam), point = e[2].subtract(cam);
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
	 * One beam from {@code from} to {@code to} (camera-relative), {@code width} blocks thick (decision 128): its body (a
	 * torrent of flame curtains rushing to the point for fire, streaming bands of wind wound round each other for air,
	 * the water sheath for water), a white-hot core line, a wide soft light, a flare at the hands and the surges running
	 * down it as bursts of light; it wavers by {@code wobble} blocks between its ends.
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
		int n = Mth.clamp((int) (len / 1.0), 4, 56);
		Vec3[] path = new Vec3[n + 1];
		for (int i = 0; i <= n; i++) {
			double s = i / (double) n;
			// the wavering is pinned at both ends and runs along the beam
			double pin = Math.sin(Math.PI * s);
			double wa = wobble * pin * Math.sin(s * 7.0 - t * 0.9), wb = wobble * 0.6 * pin * Math.sin(s * 4.6 + t * 0.7 + 1.3);
			path[i] = from.add(d.scale(s)).add(s1.scale(wa)).add(s2.scale(wb));
		}
		float seg = (float) (len / n);
		float flow = t * 0.3f;
		float flicker = 0.9f + 0.1f * Mth.sin(t * 1.9f);
		if (look.fire()) {
			Vfx.Quads body = new Vfx.Quads();
			for (int i = 0; i < n; i++) {
				float v0 = i * seg * 0.35f - flow, v1 = (i + 1) * seg * 0.35f - flow;
				body.strip(path[i], path[i + 1], width * 0.62f, width * 0.62f, 0f, 1f, v0, v1, Vfx.matter(0xFFFFFF, 0.95f * bright), Vfx.matter(0xFFFFFF, 0.95f * bright));
				body.strip(path[i], path[i + 1], width * 0.42f, width * 0.42f, 0f, 1f, v0 * 1.3f + 0.5f, v1 * 1.3f + 0.5f, Vfx.matter(0xFFFFFF, 0.9f * bright),
						Vfx.matter(0xFFFFFF, 0.9f * bright));
			}
			body.submit(c, pose, look.blue() ? Vfx.FIRE_BAND_BLUE : Vfx.FIRE_BAND, 2);
		} else if (look.kind.equals("air")) {
			Vfx.Quads body = new Vfx.Quads();
			float[] widths = new float[n + 1];
			int[] colors = new int[n + 1];
			java.util.Arrays.fill(widths, width * 0.7f);
			java.util.Arrays.fill(colors, Vfx.matter(0xFFFFFF, 0.8f * bright));
			body.ribbon(path, widths, colors, -flow * 1.4f, 0.35f);
			for (int w = 0; w < 3; w++) {
				Vec3[] helix = new Vec3[n + 1];
				for (int i = 0; i <= n; i++) {
					double a = w * Math.PI * 2 / 3 + i * seg * 1.3 - t * 0.5;
					helix[i] = path[i].add(s1.scale(Math.cos(a) * width * 0.55)).add(s2.scale(Math.sin(a) * width * 0.55));
				}
				java.util.Arrays.fill(widths, width * 0.22f);
				java.util.Arrays.fill(colors, Vfx.matter(0xFFFFFF, 0.6f * bright));
				body.ribbon(helix, widths, colors, -flow * 1.8f + w * 0.3f, 0.45f);
			}
			body.submit(c, pose, Vfx.WIND_BAND, 2);
		} else {
			// water keeps its own look: the water texture rushing towards the point
			c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WaterModels.WATER), (p, buffer) -> {
				for (int i = 0; i < n; i++) {
					FireBowVisuals.ribbon(p, buffer, path[i], path[i + 1], width, 0f, 1f, seg * 0.3f, i * seg * 0.3f - flow, 0xD8F0FF, (int) (225 * bright), false);
				}
			});
		}
		// light: the white-hot core line and the wide glow round it (the soft round texture's middle row runs across them)
		Vfx.Quads light = new Vfx.Quads();
		int core = Vfx.light(look.core, 0.95f * bright * flicker), glow = Vfx.light(look.glow, 0.38f * bright);
		for (int i = 0; i < n; i++) {
			light.strip(path[i], path[i + 1], width * 0.3f, width * 0.3f, 0f, 1f, 0.5f, 0.5f, core, core);
			light.strip(path[i], path[i + 1], width * 1.7f, width * 1.7f, 0f, 1f, 0.5f, 0.5f, glow, glow);
		}
		light.billboard((float) from.x, (float) from.y, (float) from.z, width * 1.5f, width * 1.5f, 0f, Vfx.light(look.core, 0.6f * bright));
		for (float f : surges) {
			Vec3 at = path[Math.min(n, (int) (f * n))];
			light.billboard((float) at.x, (float) at.y, (float) at.z, width * (1.6f + f), width * (1.6f + f), 0f, Vfx.light(look.core, 0.9f * bright));
		}
		light.submit(c, pose, Vfx.GLOW, 3);
		if (surges.length > 0) {
			Vfx.Quads flares = new Vfx.Quads();
			for (float f : surges) {
				Vec3 at = path[Math.min(n, (int) (f * n))];
				flares.billboard((float) at.x, (float) at.y, (float) at.z, width * 2.4f, width * 2.4f, t * 0.1f, Vfx.light(look.core, 0.7f * bright));
			}
			flares.submit(c, pose, Vfx.FLARE, 3);
		}
	}

	/**
	 * Where the beams meet ({@code at}; {@code axis} points from a's side to b's), {@code size} its radius in blocks
	 * (decision 128): a turning star of light round a white-hot heart, each side's colour on its own side, a disc of
	 * light across the line, shock rings of both colours racing out across it one after another, and arcs crackling
	 * round it (the sprays are sprites thrown every tick, see {@link #emit}).
	 */
	private static void point(PoseStack pose, SubmitNodeCollector c, int id, Vec3 at, Vec3 axis, Look la, Look lb, float t, float size) {
		float pulse = 1f + 0.12f * Mth.sin(t * 1.7f) + 0.06f * Mth.sin(t * 4.3f);
		float r = size * pulse;
		Vec3 u = axis.cross(new Vec3(0, 1, 0));
		if (u.lengthSqr() < 1e-6) u = axis.cross(new Vec3(1, 0, 0));
		u = u.normalize();
		Vec3 v = axis.cross(u).normalize();
		float x = (float) at.x, y = (float) at.y, z = (float) at.z;
		float nx = (float) axis.x, ny = (float) axis.y, nz = (float) axis.z;
		Vfx.Quads light = new Vfx.Quads();
		light.billboard(x, y, z, r * 0.95f, r * 0.95f, 0f, Vfx.light(0xFFFFFF, 1f));
		light.billboard(x, y, z, r * 1.9f, r * 1.9f, 0f, Vfx.light(0xFFFFFF, 0.5f));
		Vec3 pa = at.subtract(axis.scale(r * 0.55)), pb = at.add(axis.scale(r * 0.55));
		light.billboard((float) pa.x, (float) pa.y, (float) pa.z, r * 2.1f, r * 2.1f, 0f, Vfx.light(la.glow, 0.7f));
		light.billboard((float) pb.x, (float) pb.y, (float) pb.z, r * 2.1f, r * 2.1f, 0f, Vfx.light(lb.glow, 0.7f));
		light.flat(x, y, z, nx, ny, nz, r * 3.4f, 0f, Vfx.light(0xFFFFFF, 0.42f));
		light.submit(c, pose, Vfx.GLOW, 3);
		Vfx.Quads star = new Vfx.Quads();
		star.billboard(x, y, z, r * 2.6f, r * 2.6f, t * 0.035f, Vfx.light(0xFFFFFF, 0.85f));
		star.billboard(x, y, z, r * 1.8f, r * 1.8f, -t * 0.05f + 0.6f, Vfx.light(0xFFF4E0, 0.5f));
		star.submit(c, pose, Vfx.FLARE, 3);
		Vfx.Quads rings = new Vfx.Quads();
		for (int k = 0; k < 4; k++) {
			float f = (t * 0.07f + k / 4f) % 1f;
			Look look = k % 2 == 0 ? la : lb;
			float alpha = (1f - f) * (1f - f);
			Vec3 off = axis.scale((k % 2 == 0 ? -0.2f : 0.2f) * r);
			rings.flat((float) (x + off.x), (float) (y + off.y), (float) (z + off.z), nx, ny, nz, r * (0.8f + 4.2f * f), t * 0.02f + k,
					Vfx.light(look.glow, 0.95f * alpha));
		}
		rings.submit(c, pose, Vfx.RING, 3);
		// arcs crackling round it, re-drawn every other tick
		int flick = (int) (t / 2f);
		int arcColor = la.fire() || lb.fire() ? 0xFFE8B0 : 0xC8E8FF;
		for (int k = 0; k < 3; k++) {
			float a1 = hash(id * 7 + k, flick) * (float) (Math.PI * 2), a2 = (hash(id * 13 + k, flick + 5) - 0.5f) * 1.6f;
			Vec3 out = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1))).add(axis.scale(a2)).normalize().scale(r * (1.6 + 1.4 * hash(k, flick + 9)));
			FireVisualsRenderer.drawBolt(pose, c, at, at.add(out), id * 31 + flick * 7919 + k, arcColor, 0.85f, t, 1);
		}
	}

	/**
	 * The finish, {@code tf} ticks after it was decided: the loser's beam collapses, the winner's swells and its head
	 * drives from the clash point through the loser and beyond, then burns out, with a blast where the loser stood; a
	 * draw bursts where the point stood.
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
				blast(point.add(cam), ob.subtract(oa).normalize(), la, 1.3f);
				blast(point.add(cam), ob.subtract(oa).normalize(), lb, 1.3f);
			}
			Vfx.Quads light = new Vfx.Quads();
			float x = (float) point.x, y = (float) point.y, z = (float) point.z;
			light.billboard(x, y, z, r, r, 0f, Vfx.light(0xFFFFFF, fade));
			light.billboard(x, y, z, r * 1.8f, r * 1.8f, 0f, Vfx.light(la.glow, 0.6f * fade));
			light.billboard(x, y, z, r * 1.8f, r * 1.8f, 0f, Vfx.light(lb.glow, 0.6f * fade));
			light.submit(c, pose, Vfx.GLOW, 3);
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
			Vfx.Quads light = new Vfx.Quads();
			light.billboard((float) loser.x, (float) loser.y, (float) loser.z, r, r, 0f, Vfx.light(0xFFFFFF, 0.9f * fade));
			light.billboard((float) loser.x, (float) loser.y, (float) loser.z, r * 1.9f, r * 1.9f, 0f, Vfx.light(win.glow, 0.7f * fade));
			light.submit(c, pose, Vfx.GLOW, 3);
		}
		if (!clash.burst && tf >= 2f) {
			clash.burst = true;
			blast(loser.add(cam), dir, win, 0.8f + 0.2f * strength);
		}
	}

	/**
	 * The blast of an element breaking over a point (world space) along {@code dir}: a flash and rings, then fire's
	 * fireball, ring of fire, embers and smoke; wind's rings, streaks and dust; water's ring.
	 */
	private static void blast(Vec3 at, Vec3 dir, Look look, float k) {
		Vfx.spawn(Vfx.Kind.FLARE, at, 7).size(3f * k, 1.6f).color(look.core, look.core).alpha(1f).fade(0f, 0.2f);
		Vfx.spawn(Vfx.Kind.RING_LIGHT, at, 12).normal(dir).size(0.8f, 9f * k).color(look.glow, look.glow).alpha(0.9f).fade(0f, 0.3f);
		switch (look.kind) {
			case "fire", "blue_fire" -> {
				FireVisualsRenderer.fireball(at, 4.5f * k, 26f, look.blue());
				FireVisualsRenderer.fireShockwave(at.add(0, -1, 0), 10f, 18f, look.blue());
				int n = Vfx.count(30);
				for (int i = 0; i < n; i++) {
					Vec3 out = new Vec3(rnd(1), Math.abs(rnd(1)) + 0.2, rnd(1)).normalize();
					FireClientFx.emberSprite(look.blue(), at, out.scale(0.4 + 0.4 * RANDOM.nextDouble()).add(dir.scale(0.3)), 20 + RANDOM.nextInt(16)).drag(0.95f, -0.03f);
					if (i % 3 == 0) FireClientFx.smokeSprite(look.blue(), at.add(out.scale(2)), 1.4f, 50 + RANDOM.nextInt(20), 0.45f).vel(out.scale(0.05).add(0, 0.05, 0));
				}
			}
			case "water" -> BenderVisualsRenderer.shockwave(at.add(0, -1, 0), 11f, 16f);
			default -> {
				AirClientFx.ring(at.add(0, -1, 0), new Vec3(0, 1, 0), 1f, 12f * k, 16, 0.85f);
				int n = Vfx.count(24);
				for (int i = 0; i < n; i++) {
					Vec3 out = new Vec3(rnd(1), rnd(0.5), rnd(1));
					if (out.lengthSqr() < 1e-3) continue;
					out = out.normalize();
					AirClientFx.streak(at, out.scale(0.9 + 0.5 * RANDOM.nextDouble()).add(dir.scale(0.4)), 0.07f, 10 + RANDOM.nextInt(5), 0.85f);
					if (i % 3 == 0) AirClientFx.wisp(at.add(out.scale(1.5)), 1.1f, 18, 0.5f).vel(out.scale(0.2));
				}
				EarthVisualsRenderer.dustRing(at.add(0, -1.2, 0), 9f, 34f);
			}
		}
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	/** A repeatable 0..1 number from two integers (the spray and the arcs re-shape themselves from it). */
	private static float hash(int a, int b) {
		int h = a * 374761393 + b * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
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
