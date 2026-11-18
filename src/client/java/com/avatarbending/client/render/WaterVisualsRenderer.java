package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.water.FrostBarrage;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.client.render.organic.WaterShapes;
import com.avatarbending.config.BendingConfig;

/**
 * Water drawn in world space from public visual flags: the Tide Shield in front of a bender, the ice spikes of Frost
 * Barrage floating around them, water gathering for a Crashing Wave, the glowing strings of Puppet Master, and blocks
 * of hacked ice around frozen creatures, modelled in Blender (one shared block for a full-moon freeze; decision 118). Plus short-lived shapes started by server
 * bursts: water flowing from its source to the hands, the lash of the Water Whip, the frost of Deep Freeze and the ring
 * marking where Icefall will land.
 */
public final class WaterVisualsRenderer {
	private static final int STREAM = 0;
	private static final int LASH = 1;
	private static final int FROST = 2;
	private static final int TARGET = 3;
	private static final int RING = 4;
	private static final int TENTACLE = 5;

	private record Transient(int kind, Vec3 pos, Vec3 dir, float size, float life, long start, int flags) {
	}

	private static final List<Transient> TRANSIENTS = new ArrayList<>();
	/** Shared ice blocks already drawn this frame (full-moon groups). */
	private static final Set<Integer> GROUPS_DRAWN = new HashSet<>();

	private WaterVisualsRenderer() {
	}

	// ------------------------------------------------------------------ starters (from Fx bursts)

	/** Water flowing from {@code from} along {@code toVector} to its end, over {@code life} ticks. */
	public static void stream(Vec3 from, Vec3 toVector, float life) {
		add(new Transient(STREAM, from, toVector, 1f, life, now(), 0));
	}

	/** The whip uncoils from the hand along {@code dir} to {@code reach} blocks; flags: 1 right arm, 2 left, 4 full moon, delay << 4. */
	public static void lash(Vec3 hand, Vec3 dir, float reach, int flags) {
		int delay = Math.max(1, flags >> 4);
		add(new Transient(LASH, hand, dir.normalize(), reach, delay + 7, now(), flags));
	}

	/** A line of frost from the hand to the target (Deep Freeze). */
	public static void frost(Vec3 from, Vec3 toVector) {
		add(new Transient(FROST, from, toVector, 1f, 10, now(), 0));
	}

	/** A ring of ice on the ground marking where Icefall lands. */
	public static void target(Vec3 pos, float radius, float life) {
		add(new Transient(TARGET, pos, Vec3.ZERO, radius, life, now(), 0));
	}

	/** An expanding ring of water (a fully charged wave, a shield bursting). */
	public static void ring(Vec3 pos, float radius, float life) {
		add(new Transient(RING, pos, Vec3.ZERO, radius, life, now(), 0));
	}

	/**
	 * Full-moon tentacles strike (decision 115): from the bender's arms (flags: 1 right, 2 left, 3 both) they arc out to
	 * {@code impact} and slap down, one tentacle from each arm; flags 8 is the spin, the two tentacles sweeping a circle
	 * {@code radius} wide around them.
	 * {@code fromBender} points from the bender's feet to the impact.
	 */
	public static void tentacles(Vec3 impact, Vec3 fromBender, float radius, int flags) {
		add(new Transient(TENTACLE, impact, fromBender, radius, 10, now(), flags));
	}

	private static void add(Transient t) {
		if (TRANSIENTS.size() > 64) TRANSIENTS.remove(0);
		TRANSIENTS.add(t);
	}

	private static long now() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}

	public static void clear() {
		TRANSIENTS.clear();
	}

	/** Called once per frame before the benders are drawn. */
	static void beginFrame() {
		GROUPS_DRAWN.clear();
	}

	// ------------------------------------------------------------------ per bender

	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt, boolean self) {
		int shield = pub.visual("water.tide_shield");
		if (shield != 0) shield(pose, c, e, shield, cam, pt, self);
		int barrage = pub.visual("water.frost_barrage");
		if (barrage != 0) barrage(pose, c, e, barrage % 100, barrage >= 100, cam, pt, self);
		int wave = pub.visual("water.crashing_wave");
		if (wave != 0) gather(pose, c, e, wave == 2, cam, pt);
		int puppet = pub.visual("blood.puppet_master");
		if (puppet != 0) strings(pose, c, e, puppet, cam, pt);
		int frozen = pub.visual("water.frozen");
		if (frozen != 0) frozen(pose, c, e, frozen, cam, pt, self);
		int cannon = pub.visual("water.water_cannon");
		if (cannon != 0 && !ClashRenderer.inClash(e)) cannon(pose, c, e, cannon, cam, pt, self);
	}

	/**
	 * Water Cannon (decision 115): while charging, a ball of water between the hands that shrinks and spins faster as it is
	 * pressed together; while firing, a straight jet as long as the server says, wrapped in spinning rings, foaming at
	 * its end. Value: 1-101 charge, 200 + 2 x length firing; +1000 at full moon.
	 */
	private static void cannon(PoseStack pose, SubmitNodeCollector c, LivingEntity e, int v, Vec3 cam, float pt, boolean self) {
		boolean moon = v >= 1000;
		int k = v % 1000;
		var cfg = BendingConfig.get().section("abilities.water.water_cannon");
		if (moon) cfg = cfg.variant("fullMoon");
		float t = e.tickCount + pt;
		Vec3 eye = e.getEyePosition(pt);
		Vec3 dir = e.getViewVector(pt);
		// decision 129: in first person the water gathers low in the view, between the hands, and the jet is drawn from a
		// little way out (it filled the middle of the view from right under the eye before)
		double viewYaw = Math.toRadians(e.getViewYRot(pt));
		Vec3 up = new Vec3(-Math.cos(viewYaw), 0, -Math.sin(viewYaw)).cross(dir);
		Vec3 hands = self ? eye.add(dir.scale(1.0)).add(up.scale(-0.5)) : eye.add(dir.scale(0.7)).add(0, -0.3, 0);
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(e.level(), e.position()));
		if (k < 200) {
			// decision 130: a heaving ball of water between the hands, streams of water spiralling up into it
			float charge = Math.max(0, k - 1) / 100f;
			float radius = (0.32f + 0.12f * charge) * (moon ? 1.5f : 1f) * (self ? 0.65f : 1f);
			WaterShapes.blob(c, pose, hands.subtract(cam), radius, 0.22f + 0.25f * charge, t * (1f + charge), e.getId(), self ? 0xB0 : 0xE6, light, true);
			int streams = self ? 2 : 3;
			for (int s = 0; s < streams; s++) {
				Vec3[] pts = new Vec3[9];
				float[] radii = new float[9];
				for (int i = 0; i <= 8; i++) {
					float u = i / 8f;
					double a = s * Math.PI * 2 / streams + u * 3.2 + t * 0.32;
					double rr = (1.15 - charge * 0.3) * (1 - u) + radius * 0.6 * u;
					pts[i] = hands.add(Math.cos(a) * rr, -1.1 * (1 - u) * (1 - u), Math.sin(a) * rr).subtract(cam);
					radii[i] = 0.05f + 0.06f * u;
				}
				WaterShapes.tube(c, pose, pts, radii, t * 2f, self ? 0x90 : 0xC8, light, false);
			}
			return;
		}
		double length = (k - 200) / 2.0;
		float radius = cfg.f("radius");
		Vec3 from = hands;
		if (self && length > 1.4) {
			// its own bender sees it leave the hands and widen as it goes, not a pipe round their eye
			from = hands.add(dir.scale(1.2));
			length -= 1.2;
		}
		// decision 130: a churning jet (its radius swells and shudders along it), a spiral of water wound round it and a
		// head of white foam where it ends
		int n = Math.max(6, (int) (length * 2.5));
		Vec3[] axis = new Vec3[n + 1];
		float[] radii = new float[n + 1];
		float pulse = 1f + 0.08f * Mth.sin(t * 1.7f);
		for (int i = 0; i <= n; i++) {
			float u = i / (float) n;
			axis[i] = from.add(dir.scale(length * u)).subtract(cam);
			radii[i] = radius * pulse * (1f + 0.18f * Mth.sin(u * 12f - t * 1.3f) + 0.1f * Mth.sin(u * 29f + t * 2.1f)) * (0.8f + 0.2f * Math.min(1f, u * 6f));
		}
		WaterShapes.tube(c, pose, axis, radii, t * 3f, self ? 0xC0 : 0xF0, WindModels.FULL_BRIGHT, true);
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 lift = side.cross(dir).normalize();
		int m = Math.max(8, (int) (length * 6));
		Vec3[] spiral = new Vec3[m + 1];
		float[] thin = new float[m + 1];
		for (int i = 0; i <= m; i++) {
			double d = length * i / m;
			double a = d * 2.2 - t * 0.6;
			spiral[i] = from.add(dir.scale(d)).add(side.scale(Math.cos(a) * radius * 1.45)).add(lift.scale(Math.sin(a) * radius * 1.45)).subtract(cam);
			thin[i] = radius * 0.22f;
		}
		if (!self || length > 2) WaterShapes.tube(c, pose, spiral, thin, t * 4f, 0xA0, WindModels.FULL_BRIGHT, false);
		WaterShapes.foamBall(c, pose, from.add(dir.scale(length)).subtract(cam), radius * 2.2f, t, e.getId(), 0xD8, WindModels.FULL_BRIGHT);
	}

	private static Vec3 lerpPos(Entity e, float pt) {
		return new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
	}

	/** Tide Shield: a dome of water in front of the bender, following their aim; more ragged and see-through as it wears. */
	private static void shield(PoseStack pose, SubmitNodeCollector c, LivingEntity e, int v, Vec3 cam, float pt, boolean self) {
		boolean full = v % 10 == 2;
		int wear = v / 10;
		var cfg = BendingConfig.get().section("abilities.water.tide_shield");
		if (full) cfg = cfg.variant("fullMoon");
		float radius = cfg.f("radius");
		Vec3 eye = e.getEyePosition(pt);
		Vec3 center = eye.add(e.getViewVector(pt).scale(cfg.d("distance"))).add(0, -0.3, 0).subtract(cam);
		float t = e.tickCount + pt;
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(e.level(), center.add(cam)));
		int alpha = Math.max(40, (self ? 120 : 210) - wear * 30);
		float ragged = Math.min(0.35f, wear * 0.12f);
		// decision 130: a lens of water bulging towards the threat, rings rippling out over it, a rolling rim of foam
		pose.pushPose();
		pose.translate(center.x, center.y, center.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-e.getViewYRot(pt)));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(e.getViewXRot(pt)));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees((t * 3f) % 360f));
		float wobble = 1f + 0.03f * (float) Math.sin(t * 0.5f);
		float r = radius * wobble;
		c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FLOW), (pp, b) ->
				com.avatarbending.client.render.organic.Organic.lens(pp, b, r, radius * 0.28f, 0.06f, ragged, t, 10, 28, alpha << 24 | 0xFFFFFF, 0f,
						Vec3.ZERO, light));
		c.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FOAM), (pp, b) ->
				com.avatarbending.client.render.organic.Organic.lens(pp, b, r * 1.02f, radius * 0.3f, 0.09f, ragged, t * 1.6f, 6, 24,
						(int) (alpha * 0.45f) << 24 | 0xFFFFFF, 0f, Vec3.ZERO, light));
		int n = 32;
		Vec3[] rim = new Vec3[n + 1];
		float[] rr = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = 2 * Math.PI * i / n;
			float tear = 1f - ragged * (0.5f + 0.5f * Mth.sin((float) (a * 7 + t * 0.13)));
			rim[i] = new Vec3(Math.cos(a) * r * tear, Math.sin(a) * r * tear, 0.02);
			rr[i] = 0.07f + 0.03f * Mth.sin((float) (a * 5 + t * 0.4));
		}
		c.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FOAM), (pp, b) ->
				com.avatarbending.client.render.organic.Organic.tube(pp, b, rim, rr, 6, 1f, 0.6f, -t * 0.05f, (int) (alpha * 0.9f) << 24 | 0xFFFFFF,
						0f, Vec3.ZERO, light));
		pose.popPose();
	}

	/** Frost Barrage: the spikes floating around the bender's chest and head, all pointing where they look. */
	private static void barrage(PoseStack pose, SubmitNodeCollector c, LivingEntity e, int n, boolean big, Vec3 cam, float pt, boolean self) {
		double time = e.level().getGameTime() + (double) pt;
		float spin = (float) (time % 3600.0);
		float yaw = e.getViewYRot(pt);
		Vec3 at = lerpPos(e, pt);
		float size = big ? 1.9f : 1f;
		EntityRenderState st = state(spin);
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(e.level(), at.add(0, 1, 0)));
		for (int i = 0; i < n; i++) {
			Vec3 p = FrostBarrage.orbit(e, i, n, time, big, yaw).subtract(e.position()).add(at);
			if (self && p.distanceToSqr(e.getEyePosition(pt)) < 0.4) continue; // keep the view clear
			Vec3 rel = p.subtract(cam);
			pose.pushPose();
			pose.translate(rel.x, rel.y, rel.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(e.getViewXRot(pt)));
			WindModels.rotate(pose, Axis.ZP.rotationDegrees((spin * 4f + i * 50f) % 360f));
			float s = size * 0.55f;
			pose.translate(0f, 0f, -0.6f * s);
			// decision 130: a real crystal of ice, six flat faces and long points, not a box
			WaterShapes.crystal(c, pose, 1.25f * s, 0.15f * s, self ? 0xA8 : 0xE6, light);
			pose.popPose();
		}
	}

	/** Crashing Wave charging: water swirling up around the bender's legs, a bright surge once fully charged. */
	private static void gather(PoseStack pose, SubmitNodeCollector c, LivingEntity e, boolean full, Vec3 cam, float pt) {
		float t = e.tickCount + pt;
		Vec3 feet = lerpPos(e, pt);
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(e.level(), e.position()));
		// decision 130: ribbons of water spiralling up round the legs, faster and higher once the wave is full
		int bands = full ? 3 : 2;
		for (int k = 0; k < bands; k++) {
			int n = 28;
			Vec3[] pts = new Vec3[n + 1];
			float[] radii = new float[n + 1];
			float w = (full ? 1.15f : 0.85f) - k * 0.15f;
			float spin = (0.22f + 0.06f * k) * (k % 2 == 0 ? 1 : -1);
			for (int i = 0; i <= n; i++) {
				float u = i / (float) n;
				double a = u * Math.PI * 3 + t * spin + k * 2.1;
				pts[i] = feet.add(Math.cos(a) * w, 0.12 + k * 0.32 + u * (full ? 0.9 : 0.55), Math.sin(a) * w).subtract(cam);
				radii[i] = (full ? 0.13f : 0.1f) * Mth.sin(u * (float) Math.PI) + 0.02f;
			}
			WaterShapes.tube(c, pose, pts, radii, t * 2f, full ? 0xE8 : 0xB8, light, true);
		}
	}

	/** Puppet Master: glowing strings from the bender's hands to the head, hands and feet of the creature they control. */
	private static void strings(PoseStack pose, SubmitNodeCollector c, LivingEntity e, int targetId, Vec3 cam, float pt) {
		Entity target = e.level().getEntity(targetId);
		if (target == null) return;
		float t = e.tickCount + pt;
		Vec3 tp = lerpPos(target, pt);
		float h = target.getBbHeight();
		float w = target.getBbWidth();
		float yaw = target instanceof LivingEntity lt ? Mth.rotLerp(pt, lt.yBodyRotO, lt.yBodyRot) : target.getYRot();
		Vec3 side = sideOf(yaw);
		Vec3[] ends = {tp.add(0, h * 0.95, 0), tp.add(side.scale(w * 0.6)).add(0, h * 0.55, 0), tp.add(side.scale(-w * 0.6)).add(0, h * 0.55, 0),
				tp.add(side.scale(w * 0.25)).add(0, 0.1, 0), tp.add(side.scale(-w * 0.25)).add(0, 0.1, 0)};
		Vec3 bp = lerpPos(e, pt);
		Vec3 bside = sideOf(Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot));
		Vec3[] hands = {bp.add(bside.scale(0.45)).add(0, e.getBbHeight() * 0.72, 0), bp.add(bside.scale(-0.45)).add(0, e.getBbHeight() * 0.72, 0)};
		EntityRenderState st = state(t);
		for (int i = 0; i < ends.length; i++) {
			Vec3 from = hands[i % 2];
			Vec3 to = ends[i];
			// each string sags a little and trembles
			Vec3 mid = from.add(to).scale(0.5).add(0, -0.25 + 0.05 * Math.sin(t * 0.9 + i), 0);
			link(pose, c, st, from.subtract(cam), mid.subtract(cam), true);
			link(pose, c, st, mid.subtract(cam), to.subtract(cam), true);
		}
	}

	private static Vec3 sideOf(float yawDegrees) {
		double r = Math.toRadians(yawDegrees);
		return new Vec3(Math.cos(r), 0, Math.sin(r));
	}

	/** A block of ice around a frozen creature; full-moon groups share one big block. */
	private static void frozen(PoseStack pose, SubmitNodeCollector c, LivingEntity e, int group, Vec3 cam, float pt, boolean self) {
		AABB box;
		if (group >= 2) {
			if (!GROUPS_DRAWN.add(group)) return;
			box = null;
			for (Entity other : Minecraft.getInstance().level.entitiesForRendering()) {
				if (other instanceof LivingEntity le && Benders.publicState(le).visual("water.frozen") == group) {
					box = box == null ? le.getBoundingBox() : box.minmax(le.getBoundingBox());
				}
			}
			if (box == null) return;
		} else {
			box = e.getBoundingBox();
		}
		Vec3 center = box.getCenter().subtract(cam);
		float t = e.tickCount + pt;
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(e.level(), box.getCenter()));
		float pad = group >= 2 ? 1.25f : 1.18f;
		float sx = (float) box.getXsize() * pad + 0.15f, sy = (float) box.getYsize() * pad + 0.1f, sz = (float) box.getZsize() * pad + 0.15f;
		// decision 118: hacked ice modelled in Blender, grown out of the ground; tall for people, a block for the rest
		boolean tall = group < 2 && sy > 1.8f * Math.max(sx, sz);
		MeshAsset mesh = MeshAsset.get(tall ? FREEZE_TALL : FREEZE_WIDE);
		pose.pushPose();
		pose.translate(center.x, center.y, center.z);
		if (mesh != null) {
			pose.scale(sx, tall ? sy / 3f : sy, sz);
			float frame = Math.min(1f, ShellGrowth.freezeAge(e, pt) / FREEZE_GROW_TICKS) * (mesh.frames - 1);
			float alpha = self ? 0.7f : 1f;
			c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(FREEZE_TEXTURE),
					(p, buffer) -> mesh.submitSorted(p, buffer, frame, 0f, 0f, 0xFFFFFF, alpha, light));
		} else {
			pose.scale(sx, sy, sz);
			WaterModels.ice(c, WaterModels.iceBlock(), state(t), pose, light, (self ? 0x90 : 0xC8) << 24 | 0xFFFFFF);
		}
		pose.popPose();
	}

	private static final net.minecraft.resources.Identifier FREEZE_TALL = com.avatarbending.AvatarBending.id("models/mesh/freeze_tall.abm");
	private static final net.minecraft.resources.Identifier FREEZE_WIDE = com.avatarbending.AvatarBending.id("models/mesh/freeze_wide.abm");
	private static final net.minecraft.resources.Identifier FREEZE_TEXTURE = com.avatarbending.AvatarBending.id("textures/entity/water/freeze_ice.png");
	private static final float FREEZE_GROW_TICKS = 6f;

	/** A water (or blood) link between two points, made of the segment model stretched and turned to fit. */
	private static void link(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Vec3 a, Vec3 b, boolean blood) {
		Vec3 d = b.subtract(a);
		double len = d.length();
		if (len < 1e-3) return;
		pose.pushPose();
		pose.translate(a.x, a.y, a.z);
		float yaw = (float) Math.toDegrees(Math.atan2(d.x, d.z));
		float pitch = (float) Math.toDegrees(-Math.asin(d.y / len));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
		if (blood) {
			pose.scale(1f, 1f, (float) len);
			WaterModels.blood(c, WaterModels.thread(), st, pose, 0xC0FFFFFF);
		} else {
			pose.scale(1f, 1f, (float) (len / 0.5));
			WaterModels.water(c, WaterModels.segment(), st, pose, WindModels.FULL_BRIGHT, 0xE0FFFFFF);
		}
		pose.popPose();
	}

	// ------------------------------------------------------------------ transients

	static void transients(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam, ClientLevel level) {
		Iterator<Transient> it = TRANSIENTS.iterator();
		while (it.hasNext()) {
			Transient t = it.next();
			double age = now - t.start;
			float f = (float) (age / t.life);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			EntityRenderState st = state((float) age);
			switch (t.kind) {
				case STREAM -> stream(pose, c, st, t, f, cam, level);
				case LASH -> lash(pose, c, st, t, (float) age, cam, level);
				case FROST -> frostLine(pose, c, st, t, f, cam, level);
				case TARGET -> {
					// decision 130: a ring of ice crystals growing up out of the ground where the ice will fall
					int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(level, t.pos));
					float grow = Math.min(1f, f * 5f);
					int n = Math.max(8, (int) (t.size * 5));
					for (int j = 0; j < n; j++) {
						double a = j * Math.PI * 2 / n + age * 0.02;
						Vec3 rel = t.pos.add(Math.cos(a) * t.size, 0.02, Math.sin(a) * t.size).subtract(cam);
						pose.pushPose();
						pose.translate(rel.x, rel.y, rel.z);
						WindModels.rotate(pose, Axis.YP.rotationDegrees((float) Math.toDegrees(-a) + 90f));
						WindModels.rotate(pose, Axis.XP.rotationDegrees(-70f - (j % 3) * 6f));
						WaterShapes.crystal(c, pose, (0.45f + 0.2f * (j % 3)) * grow, 0.08f * grow, 0xC8, light);
						pose.popPose();
					}
				}
				case RING -> {
					// decision 130: a ring of water rolling outward, thinning as it goes
					float ease = 1f - (1f - f) * (1f - f);
					float r = 0.5f + ease * (t.size - 0.5f);
					int n = 40;
					Vec3[] ring = new Vec3[n + 1];
					float[] radii = new float[n + 1];
					for (int j = 0; j <= n; j++) {
						double a = j * Math.PI * 2 / n;
						ring[j] = t.pos.add(Math.cos(a) * r, 0.12 * (1 - f) + 0.05 * Math.sin(a * 6 + age * 0.5), Math.sin(a) * r).subtract(cam);
						radii[j] = 0.22f * (1f - f) + 0.04f;
					}
					WaterShapes.tube(c, pose, ring, radii, (float) age * 3f, (int) (220 * (1f - f)), EarthVisualsRenderer.lightAt(level, t.pos), true);
				}
				case TENTACLE -> tentacleStrike(pose, c, st, t, f, cam);
				default -> {
				}
			}
		}
	}

	/** Water flowing along an arc from its source to the bender: a snake of links whose head runs ahead of its tail. */
	private static void stream(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Transient t, float f, Vec3 cam, ClientLevel level) {
		float head = Math.min(1f, f * 1.6f);
		float tail = Math.max(0f, f * 1.6f - 0.6f);
		if (head <= tail) return;
		// decision 130: one smooth rope of water running along the arc, thick in its middle, its head a drop
		int n = 14;
		Vec3[] pts = new Vec3[n + 1];
		float[] radii = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float u = tail + (head - tail) * i / n;
			pts[i] = arc(t.pos, t.dir, u).subtract(cam);
			float w = i / (float) n;
			radii[i] = 0.05f + 0.09f * Mth.sin(w * (float) Math.PI) + (i == n ? 0.03f : 0f);
		}
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(level, t.pos));
		WaterShapes.tube(c, pose, pts, radii, st.ageInTicks * 3f, 0xE0, light, true);
		WaterShapes.blob(c, pose, pts[n], 0.11f, 0.3f, st.ageInTicks, (int) t.start, 0xE0, light, false);
	}

	private static Vec3 arc(Vec3 from, Vec3 vec, float u) {
		double lift = Math.min(2.0, vec.length() * 0.3);
		return from.add(vec.scale(u)).add(0, Math.sin(u * Math.PI) * lift, 0);
	}

	/**
	 * The whip: from the hand it uncoils towards its full reach in a travelling S-wave, cracks at the tip, then pulls
	 * back in a few ticks.
	 */
	private static void lash(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Transient t, float age, Vec3 cam, ClientLevel level) {
		int delay = Math.max(1, t.flags >> 4);
		float out = age <= delay ? age / delay : 1f - (age - delay) / (t.life - delay);
		out = Mth.clamp(out, 0f, 1f);
		float ease = 1f - (1f - out) * (1f - out);
		float reach = t.size * ease;
		Vec3 dir = t.dir;
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		boolean left = (t.flags & 2) != 0;
		boolean moon = (t.flags & 4) != 0;
		// decision 130: one smooth rope of water uncoiling in a travelling S, tapering to a heavy drop at the tip that
		// cracks into foam at full reach
		int n = 20;
		Vec3[] pts = new Vec3[n + 1];
		float[] radii = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float u = i / (float) n;
			double wave = Math.sin(u * Math.PI * 2 - age * 1.1) * 0.35 * (1 - u * 0.6) * (1 - ease * 0.7);
			pts[i] = t.pos.add(dir.scale(reach * u)).add(side.scale(wave * (left ? -1 : 1))).add(up.scale(Math.sin(u * Math.PI) * 0.25)).subtract(cam);
			radii[i] = (moon ? 0.2f : 0.15f) * (1f - 0.7f * u) + 0.02f;
		}
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(EarthVisualsRenderer.lightAt(level, t.pos));
		WaterShapes.tube(c, pose, pts, radii, age * 4f, 0xE8, light, true);
		WaterShapes.blob(c, pose, pts[n], moon ? 0.14f : 0.1f, 0.35f, age * 2f, (int) t.start, 0xE8, light, false);
		float crack = 1f - Math.abs(age - delay) / 2f;
		if (crack > 0f) WaterShapes.foamBall(c, pose, pts[n], 0.18f + 0.3f * (1f - crack), age, (int) t.start, (int) (230 * crack), light);
	}

	/**
	 * The local player's own full-moon tentacle strike for their first-person arm (decision 131): how far out it is
	 * (0 to 1) and how far it reaches, or null when that arm strikes nothing now or the view is not first person. In first
	 * person the strike is the tentacle on their own arm stretching out to the crosshair ({@code WaterLayers}); drawn from
	 * the body as others see it, it seemed to come out of the arm, not the whip.
	 */
	public static float[] firstPersonStrike(boolean rightArm) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || !mc.options.getCameraType().isFirstPerson()) return null;
		double now = mc.level.getGameTime() + (double) mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		for (Transient t : TRANSIENTS) {
			if (t.kind != TENTACLE || (t.flags & 8) != 0 || (t.flags & (rightArm ? 1 : 2)) == 0 || !ownStrike(t)) continue;
			float f = (float) ((now - t.start) / t.life);
			if (f < 0f || f >= 1f) continue;
			return new float[] {strikeOut(f), (float) Math.max(1.5, t.pos.distanceTo(mc.player.getEyePosition()))};
		}
		return null;
	}

	/** A strike's tentacle: out in three ticks, a moment on the target, back in four. */
	private static float strikeOut(float f) {
		return Mth.clamp(f < 0.3f ? f / 0.3f : f < 0.6f ? 1f : 1f - (f - 0.6f) / 0.4f, 0f, 1f);
	}

	/** True if a tentacle strike is the local player's own, seen in first person (its slap starts at its bender's feet). */
	private static boolean ownStrike(Transient t) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.options.getCameraType().isFirstPerson() && t.pos.subtract(t.dir).distanceToSqr(mc.player.position()) < 2.25;
	}

	/** One strike of the full-moon tentacles (see {@link #tentacles}). */
	private static void tentacleStrike(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Transient t, float f, Vec3 cam) {
		// decision 131: the local player's own arm strikes are drawn from the tentacles on their first-person arms
		if ((t.flags & 8) == 0 && ownStrike(t)) return;
		float out = strikeOut(f);
		Vec3 feet = t.pos.subtract(t.dir);
		Vec3 flat = new Vec3(t.dir.x, 0, t.dir.z);
		Vec3 fwd = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
		Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
		Vec3 chest = feet.add(0, 1.3, 0);
		if ((t.flags & 8) != 0) {
			// the spin: the two tentacles (one from each arm, round 21) sweeping round at their full length
			double turn = f * Math.PI * 2;
			for (int k = 0; k < 2; k++) {
				double a = turn + k * Math.PI;
				Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
				Vec3 tip = chest.add(dir.scale(t.size * out)).add(0, -0.4, 0);
				arc(pose, c, st, chest.add(dir.scale(0.4)), tip, 0.6 * out, cam, 0.34f);
			}
			return;
		}
		for (int side = 0; side < 2; side++) {
			boolean rightArm = side == 0;
			if ((t.flags & (rightArm ? 1 : 2)) == 0) continue;
			Vec3 hand = chest.add(right.scale(rightArm ? 0.4 : -0.4)).add(fwd.scale(0.3)).add(0, -0.15, 0);
			// one tentacle from each arm (round 21), a little to its own side of the target
			Vec3 target = t.pos.add(right.scale((rightArm ? 0.35 : -0.35) * t.size * 0.4));
			Vec3 tip = hand.add(target.subtract(hand).scale(out));
			arc(pose, c, st, hand, tip, hand.distanceTo(tip) * 0.25, cam, 0.48f);
		}
	}

	/** A tentacle as a chain of water from {@code a} to {@code b}, bowed up by {@code lift}, tapering towards its tip. */
	private static void arc(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Vec3 a, Vec3 b, double lift, Vec3 cam, float base) {
		// decision 130: a smooth tentacle of water, thick at the arm, a heavy drop at its tip
		int n = 16;
		Vec3[] pts = WaterShapes.arc(a, b, lift, n, cam);
		float[] radii = WaterShapes.taper(base * 0.5f, base * 0.2f, n);
		WaterShapes.tube(c, pose, pts, radii, st.ageInTicks * 4f, 0xE6, WindModels.FULL_BRIGHT, true);
		WaterShapes.blob(c, pose, pts[n], base * 0.3f, 0.3f, st.ageInTicks * 2f, n, 0xE6, WindModels.FULL_BRIGHT, false);
	}

	private static void thickLink(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Vec3 a, Vec3 b, float thickness) {
		Vec3 d = b.subtract(a);
		double len = d.length();
		if (len < 1e-3) return;
		pose.pushPose();
		pose.translate(a.x, a.y, a.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(d.x, d.z))));
		WindModels.rotate(pose, Axis.XP.rotationDegrees((float) Math.toDegrees(-Math.asin(d.y / len))));
		pose.scale(thickness / 0.2f, thickness / 0.2f, (float) (len / 0.5));
		WaterModels.water(c, WaterModels.segment(), st, pose, WindModels.FULL_BRIGHT, 0xE6FFFFFF);
		pose.popPose();
	}

	/** Deep Freeze: frost racing from the hand to the target as a line of small ice shards. */
	private static void frostLine(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Transient t, float f, Vec3 cam, ClientLevel level) {
		// decision 130: a line of ice crystals shooting out of the line from the hand to the target, as frost grows
		int n = Math.max(4, (int) (t.dir.length() * 3));
		int shown = (int) (n * Math.min(1f, f * 2.5f));
		for (int i = 0; i < shown; i++) {
			Vec3 p = t.pos.add(t.dir.scale(i / (double) n)).subtract(cam);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(i * 73f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(-60f + (i * 41f) % 120f));
			float grow = Math.min(1f, (f * 2.5f * n - i) / 2f);
			WaterShapes.crystal(c, pose, (0.35f + 0.25f * ((i * 7) % 3) / 2f) * grow * (1f - f * 0.5f), 0.07f * grow, 0xE0, WindModels.FULL_BRIGHT);
			pose.popPose();
		}
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}
}
