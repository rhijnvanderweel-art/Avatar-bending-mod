package com.avatarbending.client.fx;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.FireModels;
import com.avatarbending.client.render.WindModels;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * What everyone around sees of the sanctuary doors' cutscene (decision 118): two beams of air from the bender's hands
 * into the mouths of the doors' two great bronze horns, the wind racing up through the horns round the emblem (a
 * bright head with a glowing trail along each horn, the path read from
 * {@code models/mesh/sanctuary_door_horns.json}, written by {@code tools/blender/build_cutscenes.py} from the door
 * model), the clasp at the top springing open in a burst of air, and the three blue swirls flashing. The timing is
 * {@code world.sanctuary.door*}; the server's burst carries the doorway, which way is out, and the bender.
 */
public final class SanctuaryDoorFx {
	private static final Random RANDOM = new Random();

	/** One cutscene at a door: the middle of the doorway's floor, out of the sanctuary, the visitor's right. */
	private record Scene(Vec3 centre, Vec3 out, Vec3 right, long start, int ticks, int bender) {
		Vec3 world(double x, double y, double z) {
			return centre.add(right.scale(x)).add(0, y, 0).add(out.scale(z));
		}
	}

	/** The horns in door-local blocks (x the visitor's right, y up from the floor, z out), each from mouth to clasp. */
	private record Horns(double face, double[][][] paths, double[] clasp, double[][] swirls) {
	}

	private static final List<Scene> SCENES = new ArrayList<>();
	private static Horns horns;
	private static boolean hornsLoaded;

	private SanctuaryDoorFx() {
	}

	public static void register() {
		FxPlayer.register("sanctuary.door_blast", SanctuaryDoorFx::start);
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("world.sanctuary");
	}

	private static void start(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 out = new Vec3(fx.dx(), 0, fx.dz());
		out = out.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : out.normalize();
		Vec3 right = new Vec3(out.z, 0, -out.x);
		if (SCENES.size() > 4) SCENES.remove(0);
		SCENES.add(new Scene(new Vec3(fx.x(), fx.y(), fx.z()), out, right, level.getGameTime(), Math.max(1, (int) fx.scale()), fx.seed()));
	}

	// ------------------------------------------------------------------ the horns

	private static Horns horns() {
		if (hornsLoaded) return horns;
		hornsLoaded = true;
		try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(AvatarBending.id("models/mesh/sanctuary_door_horns.json"))) {
			JsonObject json = JsonParser.parseReader(in).getAsJsonObject();
			JsonArray hs = json.getAsJsonArray("horns");
			double[][][] paths = new double[hs.size()][][];
			for (int h = 0; h < paths.length; h++) paths[h] = rows(hs.get(h).getAsJsonArray());
			JsonArray c = json.getAsJsonArray("clasp");
			horns = new Horns(json.get("face").getAsDouble(), paths, new double[] {c.get(0).getAsDouble(), c.get(1).getAsDouble()},
					rows(json.getAsJsonArray("swirls")));
		} catch (IOException | RuntimeException e) {
			AvatarBending.LOGGER.warn("Could not read the sanctuary door horns: {}", e.toString());
			// a rough stand-in: from low on each side up round the emblem to the top
			horns = new Horns(0.5, new double[][][] {
					{{-3.1, 3.1}, {-3.0, 4.6}, {-2.6, 5.8}, {-2.0, 7.9}, {-1.0, 8.8}, {0, 9.1}},
					{{3.1, 3.1}, {3.0, 4.6}, {2.6, 5.8}, {2.0, 7.9}, {1.0, 8.8}, {0, 9.1}}},
					new double[] {0, 9.1}, new double[][] {{-1, 7.2, 0.78}, {1, 7.2, 0.78}, {0, 5.4, 0.78}});
		}
		return horns;
	}

	private static double[][] rows(JsonArray a) {
		double[][] out = new double[a.size()][];
		for (int i = 0; i < out.length; i++) {
			JsonArray r = a.get(i).getAsJsonArray();
			out[i] = new double[r.size()];
			for (int k = 0; k < r.size(); k++) out[i][k] = r.get(k).getAsDouble();
		}
		return out;
	}

	/** The point {@code u} (0 the mouth, 1 the clasp) of the way along a horn, by length, and the direction there. */
	private static double[] along(double[][] path, double u) {
		double total = 0;
		for (int i = 1; i < path.length; i++) total += Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
		double want = Mth.clamp(u, 0, 1) * total;
		for (int i = 1; i < path.length; i++) {
			double seg = Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
			if (want <= seg || i == path.length - 1) {
				double f = seg < 1e-6 ? 0 : Math.min(1, want / seg);
				double dx = path[i][0] - path[i - 1][0], dy = path[i][1] - path[i - 1][1];
				double len = Math.max(1e-6, Math.hypot(dx, dy));
				return new double[] {path[i - 1][0] + dx * f, path[i - 1][1] + dy * f, dx / len, dy / len};
			}
			want -= seg;
		}
		return new double[] {path[0][0], path[0][1], 0, 1};
	}

	/** Where a bender's hand is while they blast the horn at {@code mouth}: their shoulder, along the arm towards it. */
	private static Vec3 hand(Scene s, Vec3 body, Vec3 mouth, int side) {
		Vec3 shoulder = body.add(0, 1.3, 0).add(s.right.scale(0.32 * side));
		Vec3 d = mouth.subtract(shoulder);
		return d.lengthSqr() < 1e-6 ? shoulder : shoulder.add(d.normalize().scale(0.68));
	}

	private static Vec3 body(ClientLevel level, Scene s, float pt) {
		Entity e = level.getEntity(s.bender);
		if (e == null) {
			double stand = BendingConfig.get().d("world.sanctuary.doorStand");
			return s.centre.add(s.out.scale(stand));
		}
		return new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
	}

	// ------------------------------------------------------------------ every tick: particles

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			SCENES.clear();
			return;
		}
		long now = level.getGameTime();
		ConfigTree.Section c = cfg();
		Horns h = horns();
		Iterator<Scene> it = SCENES.iterator();
		while (it.hasNext()) {
			Scene s = it.next();
			long t = now - s.start;
			if (t > s.ticks || t < -2) {
				it.remove();
				continue;
			}
			Vec3 body = body(level, s, 0f);
			int beamFrom = c.i("doorBeamTick"), beamTo = c.i("doorBeamEndTick");
			int flowFrom = c.i("doorFlowTick"), flowTicks = Math.max(1, c.i("doorFlowTicks"));
			for (int side = 0; side < h.paths.length; side++) {
				double[][] path = h.paths[side];
				int sign = path[0][0] < 0 ? -1 : 1;
				Vec3 mouth = s.world(path[0][0], path[0][1], h.face + 0.1);
				if (t >= beamFrom && t <= beamTo) {
					// the beam: wind streaks racing from the hand into the mouth, puffs swirling into it
					Vec3 from = hand(s, body, mouth, sign);
					Vec3 d = mouth.subtract(from);
					for (int k = 0; k < 3; k++) {
						Vec3 p = from.add(d.scale(RANDOM.nextDouble() * 0.9));
						Vec3 v = d.normalize().scale(0.55 + RANDOM.nextDouble() * 0.3);
						AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x, p.y, p.z, v.x, v.y, v.z);
					}
					double a = RANDOM.nextDouble() * Math.PI * 2;
					Vec3 ring = mouth.add(s.right.scale(Math.cos(a) * 0.45)).add(0, Math.sin(a) * 0.45, 0).add(s.out.scale(0.25));
					Vec3 in = mouth.subtract(ring).scale(0.25);
					AirClientFx.spawn(level, ModParticles.AIR_PUFF, ring.x, ring.y, ring.z, in.x, in.y, in.z);
				}
				if (t >= flowFrom && t <= flowFrom + flowTicks) {
					// the wind's head running up the horn, shedding streaks along it
					double u = ease((t - flowFrom) / (double) flowTicks);
					double[] at = along(path, u);
					Vec3 head = s.world(at[0], at[1], h.face + 0.12);
					Vec3 v = s.right.scale(at[2] * 0.3).add(0, at[3] * 0.3, 0).add(s.out.scale(0.02));
					for (int k = 0; k < 2; k++) {
						AirClientFx.spawn(level, ModParticles.WIND_STREAK, head.x, head.y, head.z, v.x, v.y, v.z);
					}
					double[] back = along(path, u - 0.06 - RANDOM.nextDouble() * 0.2);
					Vec3 trail = s.world(back[0], back[1], h.face + 0.15);
					AirClientFx.spawn(level, ModParticles.AIR_PUFF, trail.x, trail.y, trail.z, 0, 0.01, 0);
				}
			}
			if (t == c.i("doorUnlockTick")) {
				// the clasp springs: a burst of air out of the top of the doors
				Vec3 clasp = s.world(h.clasp[0], h.clasp[1], h.face + 0.2);
				for (int k = 0; k < 40; k++) {
					double a = k / 40.0 * Math.PI * 2;
					Vec3 v = s.right.scale(Math.cos(a) * 0.28).add(0, Math.sin(a) * 0.28, 0).add(s.out.scale(0.08 + RANDOM.nextDouble() * 0.1));
					AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, clasp.x, clasp.y, clasp.z, v.x, v.y, v.z);
				}
				AirClientFx.spawn(level, ModParticles.AIR_RING, clasp.x, clasp.y, clasp.z, s.out.x * 0.2, 0, s.out.z * 0.2);
				for (double[] sw : h.swirls) {
					Vec3 p = s.world(sw[0], sw[1], h.face);
					for (int k = 0; k < 8; k++) {
						AirClientFx.spawn(level, ModParticles.AIR_PUFF, p.x, p.y, p.z, r1(0.08) + s.out.x * 0.1, r1(0.08), r1(0.08) + s.out.z * 0.1);
					}
				}
			}
		}
	}

	private static double ease(double f) {
		f = Mth.clamp(f, 0, 1);
		return f * f * (3 - 2 * f);
	}

	private static double r1(double s) {
		return (RANDOM.nextDouble() * 2 - 1) * s;
	}

	// ------------------------------------------------------------------ every frame: the beams and the glow

	public static void render(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam) {
		if (SCENES.isEmpty()) return;
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		float pt = (float) (now - Math.floor(now));
		ConfigTree.Section cfg = cfg();
		Horns h = horns();
		float age = (float) (now % 24000.0);
		for (Scene s : SCENES) {
			double t = now - s.start;
			if (t < 0 || t > s.ticks) continue;
			Vec3 body = body(level, s, pt);
			double beamFrom = cfg.i("doorBeamTick"), beamTo = cfg.i("doorBeamEndTick");
			double flowFrom = cfg.i("doorFlowTick"), flowTicks = Math.max(1, cfg.i("doorFlowTicks"));
			double unlock = cfg.i("doorUnlockTick");
			float beamAlpha = (float) Math.min(Mth.clamp((t - beamFrom) / 3.0, 0, 1), Mth.clamp((beamTo - t) / 5.0, 0, 1));
			for (double[][] path : h.paths) {
				int sign = path[0][0] < 0 ? -1 : 1;
				Vec3 mouth = s.world(path[0][0], path[0][1], h.face + 0.1);
				if (beamAlpha > 0) beam(pose, c, hand(s, body, mouth, sign).subtract(cam), mouth.subtract(cam), beamAlpha, age);
				// the horn fills with wind behind the racing head, then the glow fades after the clasp springs
				double u = ease((t - flowFrom) / flowTicks);
				float fill = (float) Mth.clamp(1 - (t - unlock) / 24.0, 0, 1);
				if (t < flowFrom || fill <= 0) continue;
				for (double v = 0; v <= u; v += 0.035) {
					double[] at = along(path, v);
					float near = (float) Mth.clamp(1 - (u - v) / 0.25, 0.25, 1);
					glowBall(pose, c, s.world(at[0], at[1], h.face + 0.08).subtract(cam), 0.32f, 0xBFE8FF, 0.5f * near * fill, age);
				}
				if (t <= flowFrom + flowTicks) {
					double[] head = along(path, u);
					glowBall(pose, c, s.world(head[0], head[1], h.face + 0.15).subtract(cam), 0.7f, 0xFFFFFF, 0.9f, age);
				}
			}
			// the swirls flash as the clasp springs
			float flash = (float) Mth.clamp(1 - (t - unlock) / 26.0, 0, 1) * (float) Mth.clamp((t - unlock + 2) / 2.0, 0, 1);
			if (flash > 0) {
				for (double[] sw : h.swirls) disc(pose, c, s, s.world(sw[0], sw[1], h.face + 0.03).subtract(cam), (float) sw[2] * 2.1f, flash, age);
				disc(pose, c, s, s.world(h.clasp[0], h.clasp[1], h.face + 0.1).subtract(cam), 1.4f, flash, age);
			}
		}
	}

	private static EntityRenderState state(float age) {
		EntityRenderState st = new EntityRenderState();
		st.ageInTicks = age;
		return st;
	}

	/** A shaft of wind from {@code a} to {@code b} (camera-relative): a white core in a pale blue sheath, rings rushing along it. */
	private static void beam(PoseStack pose, SubmitNodeCollector c, Vec3 a, Vec3 b, float alpha, float age) {
		Vec3 d = b.subtract(a);
		float len = (float) d.length();
		if (len < 0.05f) return;
		Vec3 n = d.scale(1 / len);
		float yaw = (float) Math.toDegrees(Math.atan2(-n.x, n.z));
		float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(n.y, -1, 1)));
		EntityRenderState st = state(age);
		pose.pushPose();
		pose.translate(a.x, a.y, a.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-pitch));
		pose.pushPose();
		pose.translate(0, 0, len * 0.5f);
		pose.scale(0.22f, 0.22f, len);
		FireModels.glow(c, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0xFFFFFF, 0.95f * alpha);
		pose.scale(2.0f, 2.0f, 1.0f);
		FireModels.glow(c, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0x9FE0FF, 0.5f * alpha);
		pose.popPose();
		for (float z = 0.4f; z < len; z += 0.9f) {
			float at = z + (age * 0.7f) % 0.9f;
			if (at > len) continue;
			pose.pushPose();
			pose.translate(0, 0, at);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 40f + z * 50f));
			float r = (0.18f + 0.12f * at / len) / 0.5f;
			pose.scale(r, 0.6f, r);
			WindModels.submit(c, WindModels.ring(), st, pose, (int) (190 * alpha) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		pose.popPose();
	}

	private static void glowBall(PoseStack pose, SubmitNodeCollector c, Vec3 at, float size, int rgb, float strength, float age) {
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		pose.scale(size, size, size);
		FireModels.glow(c, WindModels.ball(), state(age), pose, WindModels.WIND_TEXTURE, rgb, strength);
		pose.popPose();
	}

	/** A flat glow on the face of the doors. */
	private static void disc(PoseStack pose, SubmitNodeCollector c, Scene s, Vec3 at, float size, float strength, float age) {
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-s.out.x, s.out.z));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		pose.scale(size, size, 0.08f);
		FireModels.glow(c, WindModels.ball(), state(age), pose, WindModels.WIND_TEXTURE, 0x8FD0FF, 0.85f * strength);
		pose.popPose();
	}

	public static void clear() {
		SCENES.clear();
	}
}
