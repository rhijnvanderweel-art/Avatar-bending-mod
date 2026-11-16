package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;

/**
 * What the Koizilla draws into the world besides its body (decision 126).
 *
 * <ul>
 * <li><b>The transformation</b>: La, the ocean spirit's black koi, glowing, swims twice round the one who transforms
 * while rising from their feet to their head, climbs in a tightening turn high above them, and dives into their head
 * ({@code koizilla.transformTicks} in all), trailing light.</li>
 * <li><b>The burst of light</b> where it struck: balls of white and pale blue light that swell over
 * {@code flashTicks} until they hide everything near, and fade over {@code flashFadeTicks} while the giant rises out
 * of them.</li>
 * <li><b>A domain's wall</b> ({@link Payloads.KoiDomain}): a ring of glowing water that rises out of the ground, its
 * surface running upwards and heaving, its crest uneven, and sinks back when the domain ends. Too big for blocks, so
 * it is drawn here as one sheet, the far side first.</li>
 * </ul>
 */
public final class KoizillaVisuals {
	private static final Identifier LA = AvatarBending.id("textures/entity/spirit/la.png");
	private static final Identifier WATER = AvatarBending.id("textures/entity/water/tsunami.png");

	/** A transformation: who (entity id, -1 unknown), where it began, and when. */
	private record Swim(int entity, Vec3 at, long start, int ticks) {
	}

	private record Flash(Vec3 at, long start, int ticks) {
	}

	/** A blow landing: a ball of light and a crown of water thrown up round the spot, {@code radius} wide at its widest. */
	private record Burst(Vec3 at, float radius, float lift, int rgb, long start, int ticks) {
	}

	private static final class Wall {
		double x, y, z;
		float radius, height, depth, slope;
		/** Game time at which it rose, how long it lasts, when it began to fall (-1: standing), when it was last heard of. */
		long born, closed = -1, heard;
		int life;
	}

	private static final net.minecraft.util.RandomSource RANDOM = net.minecraft.util.RandomSource.create();
	private static final List<Swim> SWIMS = new ArrayList<>();
	private static final List<Flash> FLASHES = new ArrayList<>();
	private static final List<Burst> BURSTS = new ArrayList<>();
	private static final Map<Integer, Wall> WALLS = new HashMap<>();
	private static SpiritFishRenderer.FishModel fish;

	private KoizillaVisuals() {
	}

	public static void clear() {
		SWIMS.clear();
		FLASHES.clear();
		BURSTS.clear();
		WALLS.clear();
	}

	/**
	 * A blow of the giant lands at {@code at}: light and a crown of spray {@code radius} wide, standing {@code lift}
	 * radii high, for {@code ticks}. The giant's player watches from a hundred blocks away, where particles are too
	 * small to see, so its blows are drawn at their own size.
	 */
	public static void burst(ClientLevel level, Vec3 at, float radius, float lift, int rgb, int ticks) {
		if (BURSTS.size() > 48) BURSTS.remove(0);
		BURSTS.add(new Burst(at, radius, lift, rgb, level.getGameTime(), Math.max(3, ticks)));
	}

	/** La starts to circle the entity with id {@code entity} standing at {@code at}. */
	public static void swim(ClientLevel level, int entity, Vec3 at, int ticks) {
		SWIMS.add(new Swim(entity, at, level.getGameTime(), Math.max(10, ticks)));
	}

	public static void flash(ClientLevel level, Vec3 at, int ticks) {
		FLASHES.add(new Flash(at, level.getGameTime(), Math.max(4, ticks)));
	}

	/** The server's word on a domain. */
	public static void onDomain(Payloads.KoiDomain p) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		long now = mc.level.getGameTime();
		Wall w = WALLS.computeIfAbsent(p.id(), id -> new Wall());
		w.x = p.x();
		w.y = p.y();
		w.z = p.z();
		w.radius = p.radius();
		w.height = p.height();
		w.depth = p.depth();
		w.slope = p.slope();
		w.born = now - p.age();
		w.life = p.life();
		w.closed = p.closing() < 0 ? -1 : now - p.closing();
		w.heard = now;
	}

	/** True if a domain's wall stands within {@code margin} of {@code pos} (its water dims the view of who is in it). */
	public static boolean inWall(Vec3 pos, double margin) {
		for (Wall w : WALLS.values()) {
			if (w.closed >= 0) continue;
			double d = Math.sqrt((pos.x - w.x) * (pos.x - w.x) + (pos.z - w.z) * (pos.z - w.z));
			if (Math.abs(d - w.radius) < margin && pos.y < w.y + w.height) return true;
		}
		return false;
	}

	/** Where La is {@code t} ticks into a swim of {@code total}, from the feet of the one it circles. */
	static Vec3 path(float t, float total) {
		float circle = total * 0.69f, climb = total * 0.89f;
		if (t < circle) {
			// twice round, rising from the feet to the head
			float f = t / circle;
			float eased = f * f * (3f - 2f * f);
			double a = eased * Math.PI * 4;
			double r = 2.3 - 0.6 * f;
			return new Vec3(Math.cos(a) * r, 0.35 + 1.6 * f, Math.sin(a) * r);
		}
		if (t < climb) {
			// higher, in a tightening turn
			float f = (t - circle) / (climb - circle);
			double a = Math.PI * 4 + f * Math.PI * 1.5;
			double r = 1.7 * (1 - f * f);
			return new Vec3(Math.cos(a) * r, 1.95 + 4.6 * (f * (2 - f)), Math.sin(a) * r);
		}
		// and down into the head
		float f = Mth.clamp((t - climb) / Math.max(1f, total - climb), 0f, 1f);
		return new Vec3(0, 6.55 - 4.85 * f * f, 0);
	}

	public static void render(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		swims(pose, collector, now, cam, level);
		flashes(pose, collector, now, cam);
		bursts(pose, collector, now, cam);
		walls(pose, collector, now, cam, level);
		aim(pose, collector, now, cam, level);
		KoizillaRegenVisuals.render(pose, collector, now, cam);
	}

	/**
	 * Third person has no crosshair, and the giant's camera stands far behind and above the eyes it aims with: so the
	 * giant's own player is shown the spot they look at (where a fist would land), as a small ring of light.
	 */
	private static void aim(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.options.getCameraType().isFirstPerson() || com.avatarbending.client.fx.Cinema.inCutscene()) return;
		com.avatarbending.entity.KoizillaEntity body = com.avatarbending.entity.KoizillaEntity.of(mc.player);
		if (body == null || body.growing() || body.ending()) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 eye = mc.player.getEyePosition(pt);
		Vec3 end = eye.add(mc.player.getViewVector(pt).scale(BendingConfig.get().d("abilities.koizilla.fists.reach") * body.fullHeight()));
		net.minecraft.world.phys.HitResult hit = level.clip(new net.minecraft.world.level.ClipContext(eye, end,
				net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, mc.player));
		Vec3 at = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? end : hit.getLocation();
		float time = (float) now;
		float pulse = 0.6f + 0.4f * Mth.sin(time * 0.3f);
		pose.pushPose();
		pose.translate(at.x - cam.x, at.y - cam.y + 0.2, at.z - cam.z);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> crown(p, buffer, 3.2f, 1.2f, time, 0xCFEFFF, 0.6f * pulse));
		collector.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> SoftGlow.blob(p, buffer, 0f, 0.6f, 0f, 2.4f, scale(0x8FD8FF, 0.55f * pulse)));
		pose.popPose();
	}

	private static void bursts(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		if (BURSTS.isEmpty()) return;
		Iterator<Burst> it = BURSTS.iterator();
		while (it.hasNext()) {
			Burst b = it.next();
			float t = (float) (now - b.start) / b.ticks;
			if (t >= 1f) {
				it.remove();
				continue;
			}
			// out fast, slowing; the crown stands up at once and falls back as it spreads
			float out = 1f - (1f - t) * (1f - t);
			float fade = (1f - t) * (1f - t);
			float r = b.radius * (0.25f + 0.75f * out);
			float h = b.radius * b.lift * (float) Math.sin(Math.min(1f, t * 1.6f) * Math.PI) + 0.5f;
			float time = (float) now;
			pose.pushPose();
			pose.translate(b.at.x - cam.x, b.at.y - cam.y, b.at.z - cam.z);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> crown(p, buffer, r, h, time, b.rgb, 0.85f * (1f - t)));
			collector.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
				SoftGlow.blob(p, buffer, 0f, b.radius * 0.15f, 0f, b.radius * (0.5f + 0.5f * out), scale(b.rgb, 0.9f * fade));
				SoftGlow.blob(p, buffer, 0f, b.radius * 0.1f, 0f, b.radius * 0.3f, scale(0xFFFFFF, fade));
			});
			pose.popPose();
		}
	}

	/** A ring of water thrown up: a band {@code r} out and {@code h} high, leaning outwards, ragged and see-through at its top. */
	private static void crown(PoseStack.Pose p, VertexConsumer buffer, float r, float h, float time, int rgb, float alpha) {
		int segments = 36;
		for (int s = 0; s < segments; s++) {
			for (int k = 0; k < 4; k++) {
				int si = s + (k == 1 || k == 2 ? 1 : 0);
				boolean up = k >= 2;
				double a = si * Math.PI * 2 / segments;
				float ragged = 0.65f + 0.35f * Mth.sin((float) a * 7f + time * 0.3f) * Mth.sin((float) a * 3f + 1.7f);
				float rr = up ? r * 1.12f : r, y = up ? h * ragged : 0f;
				int color = (int) (255 * Mth.clamp(up ? 0f : alpha, 0f, 1f)) << 24 | (rgb & 0xFFFFFF);
				buffer.addVertex(p, (float) Math.cos(a) * rr, y, (float) Math.sin(a) * rr).setColor(color).setUv(si / 6f, up ? 0f : 0.5f)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, (float) Math.cos(a), 0.3f, (float) Math.sin(a));
			}
		}
	}

	private static void swims(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		if (SWIMS.isEmpty()) return;
		if (fish == null) fish = new SpiritFishRenderer.FishModel(SpiritFishRenderer.createModel().bakeRoot());
		Iterator<Swim> it = SWIMS.iterator();
		while (it.hasNext()) {
			Swim s = it.next();
			float t = (float) (now - s.start);
			if (t >= s.ticks) {
				it.remove();
				continue;
			}
			// La swims round the one who transforms, wherever they stand
			Entity who = s.entity < 0 ? null : level.getEntity(s.entity);
			Vec3 feet = who != null ? who.position() : s.at;
			Vec3 at = path(t, s.ticks), next = path(t + 0.6f, s.ticks);
			Vec3 v = next.subtract(at);
			float yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
			float pitch = (float) Math.toDegrees(-Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)));
			Vec3 world = feet.add(at).subtract(cam);
			EntityRenderState state = new EntityRenderState();
			state.ageInTicks = t * 2.2f; // it swims hard
			pose.pushPose();
			pose.translate(world.x, world.y, world.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(180f - yaw));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(-pitch));
			pose.scale(-2.6f, -2.6f, 2.6f);
			float pulse = 0.85f + 0.15f * Mth.sin(t * 0.5f);
			collector.order(1).submitModel(fish, state, pose, RenderTypes.entityTranslucentEmissive(LA), WindModels.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, ((int) (235 * pulse) << 24) | 0xFFFFFF, null, EntityRenderState.NO_OUTLINE);
			pose.scale(1.2f, 1.3f, 1.12f);
			collector.order(2).submitModel(fish, state, pose, RenderTypes.entityTranslucentEmissive(LA), WindModels.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, ((int) (90 * pulse) << 24) | 0x8FB4FF, null, EntityRenderState.NO_OUTLINE);
			pose.popPose();
			// its light, and the trail it leaves
			pose.pushPose();
			pose.translate(feet.x - cam.x, feet.y - cam.y, feet.z - cam.z);
			float ft = t, total = s.ticks;
			collector.order(3).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
				for (int k = 0; k < 14; k++) {
					float back = ft - k * 0.9f;
					if (back < 0) break;
					Vec3 q = path(back, total);
					float fade = 1f - k / 14f;
					SoftGlow.blob(p, buffer, (float) q.x, (float) q.y, (float) q.z, (k == 0 ? 1.1f : 0.55f) * (0.5f + 0.5f * fade),
							scale(k == 0 ? 0xC8DCFF : 0x4F86FF, (k == 0 ? 0.8f : 0.5f) * fade));
				}
			});
			pose.popPose();
		}
	}

	private static void flashes(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		if (FLASHES.isEmpty()) return;
		ConfigTree.Section c = BendingConfig.get().section("koizilla");
		float grow = Math.max(1f, c.f("flashTicks"));
		Iterator<Flash> it = FLASHES.iterator();
		while (it.hasNext()) {
			Flash f = it.next();
			float t = (float) (now - f.start);
			if (t >= f.ticks) {
				it.remove();
				continue;
			}
			// it swells fast, stands, and fades while the giant rises out of it
			float up = Mth.clamp(t / grow, 0f, 1f);
			float size = 1f - (1f - up) * (1f - up);
			float bright = t < grow ? 0.4f + 0.6f * up : Math.max(0f, 1f - (t - grow) / Math.max(1f, f.ticks - grow));
			pose.pushPose();
			pose.translate(f.at.x - cam.x, f.at.y - cam.y, f.at.z - cam.z);
			float r = 2f + 20f * size + (t > grow ? (t - grow) * 0.9f : 0f);
			collector.order(5).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
				SoftGlow.blob(p, buffer, 0f, 0f, 0f, r * 0.45f, scale(0xFFFFFF, bright));
				SoftGlow.blob(p, buffer, 0f, 0f, 0f, r * 0.75f, scale(0xE6F4FF, bright));
				SoftGlow.blob(p, buffer, 0f, 0f, 0f, r, scale(0x9FD0FF, bright * 0.9f));
				SoftGlow.ellipsoid(p, buffer, 0f, r * 0.6f, 0f, r * 0.5f, r * 2.2f, r * 0.5f, scale(0x7FBFFF, bright * 0.7f));
			});
			pose.popPose();
		}
	}

	private static void walls(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		if (WALLS.isEmpty()) return;
		ConfigTree.Section c = BendingConfig.get().section("abilities.koizilla.domain");
		float rise = Math.max(1f, c.f("riseTicks")), fall = Math.max(1f, c.f("fallTicks"));
		int segments = Mth.clamp(c.i("segments"), 24, 720);
		float opacity = c.f("alpha");
		Iterator<Wall> it = WALLS.values().iterator();
		while (it.hasNext()) {
			Wall w = it.next();
			float age = (float) (now - w.born);
			float up = Mth.clamp(age / rise, 0f, 1f);
			up = 1f - (1f - up) * (1f - up);
			float gone = 0f;
			if (w.closed >= 0) {
				gone = Mth.clamp((float) (now - w.closed) / fall, 0f, 1f);
				if (gone >= 1f) {
					it.remove();
					continue;
				}
			} else if (now - w.heard > 100) {
				// out of reach of its updates: it is gone as far as this client knows
				it.remove();
				continue;
			}
			// rising, the water climbs and its slope spreads with it; falling, it slumps outwards and runs away
			float height = w.height * up * (float) Math.pow(1f - gone, 1.4f);
			float slope = w.slope * (0.35f + 0.65f * up) * (1f + 0.8f * gone);
			float fade = Math.min(1f, (1f - gone) * 1.8f);
			pose.pushPose();
			pose.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
			float cx = (float) (cam.x - w.x), cz = (float) (cam.z - w.z);
			float time = (float) now;
			float[][] prof = profile(w, height, slope);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER),
					(p, buffer) -> body(p, buffer, w, prof, segments, time, cx, cz, opacity * fade));
			pose.popPose();
		}
	}

	/**
	 * The wall's cross-section, from the foot of its sheer inside up over its crest and down its slope to the ground and
	 * a little below it: per point its distance from the middle, its height, its distance along the surface from the
	 * crest, and which part it is (0 the inside, 1 the crest, 2 the slope).
	 */
	private static float[][] profile(Wall w, float height, float slope) {
		float r = w.radius, cr = Math.max(2f, Math.min(height * 0.08f, 12f));
		java.util.List<float[]> pts = new java.util.ArrayList<>();
		pts.add(new float[] {r, -w.depth, 0f, 0f});
		for (int i = 1; i <= 4; i++) pts.add(new float[] {r, -w.depth + (height - cr + w.depth) * i / 4f, 0f, 0f});
		for (int i = 1; i <= 5; i++) {
			double a = Math.PI - i * Math.PI / 2 / 5;
			pts.add(new float[] {r + cr + (float) Math.cos(a) * cr, height - cr + (float) Math.sin(a) * cr, 0f, 1f});
		}
		int n = 12;
		for (int i = 1; i <= n; i++) {
			float f = i / (float) n;
			pts.add(new float[] {r + cr + (slope - cr) * f, height * com.avatarbending.ability.koizilla.Domains.profile(f), 0f, 2f});
		}
		pts.add(new float[] {r + slope * 1.06f, -w.depth, 0f, 2f});
		// distances along the surface, measured from the crest (the water runs away from it both ways)
		int crestAt = 7;
		float[][] out = pts.toArray(new float[0][]);
		float acc = 0f;
		for (int i = crestAt - 1; i >= 0; i--) {
			acc += (float) Math.hypot(out[i + 1][0] - out[i][0], out[i + 1][1] - out[i][1]);
			out[i][2] = acc;
		}
		acc = 0f;
		for (int i = crestAt + 1; i < out.length; i++) {
			acc += (float) Math.hypot(out[i][0] - out[i - 1][0], out[i][1] - out[i - 1][1]);
			out[i][2] = acc;
		}
		return out;
	}

	/**
	 * The wall: the cross-section swept round the ring in {@code segments} columns, the farthest drawn first. Its water
	 * heaves and its crest is uneven and travels round; the inside is deep blue, the crest white with foam, the slope
	 * paler as it thins towards the ground; the water runs away from the crest down both faces.
	 */
	private static void body(PoseStack.Pose p, VertexConsumer buffer, Wall w, float[][] prof, int segments, float time, float cx, float cz,
			float alpha) {
		long[] order = new long[segments];
		float mid = w.radius + 0.3f * w.slope;
		for (int s = 0; s < segments; s++) {
			double a = (s + 0.5) * Math.PI * 2 / segments;
			float dx = (float) Math.cos(a) * mid - cx, dz = (float) Math.sin(a) * mid - cz;
			order[s] = (long) Float.floatToIntBits(dx * dx + dz * dz) << 32 | s;
		}
		java.util.Arrays.sort(order);
		float around = (float) (Math.PI * 2 * w.radius);
		int[] inside = {0x2B6FD8, 0x7FD6FF, 0x59BBF5};
		for (int o = segments - 1; o >= 0; o--) {
			int s = (int) (order[o] & 0xFFFFFFFFL);
			for (int i = 0; i < prof.length - 1; i++) {
				for (int k = 0; k < 4; k++) {
					int si = s + (k == 1 || k == 2 ? 1 : 0), pi = i + (k >= 2 ? 1 : 0);
					double a = si * Math.PI * 2 / segments;
					float[] q = prof[pi];
					float fa = (float) a;
					// uneven crest travelling round, a heaving surface
					float lift = q[3] >= 1f ? (0.06f * Mth.sin(fa * 9f + time * 0.05f) + 0.035f * Mth.sin(fa * 23f - time * 0.08f)) * Math.max(0f, q[1]) : 0f;
					float r = q[0] + 1.4f * Mth.sin(fa * 31f + q[2] * 0.05f + time * 0.07f) + 0.8f * Mth.sin(q[2] * 0.13f - time * 0.11f + fa * 7f);
					float y = q[1] + lift;
					int part = (int) q[3];
					int rgb = inside[part];
					float va = alpha * (part == 1 ? 1.05f : part == 2 ? 0.95f - 0.35f * Mth.clamp(q[2] / Math.max(1f, w.slope), 0f, 1f) : 1f);
					int color = (int) (255 * Mth.clamp(va, 0f, 1f)) << 24 | rgb;
					buffer.addVertex(p, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r).setColor(color)
							.setUv(si / (float) segments * around / 24f, q[2] / 24f - time * 0.02f).setOverlay(OverlayTexture.NO_OVERLAY)
							.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
				}
			}
		}
	}

	/** Spray thrown off a domain's crest near the camera (every client tick). */
	public static void tick(ClientLevel level, Vec3 cam) {
		if (WALLS.isEmpty()) return;
		long now = level.getGameTime();
		for (Wall w : WALLS.values()) {
			if (w.closed >= 0 || now - w.born < 20) continue;
			double dx = cam.x - w.x, dz = cam.z - w.z;
			double a0 = Math.atan2(dz, dx);
			for (int k = 0; k < 6; k++) {
				double a = a0 + (RANDOM.nextDouble() - 0.5) * 0.9;
				double x = w.x + Math.cos(a) * (w.radius + RANDOM.nextDouble() * 6), z = w.z + Math.sin(a) * (w.radius + RANDOM.nextDouble() * 6);
				double y = w.y + w.height * 0.97;
				if ((x - cam.x) * (x - cam.x) + (z - cam.z) * (z - cam.z) > 160 * 160) continue;
				level.addParticle(com.avatarbending.registry.ModParticles.SPRAY, x, y, z, Math.cos(a) * 0.4, 0.15 + RANDOM.nextDouble() * 0.3,
						Math.sin(a) * 0.4);
			}
		}
	}

	private static int scale(int rgb, float f) {
		f = Math.max(0f, f);
		int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * f)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * f)), b = Math.min(255, (int) ((rgb & 0xFF) * f));
		return r << 16 | g << 8 | b;
	}
}
