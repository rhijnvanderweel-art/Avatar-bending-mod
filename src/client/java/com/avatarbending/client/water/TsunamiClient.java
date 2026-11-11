package com.avatarbending.client.water;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.EarthVisualsRenderer;
import com.avatarbending.client.render.TsunamiRenderer;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.TsunamiEntity;
import com.avatarbending.net.Payloads;

/**
 * Ocean's Wrath's tsunamis as this client knows them (decision 122), from the server's {@link Payloads.Tsunami}
 * messages rather than from the entity: the wave is hundreds of blocks across, and vanilla stops tracking an entity once
 * its centre leaves the player's view distance, so a wave drawn from its entity vanished long before it was gone. Each
 * wave is moved on between messages, measures the ground under its columns itself (so its foot reaches down into gaps)
 * and is drawn in the world pass ({@link TsunamiRenderer#draw}). It also answers whether a point is inside the water,
 * for the murk of {@link TsunamiView}.
 */
public final class TsunamiClient {
	/** One wave: where it is (and was last tick), its shape and its columns. */
	public static final class Wave {
		final int id;
		double x, y, z, xo, yo, zo;
		/** Where the last message put it, when it came, and its age then. */
		double px, pz;
		float yaw, width, size, sizeO, packetSize;
		int life, age, packetAge;
		long heard;
		final float[] power = new float[TsunamiEntity.COLUMNS];
		final float[] gap = new float[TsunamiEntity.COLUMNS];

		Wave(int id) {
			this.id = id;
		}

		Vec3 dir() {
			double r = Math.toRadians(yaw);
			return new Vec3(-Math.sin(r), 0, Math.cos(r));
		}

		Vec3 right() {
			Vec3 d = dir();
			return new Vec3(-d.z, 0, d.x);
		}

		public float size() {
			return size;
		}

		float powerAt(double across) {
			double f = (across / Math.max(1.0, width * 0.96) + 0.5) * (TsunamiEntity.COLUMNS - 1);
			if (f <= 0) return power[0];
			if (f >= TsunamiEntity.COLUMNS - 1) return power[TsunamiEntity.COLUMNS - 1];
			int i = (int) f;
			return Mth.lerp((float) (f - i), power[i], power[i + 1]);
		}

		double aheadAt(double across) {
			double e = Math.min(1.0, Math.abs(across) / Math.max(1.0, width * 0.5));
			return 0.22 * (1 - e * e) * size;
		}

		/** As {@link TsunamiEntity#surface}: how high the water stands above the wave's level there (0 outside). */
		double surface(double along, double across) {
			ConfigTree.Section c = cfg();
			double h = size * powerAt(across);
			double back = c.d("backReach") * size, front = c.d("frontReach") * size;
			along -= aheadAt(across);
			if (Math.abs(across) > width * 0.5 || along > front || along < -back || h <= 0) return 0;
			if (along >= 0) return h;
			return h * Math.pow(1.0 + along / back, 0.6);
		}

		/** True if a point is under the water (or below the wave's level in a gap it fills, within its reach). */
		public boolean inside(Vec3 p) {
			Vec3 rel = p.subtract(x, y, z);
			Vec3 d = dir(), r = right();
			double along = rel.x * d.x + rel.z * d.z, across = rel.x * r.x + rel.z * r.z;
			double s = surface(along, across);
			return s > 0 && rel.y < s;
		}
	}

	private static final Map<Integer, Wave> WAVES = new HashMap<>();
	private static ClientLevel lastLevel;

	private TsunamiClient() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("abilities.water.oceans_wrath");
	}

	public static void onPacket(Payloads.Tsunami p) {
		Minecraft mc = Minecraft.getInstance();
		if (!p.alive()) {
			WAVES.remove(p.id());
			return;
		}
		Wave w = WAVES.get(p.id());
		boolean fresh = w == null;
		if (fresh) {
			w = new Wave(p.id());
			WAVES.put(p.id(), w);
		}
		w.px = p.x();
		w.pz = p.z();
		w.y = p.y();
		w.packetSize = p.size();
		w.packetAge = p.age();
		if (fresh) {
			w.x = w.xo = p.x();
			w.z = w.zo = p.z();
			w.yo = w.y;
			w.size = w.sizeO = p.size();
			w.age = p.age();
		}
		w.yaw = p.yaw();
		w.width = p.width();
		w.life = p.life();
		w.heard = mc.level == null ? 0 : mc.level.getGameTime();
		byte[] pw = p.power();
		for (int i = 0; i < TsunamiEntity.COLUMNS && i < pw.length; i++) w.power[i] = (pw[i] & 0xFF) / 255f;
	}

	/** The wave a point is inside, or null. */
	public static Wave around(Vec3 p) {
		for (Wave w : WAVES.values()) {
			if (w.size > 2f && w.inside(p)) return w;
		}
		return null;
	}

	/**
	 * Once per client tick: waves not heard of for {@code clientForgetTicks} are gone; the rest roll on from where the
	 * last message put them (it moves straight on at a steady speed, so the step between messages is smooth) and measure
	 * the ground.
	 */
	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level != lastLevel) {
			WAVES.clear();
			lastLevel = level;
		}
		if (level == null) return;
		double speed = cfg().d("speed");
		Iterator<Wave> it = WAVES.values().iterator();
		while (it.hasNext()) {
			Wave w = it.next();
			// the server says when a wave is gone; this only clears one it stopped hearing of (left its range, a long lag)
			if (level.getGameTime() - w.heard > cfg().i("clientForgetTicks")) {
				it.remove();
				continue;
			}
			long since = level.getGameTime() - w.heard;
			Vec3 d = w.dir();
			w.xo = w.x;
			w.yo = w.y;
			w.zo = w.z;
			w.sizeO = w.size;
			w.x = w.px + d.x * speed * since;
			w.z = w.pz + d.z * speed * since;
			w.size = w.packetSize;
			w.age = w.packetAge + (int) since;
			measure(level, w);
		}
	}

	/** How deep the ground lies below the wave's level under each column's crest (the water reaches down into it). */
	private static void measure(ClientLevel level, Wave w) {
		Vec3 d = w.dir(), r = w.right();
		for (int i = 0; i < TsunamiEntity.COLUMNS; i++) {
			double across = (i / (double) (TsunamiEntity.COLUMNS - 1) - 0.5) * w.width * 0.96;
			double px = w.x + d.x * w.aheadAt(across) + r.x * across, pz = w.z + d.z * w.aheadAt(across) + r.z * across;
			int bx = Mth.floor(px), bz = Mth.floor(pz);
			if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
			w.gap[i] = (float) Math.max(0.0, w.y - ground);
		}
	}

	/** Draws every wave this client knows of (the world pass; {@code pose} is at the camera). */
	public static void render(PoseStack pose, SubmitNodeCollector collector, Vec3 cam, float pt) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		for (Wave w : WAVES.values()) {
			float size = Mth.lerp(pt, w.sizeO, w.size);
			if (size < 1f) continue;
			double x = Mth.lerp(pt, w.xo, w.x), y = Mth.lerp(pt, w.yo, w.y), z = Mth.lerp(pt, w.zo, w.z);
			float age = w.age + pt;
			float phase = Math.min(1f, age / (Math.max(20, w.life) * 0.85f));
			// decision 125: the wave is far wider than anyone can see. Only the stretch within sight of the camera is
			// drawn, lit by the light where the camera's own stretch of it stands (its middle may be a thousand blocks off)
			Vec3 r = w.right();
			double across = (cam.x - x) * r.x + (cam.z - z) * r.z;
			double sight = mc.options.getEffectiveRenderDistance() * 16.0 + cfg().d("drawMargin");
			double half = w.width * 0.5;
			if (across - sight > half || across + sight < -half) continue;
			double near = Mth.clamp(across, -half, half);
			int light = EarthVisualsRenderer.lightAt(mc.level, new Vec3(x + r.x * near, y + Math.min(size, 20), z + r.z * near));
			pose.pushPose();
			pose.translate(x - cam.x, y - cam.y, z - cam.z);
			// the model's x runs the other way from right()
			TsunamiRenderer.draw(pose, collector, size, w.width, w.yaw, phase, age, w.power, w.gap, light, (float) (-(across + sight) / w.width),
					(float) (-(across - sight) / w.width));
			pose.popPose();
		}
	}

	public static void clear() {
		WAVES.clear();
	}
}
