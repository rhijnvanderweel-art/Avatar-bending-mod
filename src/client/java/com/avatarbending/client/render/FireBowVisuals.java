package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.fire.FireBow;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Fire Bow on the client (decision 121): the bow and arrow of fire (Blender meshes, see tools/blender/build_fire_bow.py)
 * and the beams it looses. Every client follows each bender's bow from their public visual flag (the phase: forming,
 * an arrow on the string, drawing, reloading) and times the phase itself, so the bow grows out of the hand, the string
 * comes back with the drawing hand and snaps forward after the shot, and a new arrow forms in the right palm, for
 * everyone alike. Drawn in two passes: see-through emissive fire, then the same added on top as glow.
 *
 * <p>The beam: a thin straight line of fire with a white-hot core, a flickering sheath, a wide soft glow and two
 * wisps of flame twisting round it. It runs out to its end in two ticks, hangs in the air for {@code lingerTicks}
 * while the core thins and the flames lift and burn away, and flashes at the bow and where it hit.
 */
public final class FireBowVisuals {
	public static final String ID = "fire.fire_bow";
	static final Identifier BOW_MESH = AvatarBending.id("models/mesh/fire_bow.abm");
	static final Identifier ARROW_MESH = AvatarBending.id("models/mesh/fire_arrow.abm");
	static final Identifier FLAME = AvatarBending.id("textures/entity/fire/bow_flame.png");
	static final Identifier FLAME_BLUE = AvatarBending.id("textures/entity/fire/bow_flame_blue.png");
	private static final Identifier SOFT = AvatarBending.id("textures/entity/avatar/eye_glow.png");
	/** Where the string meets the tips in bow space (the model's tips are 0.75 up and down, 0.184 behind the grip). */
	static final float TIP_Y = 0.75f, TIP_Z = -0.184f;
	static final float ARROW_LENGTH = 0.92f;
	/** Ticks the draw animation takes to bring the string fully back (fire/fire_bow_draw). */
	private static final float PULL_TICKS = 8f;

	/** The bow of one bender this frame: phase (the visual flag), ticks in it, the phase before, blue fire, age. */
	public record Sample(int phase, float since, int previous, boolean blue, float age) {
	}

	/** Carried on the render state from extraction to the layer. */
	public static final RenderStateDataKey<Sample> SAMPLE = RenderStateDataKey.create(() -> "avatarbending:fire_bow");

	private record Track(int phase, long since, int previous) {
	}

	private record Beam(Vec3 from, Vec3 to, float charge, boolean blue, long start, float life) {
	}

	private static final Map<Integer, Track> TRACKS = new HashMap<>();
	private static final List<Beam> BEAMS = new ArrayList<>();

	private FireBowVisuals() {
	}

	public static void clear() {
		TRACKS.clear();
		BEAMS.clear();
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
	 * origin), its string, and the arrow on it. {@code drawHand} is where the drawing hand is in bow space (null: the
	 * string comes straight back by {@code firstPersonDraw} blocks, for first person).
	 */
	static void drawBow(PoseStack pose, SubmitNodeCollector collector, Sample s, Vector3f drawHand, float firstPersonDraw) {
		MeshAsset bow = MeshAsset.get(BOW_MESH);
		if (bow == null) return;
		Identifier tex = s.blue ? FLAME_BLUE : FLAME;
		float g = grow(s);
		float frame = s.age * 0.6f;
		float scroll = s.age * 0.04f;
		int glow = s.blue ? 0x8CB4FF : 0xFFB070;
		pose.pushPose();
		float w = 0.55f + 0.45f * g;
		pose.scale(w, Math.max(0.02f, g), w);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(tex),
				(p, buffer) -> bow.submitLoop(p, buffer, frame, 0f, -scroll, 0xFFFFFF, 0.9f, WindModels.FULL_BRIGHT, false));
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(tex),
				(p, buffer) -> bow.submitLoop(p, buffer, frame, 0f, -scroll, glow, 1f, WindModels.FULL_BRIGHT, true));
		pose.popPose();
		if (g < 0.92f) return;

		// the nock: at rest the middle of the string; drawn, it follows the hand back (never in front of the rest)
		Vector3f rest = new Vector3f(0f, 0f, TIP_Z);
		Vector3f nock = new Vector3f(rest);
		float pull = pull(s);
		if (drawHand != null) {
			Vector3f to = new Vector3f(drawHand.x, drawHand.y, Math.min(drawHand.z, TIP_Z));
			nock.lerp(to, pull);
		} else {
			nock.z -= firstPersonDraw * pull;
		}
		nock.z += twang(s);
		float charge = charge(s);
		if (charge >= 1f) {
			// at full draw the arrow trembles with the strain
			nock.x += 0.006f * Mth.sin(s.age * 9.1f);
			nock.y += 0.006f * Mth.sin(s.age * 7.3f + 1f);
		}
		Vector3f top = new Vector3f(0f, TIP_Y, TIP_Z), bottom = new Vector3f(0f, -TIP_Y, TIP_Z);
		int core = s.blue ? 0xC8E4FF : 0xFFE6B0;
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(tex), (p, buffer) -> {
			strand(p, buffer, top, nock, 0.014f, core);
			strand(p, buffer, nock, bottom, 0.014f, core);
		});

		if (arrowOnString(s)) {
			// the arrow lies from the nock over the grip (beside it, on the arrow rest), point forward
			Vector3f restPoint = new Vector3f(0.035f, 0.03f, 0.05f);
			Vector3f dir = new Vector3f(restPoint).sub(nock);
			if (dir.lengthSquared() < 1e-4f) dir.set(0, 0, 1);
			dir.normalize();
			float fade = s.phase == FireBow.FORMING ? Mth.clamp((s.since - (num("formTicks") - 4f)) / 4f, 0f, 1f) : 1f;
			pose.pushPose();
			pose.translate(nock.x + 0.03f, nock.y, nock.z);
			pose.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(0f, 0f, 1f, dir.x, dir.y, dir.z)));
			arrow(pose, collector, s, fade, 1f, charge);
			pose.popPose();
		}
	}

	/** The arrow along +z from its nock at the origin; {@code length} 0..1 grows it from the middle (forming). */
	static void arrow(PoseStack pose, SubmitNodeCollector collector, Sample s, float alpha, float length, float charge) {
		MeshAsset arrow = MeshAsset.get(ARROW_MESH);
		if (arrow == null || alpha <= 0.01f || length <= 0.01f) return;
		Identifier tex = s.blue ? FLAME_BLUE : FLAME;
		float frame = s.age * 0.7f + 5f;
		float scroll = s.age * 0.06f;
		int glow = FireModels.scale(s.blue ? 0x9CC4FF : 0xFFC080, alpha * (0.8f + 0.2f * charge));
		pose.pushPose();
		pose.translate(0f, 0f, ARROW_LENGTH * 0.5f * (1 - length));
		pose.scale(0.7f + 0.3f * length, 0.7f + 0.3f * length, length);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(tex),
				(p, buffer) -> arrow.submitLoop(p, buffer, frame, 0f, scroll, 0xFFFFFF, 0.9f * alpha, WindModels.FULL_BRIGHT, false));
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(tex),
				(p, buffer) -> arrow.submitLoop(p, buffer, frame, 0f, scroll, glow, 1f, WindModels.FULL_BRIGHT, true));
		pose.popPose();
		if (charge > 0f) {
			// the charge gathers as a hot glow at the head, brightest at full draw
			int rgb = FireModels.scale(s.blue ? 0x4C8CFF : 0xFF8A2A, (0.25f + 0.55f * charge) * (charge >= 1f ? 0.85f + 0.15f * Mth.sin(s.age * 1.7f) : 1f));
			float size = 0.12f + 0.22f * charge;
			collector.order(3).submitCustomGeometry(pose, RenderTypes.eyes(SOFT), (p, buffer) -> {
				cross(p, buffer, new Vector3f(0f, 0f, ARROW_LENGTH * 0.88f), size, rgb);
				cross(p, buffer, new Vector3f(0f, 0f, ARROW_LENGTH * 0.4f), size * 0.7f, FireModels.scale(rgb, 0.5f));
			});
		}
	}

	/** A thin glowing strand from {@code a} to {@code b}: two crossed strips, so it shows from every side. */
	private static void strand(PoseStack.Pose p, VertexConsumer buffer, Vector3f a, Vector3f b, float width, int rgb) {
		Vector3f d = new Vector3f(b).sub(a);
		if (d.lengthSquared() < 1e-8f) return;
		Vector3f side1 = new Vector3f(d).cross(1f, 0f, 0f);
		if (side1.lengthSquared() < 1e-6f) side1 = new Vector3f(d).cross(0f, 1f, 0f);
		side1.normalize(width * 0.5f);
		Vector3f side2 = new Vector3f(d).cross(side1).normalize(width * 0.5f);
		for (Vector3f side : new Vector3f[] {side1, side2}) {
			quad(p, buffer, new Vector3f(a).sub(side), new Vector3f(a).add(side), new Vector3f(b).add(side), new Vector3f(b).sub(side),
					0.1f, 0.2f, 0.1f, 0.8f, rgb);
		}
	}

	/** A soft blob of light at {@code c}: three crossed squares, so it reads as round from every side. */
	private static void cross(PoseStack.Pose p, VertexConsumer buffer, Vector3f c, float r, int rgb) {
		Vector3f[][] planes = {{new Vector3f(r, 0, 0), new Vector3f(0, r, 0)}, {new Vector3f(r, 0, 0), new Vector3f(0, 0, r)},
				{new Vector3f(0, r, 0), new Vector3f(0, 0, r)}};
		for (Vector3f[] pl : planes) {
			Vector3f u = pl[0], v = pl[1];
			quad(p, buffer, new Vector3f(c).sub(u).sub(v), new Vector3f(c).add(u).sub(v), new Vector3f(c).add(u).add(v),
					new Vector3f(c).sub(u).add(v), 0f, 0f, 1f, 1f, rgb);
		}
	}

	/** One two-sided quad with the texture's ({@code u0},{@code v0})..({@code u1},{@code v1}) on it. */
	private static void quad(PoseStack.Pose p, VertexConsumer buffer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0,
			float u1, float v1, int rgb) {
		int color = 0xFF000000 | rgb;
		Vector3f[] v = {a, b, c, d};
		float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
		for (int pass = 0; pass < 2; pass++) {
			for (int k = 0; k < 4; k++) {
				int i = pass == 0 ? k : 3 - k;
				buffer.addVertex(p, v[i].x, v[i].y, v[i].z).setColor(color).setUv(uv[i][0], uv[i][1]).setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
			}
		}
	}

	// ------------------------------------------------------------------ the beams

	/** A shot: a beam from {@code from} along {@code span} (to where it stopped), charged {@code charge} (0..1). */
	public static void beam(Vec3 from, Vec3 span, float charge, boolean blue) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (BEAMS.size() > 24) BEAMS.remove(0);
		BEAMS.add(new Beam(from, from.add(span), charge, blue, level.getGameTime(), Math.max(4f, num("lingerTicks"))));
	}

	/** The beams in flight and lingering, in world space (the pose is the camera's). */
	public static void render(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		Iterator<Beam> it = BEAMS.iterator();
		while (it.hasNext()) {
			Beam b = it.next();
			float t = (float) (now - b.start);
			if (t > b.life + 2f) {
				it.remove();
				continue;
			}
			drawBeam(pose, collector, b, t, cam);
		}
	}

	private static void drawBeam(PoseStack pose, SubmitNodeCollector collector, Beam b, float t, Vec3 cam) {
		Vec3 from = b.from.subtract(cam), to = b.to.subtract(cam);
		Vec3 axis = to.subtract(from);
		double length = axis.length();
		if (length < 0.1) return;
		Vec3 dir = axis.scale(1 / length);
		// it reaches its end in two ticks, then lingers and burns away
		float reach = Mth.clamp(t / 2f, 0f, 1f);
		float f = Mth.clamp((t - 2f) / b.life, 0f, 1f);
		float fade = 1f - f * f;
		float k = b.charge;
		Vec3 end = from.add(dir.scale(length * reach));
		Identifier tex = b.blue ? FLAME_BLUE : FLAME;
		int coreRgb = b.blue ? 0xD8EEFF : 0xFFF2D0;
		int flameRgb = b.blue ? 0x4E90FF : 0xFF7A26;
		int glowRgb = b.blue ? 0x2F6CFF : 0xFF5A10;
		// the flames lift off the line as it lingers
		Vec3 lift = new Vec3(0, 0.5 * f * f, 0);
		float scroll = t * 0.25f;
		float coreW = (0.07f + 0.05f * k) * (1f - 0.85f * f);
		float flameW = (0.26f + 0.16f * k) * (1f + 0.6f * f);
		float glowW = (0.9f + 0.6f * k) * (1f + 0.3f * f);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(tex), (p, buffer) -> {
			ribbon(p, buffer, from.add(lift.scale(0.5)), end.add(lift), flameW, 0.5f, 1f, (float) length * 0.6f, scroll, flameRgb, (int) (200 * fade));
		});
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(tex), (p, buffer) -> {
			if (coreW > 0.005f) ribbon(p, buffer, from, end, coreW, 0.05f, 0.45f, (float) length * 0.4f, scroll * 1.6f, FireModels.scale(coreRgb, fade), 255);
			ribbon(p, buffer, from.add(lift.scale(0.5)), end.add(lift), flameW * 1.15f, 0.5f, 1f, (float) length * 0.5f, scroll,
					FireModels.scale(flameRgb, 0.75f * fade), 255);
			// two wisps twisting round the line
			for (int w = 0; w < 2; w++) helix(p, buffer, from, end, lift, 0.12f + 0.06f * k, t * 0.35f + w * (float) Math.PI, flameW * 0.45f,
					FireModels.scale(flameRgb, 0.6f * fade));
		});
		collector.order(3).submitCustomGeometry(pose, RenderTypes.eyes(SOFT), (p, buffer) -> {
			ribbon(p, buffer, from, end, glowW, 0.0f, 1.0f, 1f, 0f, FireModels.scale(glowRgb, 0.35f * fade), 255, true);
			// a flash at the bow, and one where it stopped
			float flash = Mth.clamp(1f - t / 6f, 0f, 1f);
			if (flash > 0) {
				cross(p, buffer, new Vector3f((float) from.x, (float) from.y, (float) from.z), 0.5f + 0.4f * k, FireModels.scale(coreRgb, flash));
			}
			cross(p, buffer, new Vector3f((float) end.x, (float) end.y, (float) end.z), (0.6f + 0.6f * k) * (0.5f + 0.5f * fade),
					FireModels.scale(flameRgb, 0.8f * fade));
		});
	}

	/** A strip from {@code a} to {@code b} that turns about its own line to face the camera (at the origin). */
	private static void ribbon(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, float width, float u0, float u1, float vLen,
			float vOff, int rgb, int alpha) {
		ribbon(p, buffer, a, b, width, u0, u1, vLen, vOff, rgb, alpha, false);
	}

	/**
	 * Like the other, but with {@code across} the texture's middle row runs across the strip (a soft round blob
	 * becomes a soft line: bright in the middle, fading to both edges).
	 */
	private static void ribbon(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, float width, float u0, float u1, float vLen,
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

	/** A wisp of flame spiralling round the beam's line: short camera-facing strips along a helix. */
	private static void helix(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 lift, float radius, float phase, float width, int rgb) {
		Vec3 d = b.subtract(a);
		double len = d.length();
		Vec3 dir = d.scale(1 / len);
		Vec3 s1 = dir.cross(new Vec3(0, 1, 0));
		if (s1.lengthSqr() < 1e-6) s1 = dir.cross(new Vec3(1, 0, 0));
		s1 = s1.normalize();
		Vec3 s2 = dir.cross(s1).normalize();
		int steps = Math.max(4, (int) (len * 2));
		Vec3 prev = null;
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			double ang = phase + t * len * 1.6;
			double r = radius * (0.6 + 0.4 * Math.sin(t * 17 + phase));
			Vec3 q = a.add(d.scale(t)).add(s1.scale(Math.cos(ang) * r)).add(s2.scale(Math.sin(ang) * r)).add(lift.scale(t));
			if (prev != null) ribbon(p, buffer, prev, q, width, 0.55f, 0.95f, 0.3f, (float) (t * 3 + phase), rgb, 255);
			prev = q;
		}
	}
}
