package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import com.avatarbending.entity.EarthWaveMount;

/**
 * The Earth Wave: a big wave of the ground itself, about four blocks wide, that its rider stands on (decision 131: the
 * owner found round 22's pile of lumpy rocks buggy and wrong). It is drawn with the real blocks of the ground it rolls
 * over, half a block each, standing on the world's own grid: in front of the rider they rise up out of the ground into a
 * crest that drops off steeply, under the rider they make a plateau, and behind they sink back into the ground along a
 * low tail, so the earth heaves up and settles as the wave passes rather than a heap sliding along. Its surface is torn
 * up: turf here and there over bare and broken earth (a mound of nothing but turf vanished into the lawn round it in
 * the first screenshots). A few clods of it keep tumbling over the crest; the dust is the wave's own effect.
 */
public class EarthWaveRenderer extends EntityRenderer<EarthWaveMount, EarthWaveRenderer.State> {
	/** The size of one of its blocks. */
	private static final float CELL = 0.5f;

	public static class State extends EntityRenderState {
		float height;
		float yaw;
		float speed;
		int material;
		double wx, wy, wz;
	}

	public EarthWaveRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(EarthWaveMount entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.height();
		state.yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.speed = (float) Math.sqrt(entity.driftX() * entity.driftX() + entity.driftZ() * entity.driftZ());
		state.material = entity.material();
		state.wx = Mth.lerp(partialTick, entity.xo, entity.getX());
		state.wy = Mth.lerp(partialTick, entity.yo, entity.getY());
		state.wz = Mth.lerp(partialTick, entity.zo, entity.getZ());
	}

	@Override
	protected boolean affectedByCulling(EarthWaveMount entity) {
		return false;
	}

	/**
	 * Height of the mound's surface at {@code z} (along, + = front) and {@code x} (across), relative to where the rider
	 * stands: a crest in front that rises above the rider's feet and drops off steeply, the plateau they stand on, and
	 * a long low tail behind.
	 */
	private static float profile(float z, float x) {
		float g;
		if (z >= 1.0f) {
			float f = (z - 1.0f) / 0.95f;
			g = 1.35f * Math.max(0f, 1f - f * f);
		} else if (z > 0.3f) {
			g = 1f + 0.35f * (z - 0.3f) / 0.7f;
		} else if (z > -0.8f) {
			g = 1f;
		} else {
			float f = (z + 0.8f) / 1.5f;
			g = (float) Math.exp(-f * f);
		}
		return g * (1f - 0.5f * (x / 2f) * (x / 2f));
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		int light = s.lightCoords;
		float grow = Math.min(1f, t / 6f);
		float h = s.height * grow;
		float churn = 0.03f + Math.min(0.6f, s.speed) * 0.1f;
		BlockPos at = BlockPos.containing(s.wx, s.wy, s.wz);
		BlockCubes.Material top = EarthMaterial.top(s.material, at), body = EarthMaterial.body(s.material, at);
		BlockCubes.Material torn = EarthMaterial.torn(s.material, at);
		double yaw = Math.toRadians(s.yaw);
		double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = Math.cos(yaw), rz = Math.sin(yaw);
		// the columns of the world's half-block grid under the wave, and how high each stands (relative to the wave's foot)
		int reach = 6;
		int baseI = (int) Math.floor(s.wx / CELL), baseK = (int) Math.floor(s.wz / CELL);
		int span = reach * 2 + 1;
		float[] tops = new float[span * span];
		for (int i = 0; i < span; i++) {
			for (int k = 0; k < span; k++) {
				double cx = (baseI + i - reach + 0.5) * CELL - s.wx, cz = (baseK + k - reach + 0.5) * CELL - s.wz;
				float lz = (float) (cx * fx + cz * fz), lx = (float) (cx * rx + cz * rz);
				int seed = (baseI + i) * 73856093 ^ (baseK + k) * 19349663;
				float g = profile(lz, lx);
				tops[i * span + k] = g <= 0.02f ? -1f : h * g + churn * (float) Math.sin(t * 0.7f + (seed & 63));
			}
		}
		java.util.List<BlockCubes.Cube> cubes = new java.util.ArrayList<>();
		for (int i = 0; i < span; i++) {
			for (int k = 0; k < span; k++) {
				float topY = tops[i * span + k];
				if (topY < 0.05f) continue;
				float x0 = (float) ((baseI + i - reach) * CELL - s.wx), z0 = (float) ((baseK + k - reach) * CELL - s.wz);
				// a stack of blocks from just under the ground up to the column's top, the top one the ground's own surface
				int n = (int) Math.ceil((topY + CELL) / CELL);
				for (int j = 0; j < n; j++) {
					float y1 = topY - j * CELL, y0 = y1 - CELL;
					int faces = j == 0 ? 0b10 : 0;
					// a side shows where the neighbouring column stands lower than this block's top
					if (side(tops, span, i, k - 1) < y1 - 0.01f) faces |= 1 << 2;
					if (side(tops, span, i, k + 1) < y1 - 0.01f) faces |= 1 << 3;
					if (side(tops, span, i - 1, k) < y1 - 0.01f) faces |= 1 << 4;
					if (side(tops, span, i + 1, k) < y1 - 0.01f) faces |= 1 << 5;
					if (faces == 0) continue;
					BlockCubes.Material m = body;
					if (j == 0) {
						// the churned surface: turf on four columns in ten, bare earth on four, broken earth on two
						int pick = Math.floorMod(((baseI + i) * 73856093) ^ ((baseK + k) * 19349663) ^ 0x5bd1e995, 10);
						m = pick < 4 ? top : pick < 8 ? body : torn;
					}
					cubes.add(new BlockCubes.Cube(x0, y0, z0, CELL, CELL, CELL, m, faces));
				}
			}
		}
		BlockCubes.submit(collector, pose, cubes, light);
		// clods tumbling forward over the crest
		float roll = t * (8f + Math.min(0.6f, s.speed) * 70f);
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
		for (int k = 0; k < 5; k++) {
			float x = (k - 2) * 0.75f + (rand(k + 90) - 0.5f) * 0.2f;
			float z = 2.0f + 0.25f * (float) Math.sin(roll * 0.05f + k);
			float size = 0.3f + rand(k + 60) * 0.15f;
			pose.pushPose();
			pose.translate(x, h * 1.1f * (1f - 0.12f * Math.abs(k - 2)), z);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(roll + k * 72f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 41f));
			BlockCubes.submit(collector, pose, java.util.List.of(new BlockCubes.Cube(-size / 2, -size / 2, -size / 2, size, size, size,
					k % 2 == 0 ? top : body, BlockCubes.ALL)), light);
			pose.popPose();
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}

	/** A neighbouring column's top, or under the ground outside the wave. */
	private static float side(float[] tops, int span, int i, int k) {
		if (i < 0 || k < 0 || i >= span || k >= span) return -1f;
		return tops[i * span + k];
	}

	/** A stable pseudo-random number in [0, 1) for a seed. */
	private static float rand(int seed) {
		int x = seed * 0x9E3779B1;
		x ^= x >>> 15;
		x *= 0x85EBCA77;
		x ^= x >>> 13;
		return (x & 0xFFFF) / 65536f;
	}
}
