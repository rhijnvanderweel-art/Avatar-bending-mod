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
		float radius, height, depth;
		/** Game time at which it rose, how long it lasts, when it began to fall (-1: standing), when it was last heard of. */
		long born, closed = -1, heard;
		int life;
	}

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
		int segments = Mth.clamp(c.i("segments"), 24, 720), bands = Mth.clamp(c.i("bands"), 2, 40);
		float opacity = c.f("alpha");
		Iterator<Wall> it = WALLS.values().iterator();
		while (it.hasNext()) {
			Wall w = it.next();
			float age = (float) (now - w.born);
			float up = Mth.clamp(age / rise, 0f, 1f);
			up = 1f - (1f - up) * (1f - up);
			float alive = 1f;
			if (w.closed >= 0) {
				alive = 1f - Mth.clamp((float) (now - w.closed) / fall, 0f, 1f);
				if (alive <= 0f) {
					it.remove();
					continue;
				}
			} else if (now - w.heard > 100) {
				// out of reach of its updates: it is gone as far as this client knows
				it.remove();
				continue;
			}
			float top = w.height * up * (0.25f + 0.75f * alive);
			float fade = Math.min(1f, alive * 1.6f);
			pose.pushPose();
			pose.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
			float cx = (float) (cam.x - w.x), cz = (float) (cam.z - w.z);
			float time = (float) now;
			int glow = scale(0x4FA8FF, 0.5f * fade);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER),
					(p, buffer) -> sheet(p, buffer, w, top, segments, bands, time, cx, cz, 0xCFEAFF, opacity * fade, false));
			collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(WATER),
					(p, buffer) -> sheet(p, buffer, w, top, segments, bands, time, cx, cz, glow, 1f, true));
			pose.popPose();
		}
	}

	/**
	 * The wall's sheet: {@code segments} columns round the ring, {@code bands} rows from its foot to its crest. The
	 * columns go out from the farthest to the nearest as the camera sees them. {@code both}: each face twice, for a
	 * render type that hides faces turned away.
	 */
	private static void sheet(PoseStack.Pose p, VertexConsumer buffer, Wall w, float top, int segments, int bands, float time, float cx, float cz,
			int rgb, float alpha, boolean both) {
		long[] order = new long[segments];
		for (int s = 0; s < segments; s++) {
			double a = (s + 0.5) * Math.PI * 2 / segments;
			float dx = (float) Math.cos(a) * w.radius - cx, dz = (float) Math.sin(a) * w.radius - cz;
			order[s] = (long) Float.floatToIntBits(dx * dx + dz * dz) << 32 | s;
		}
		java.util.Arrays.sort(order);
		float around = (float) (Math.PI * 2 * w.radius);
		for (int o = segments - 1; o >= 0; o--) {
			int s = (int) (order[o] & 0xFFFFFFFFL);
			for (int b = 0; b < bands; b++) {
				for (int pass = 0; pass < (both ? 2 : 1); pass++) {
					for (int k = 0; k < 4; k++) {
						int q = pass == 0 ? k : 3 - k;
						int si = s + (q == 1 || q == 2 ? 1 : 0), bi = b + (q >= 2 ? 1 : 0);
						double a = si * Math.PI * 2 / segments;
						float f = bi / (float) bands;
						// the crest is uneven and travels round; the whole sheet heaves in and out
						float crest = top * (1f + 0.07f * Mth.sin((float) a * 9f + time * 0.05f) + 0.04f * Mth.sin((float) a * 23f - time * 0.08f));
						float y = -w.depth + (crest + w.depth) * f;
						float r = w.radius + 1.6f * Mth.sin((float) a * 31f + f * 5f + time * 0.07f) + 0.9f * Mth.sin(f * 13f - time * 0.11f + (float) a * 7f);
						// see-through at the crest, where it breaks into spray
						float va = alpha * (f > 0.82f ? (1f - f) / 0.18f : 1f);
						int color = (int) (255 * Mth.clamp(va, 0f, 1f)) << 24 | (rgb & 0xFFFFFF);
						buffer.addVertex(p, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r).setColor(color)
								.setUv(si / (float) segments * around / 24f, -y / 24f + time * 0.012f).setOverlay(OverlayTexture.NO_OVERLAY)
								.setLight(WindModels.FULL_BRIGHT).setNormal(p, (float) -Math.cos(a), 0f, (float) -Math.sin(a));
					}
				}
			}
		}
	}

	private static int scale(int rgb, float f) {
		f = Math.max(0f, f);
		int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * f)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * f)), b = Math.min(255, (int) ((rgb & 0xFF) * f));
		return r << 16 | g << 8 | b;
	}
}
