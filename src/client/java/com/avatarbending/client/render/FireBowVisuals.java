package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.fire.FireBow;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.fire.Bow;
import com.avatarbending.client.look.game.Looks;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Fire Bow in the hands (decision 121): every client follows each bender's bow from their public visual flag (the phase:
 * forming, an arrow on the string, drawing, reloading) and times the phase itself, so the bow grows out of the hand, the
 * string comes back with the drawing hand and snaps forward after the shot, and a new arrow forms in the right palm, for
 * everyone alike. The bow and the arrow themselves are drawn by the looks ({@link Bow}, decision 139); so is the shot
 * ({@code FireLooks}).
 */
public final class FireBowVisuals {
	public static final String ID = "fire.fire_bow";
	static final Identifier FLAME = AvatarBending.id("textures/entity/fire/bow_flame.png");
	static final Identifier FLAME_BLUE = AvatarBending.id("textures/entity/fire/bow_flame_blue.png");
	/** Where the string meets the tips in bow space, behind the grip, and how long an arrow is. */
	static final float TIP_Z = Bow.TIP_Z, ARROW_LENGTH = Bow.ARROW;
	/** Ticks the draw animation takes to bring the string fully back (fire/fire_bow_draw). */
	private static final float PULL_TICKS = 8f;

	/** The bow of one bender this frame: phase (the visual flag), ticks in it, the phase before, blue fire, age. */
	public record Sample(int phase, float since, int previous, boolean blue, float age) {
	}

	/** Carried on the render state from extraction to the layer. */
	public static final RenderStateDataKey<Sample> SAMPLE = RenderStateDataKey.create(() -> "avatarbending:fire_bow");

	private record Track(int phase, long since, int previous) {
	}

	private static final Map<Integer, Track> TRACKS = new HashMap<>();

	private FireBowVisuals() {
	}

	public static void clear() {
		TRACKS.clear();
	}

	/** The server's numbers while connected (the bow's timing must match the server's). */
	private static ConfigTree cfg() {
		return BendingConfig.get();
	}

	private static float num(String key) {
		return cfg().f("abilities.fire.fire_bow." + key);
	}

	/** Notes the phase of an entity's bow (called every tick and every frame; a change starts the phase's clock). */
	public static void track(LivingEntity e, PublicBenderState pub) {
		int v = pub == null ? 0 : pub.visual(ID);
		if (v == 0) {
			TRACKS.remove(e.getId());
			return;
		}
		Track t = TRACKS.get(e.getId());
		if (t == null || t.phase != v) TRACKS.put(e.getId(), new Track(v, e.level().getGameTime(), t == null ? 0 : t.phase));
	}

	/** This frame's bow of {@code e}, or null if it has none out. */
	public static Sample sample(LivingEntity e, PublicBenderState pub, float pt) {
		track(e, pub);
		Track t = TRACKS.get(e.getId());
		if (t == null) return null;
		return new Sample(t.phase, (e.level().getGameTime() - t.since) + pt, t.previous, pub.blueFire(), e.tickCount + pt);
	}

	/** Forgets bows of entities that are gone (once a second). */
	public static void prune(ClientLevel level) {
		TRACKS.keySet().removeIf(id -> level.getEntity(id) == null);
	}

	/** 0..1: how far the drawn arrow is charged (for the HUD and the arrow's glow). */
	public static float charge(Sample s) {
		if (s == null || s.phase != FireBow.DRAWING) return 0f;
		float min = num("minChargeTicks"), max = num("maxChargeTicks");
		return Mth.clamp((s.since - min) / Math.max(1f, max - min), 0f, 1f);
	}

	/** 0..1: how far the next arrow has formed (for the HUD). */
	public static float reload(Sample s) {
		if (s == null || s.phase != FireBow.RELOADING) return 1f;
		return Mth.clamp(s.since / Math.max(1f, num("reloadTicks")), 0f, 1f);
	}

	/** How grown the bow is (it forms out of the left hand in formTicks). */
	static float grow(Sample s) {
		if (s.phase != FireBow.FORMING) return 1f;
		float f = Mth.clamp(s.since / Math.max(1f, num("formTicks") - 3f), 0f, 1f);
		// a quick swell with a little overshoot, like a flame catching
		return f < 1f ? (float) (1 - Math.pow(1 - f, 3) * Math.cos(f * 4.0)) : 1f;
	}

	/** How far the string is pulled back (0 at rest, 1 at full draw). */
	public static float pull(Sample s) {
		if (s.phase != FireBow.DRAWING) return 0f;
		float f = Mth.clamp(s.since / PULL_TICKS, 0f, 1f);
		return f * f * (3 - 2 * f);
	}

	/** The string's twang after a shot: the nock springs back and forth (bow space z) and settles. */
	static float twang(Sample s) {
		if (s.phase != FireBow.RELOADING || s.since > 10f) return 0f;
		return 0.09f * Mth.sin(s.since * 2.6f) * (float) Math.exp(-s.since / 2.5f);
	}

	/** True while an arrow sits on the string. */
	static boolean arrowOnString(Sample s) {
		return s.phase == FireBow.NOCKED || s.phase == FireBow.DRAWING || s.phase == FireBow.FORMING && grow(s) >= 1f;
	}

	/** 0..1 while a new arrow forms in the right palm (reloading), else 0. */
	static float arrowInHand(Sample s) {
		if (s.phase != FireBow.RELOADING) return 0f;
		float start = 12f, end = Math.max(start + 1, num("reloadTicks") - num("nockTicks"));
		return Mth.clamp((s.since - start) / (end - start), 0f, 1f);
	}

	// ------------------------------------------------------------------ the bow and arrow

	/**
	 * Draws the bow under {@code pose} (already in bow space: y up the bow, z towards the target, the grip at the
	 * origin), its string, and the arrow on it. {@code drawHand} is where the drawing hand is in bow space.
	 */
	static void drawBow(PoseStack pose, SubmitNodeCollector collector, Sample s, Vector3f drawHand) {
		float g = grow(s), pull = pull(s), charge = charge(s);
		// the nock: at rest the middle of the string; drawn, it follows the hand back (never in front of the rest)
		Vector3f nock = new Vector3f(0f, 0f, TIP_Z).lerp(new Vector3f(drawHand.x, drawHand.y, Math.min(drawHand.z, TIP_Z)), pull);
		nock.z += twang(s);
		if (charge >= 1f) {
			// at full draw the arrow trembles with the strain
			nock.x += 0.006f * Mth.sin(s.age * 9.1f);
			nock.y += 0.006f * Mth.sin(s.age * 7.3f + 1f);
		}
		Ink ink = ink(s);
		// the arrow lies from the nock over the grip (beside it, on the arrow rest), point forward
		Vector3f from = new Vector3f(nock).add(0.03f, 0f, 0f);
		Vector3f dir = new Vector3f(0.035f, 0.03f, 0.05f).sub(nock);
		if (dir.lengthSquared() < 1e-4f) dir.set(0f, 0f, 1f);
		dir.normalize();
		float arrow = !arrowOnString(s) ? 0f : s.phase == FireBow.FORMING ? Mth.clamp((s.since - (num("formTicks") - 4f)) / 4f, 0f, 1f) : 1f;
		Looks.held(pose, collector, p -> {
			Bow.draw(p, g, pull, nock, s.age, ink, 5);
			if (arrow > 0f) Bow.arrow(p, from, dir, arrow, charge, s.age, ink, 9);
		});
	}

	/** An arrow forming in the palm: along +z round the origin, its middle there; {@code grow} 0..1. */
	static void arrow(PoseStack pose, SubmitNodeCollector collector, Sample s, float grow) {
		if (grow <= 0.02f) return;
		Vector3f nock = new Vector3f(0f, 0f, -ARROW_LENGTH * 0.5f * grow), dir = new Vector3f(0f, 0f, 1f);
		Looks.held(pose, collector, p -> Bow.arrow(p, nock, dir, grow, 0f, s.age, ink(s), 13));
	}

	private static Ink ink(Sample s) {
		return s.blue ? Ink.BLUE_FIRE : Ink.FIRE;
	}

	// ------------------------------------------------------------------ strips of flame (the beam clash uses them)

	/** A strip from {@code a} to {@code b} that turns about its own line to face the camera (at the origin). */
	static void ribbon(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, float width, float u0, float u1, float vLen,
			float vOff, int rgb, int alpha) {
		ribbon(p, buffer, a, b, width, u0, u1, vLen, vOff, rgb, alpha, false);
	}

	/**
	 * Like the other, but with {@code across} the texture's middle row runs across the strip (a soft round blob
	 * becomes a soft line: bright in the middle, fading to both edges).
	 */
	static void ribbon(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, float width, float u0, float u1, float vLen,
			float vOff, int rgb, int alpha, boolean across) {
		Vec3 d = b.subtract(a);
		Vec3 mid = a.add(b).scale(0.5);
		Vec3 side = d.cross(mid);
		if (side.lengthSqr() < 1e-8) side = d.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-8) return;
		side = side.normalize().scale(width * 0.5);
		Vec3[] v = {a.subtract(side), a.add(side), b.add(side), b.subtract(side)};
		float[][] uv = across ? new float[][] {{0f, 0.5f}, {1f, 0.5f}, {1f, 0.5f}, {0f, 0.5f}}
				: new float[][] {{u0, vOff}, {u1, vOff}, {u1, vOff + vLen}, {u0, vOff + vLen}};
		int color = (alpha & 0xFF) << 24 | (rgb & 0xFFFFFF);
		for (int pass = 0; pass < 2; pass++) {
			for (int k = 0; k < 4; k++) {
				int i = pass == 0 ? k : 3 - k;
				buffer.addVertex(p, (float) v[i].x, (float) v[i].y, (float) v[i].z).setColor(color).setUv(uv[i][0], uv[i][1])
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
			}
		}
	}
}
