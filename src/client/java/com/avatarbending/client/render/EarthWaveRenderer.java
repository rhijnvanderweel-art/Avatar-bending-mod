package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import com.avatarbending.entity.EarthWaveMount;

/**
 * The Earth Wave: a big wave of torn-up earth, about four blocks wide, that its rider stands on. Rough blocks of the
 * ground's own colour pile up into a plateau under the rider's feet and a crest in front of them that leans forward
 * over a steep front, where rocks keep tumbling over; behind, the wave trails off into a low tail. The mound bobs and churns as it rolls, faster
 * the faster it goes. Torn-up turf keeps its green top over brown earth.
 */
public class EarthWaveRenderer extends EntityRenderer<EarthWaveMount, EarthWaveRenderer.State> {
	private static final float STEP = 0.8f; // across

	public static class State extends EntityRenderState {
		float height;
		float yaw;
		float speed;
		int body;
		int top;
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
		BlockState ground = Block.stateById(entity.material());
		MapColor color = ground.isAir() ? MapColor.DIRT : ground.getMapColor(Minecraft.getInstance().level, BlockPos.ZERO);
		boolean turf = color == MapColor.GRASS || color == MapColor.PLANT;
		state.top = tint(color.col);
		state.body = tint(turf ? MapColor.DIRT.col : color.col);
	}

	/** The ground's colour, a little lighter so the rock texture under it stays readable. */
	private static int tint(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		r += (255 - r) / 4;
		g += (255 - g) / 4;
		b += (255 - b) / 4;
		return 0xFF000000 | r << 16 | g << 8 | b;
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
		float churn = 0.04f + Math.min(0.6f, s.speed) * 0.12f;

		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
		for (int row = 0; row < 7; row++) {
			float z = 1.9f - row * 0.7f;
			for (int col = 0; col < 5; col++) {
				float x = (col - 2) * STEP;
				int seed = row * 31 + col * 17;
				float top = h * profile(z, x) + churn * (float) Math.sin(t * 0.7f + seed);
				if (top < 0.05f) continue;
				float jx = (rand(seed) - 0.5f) * 0.18f;
				float jz = (rand(seed + 3) - 0.5f) * 0.18f;
				// a column of blocks from below the ground up to the surface; the top one in the turf colour
				int n = (int) Math.ceil((top + 0.5f) / 0.85f);
				// the crest's blocks lean forward, curling over the front
				float lean = z > 0.9f ? 28f : 0f;
				for (int k = 0; k < n; k++) {
					float y = top - 0.42f - k * 0.85f;
					float size = 0.82f + rand(seed + k * 5) * 0.18f - k * 0.04f;
					pose.pushPose();
					pose.translate(x + jx, y, z + jz);
					WindModels.rotate(pose, Axis.YP.rotationDegrees(rand(seed + k * 7) * 50f - 25f));
					WindModels.rotate(pose, Axis.XP.rotationDegrees(rand(seed + k * 11) * 24f - 12f + lean * (1f - k * 0.3f)));
					WindModels.rotate(pose, Axis.ZP.rotationDegrees(rand(seed + k * 13) * 24f - 12f));
					pose.scale(size, size, size);
					EarthModels.rock(collector, EarthModels.slab(), s, pose, light, k == 0 ? s.top : s.body);
					pose.popPose();
				}
			}
		}
		// the crest: rocks tumbling forward over the front of the mound
		float roll = t * (8f + Math.min(0.6f, s.speed) * 70f);
		for (int k = 0; k < 5; k++) {
			float x = (k - 2) * 0.75f + (rand(k + 90) - 0.5f) * 0.2f;
			float z = 2.05f + 0.25f * (float) Math.sin(roll * 0.05f + k);
			pose.pushPose();
			pose.translate(x, h * 0.95f * (1f - 0.12f * Math.abs(k - 2)), z);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(roll + k * 72f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 41f));
			float size = 0.55f + rand(k + 60) * 0.2f;
			pose.scale(size, size, size);
			EarthModels.rock(collector, EarthModels.chunk(), s, pose, light, s.body);
			pose.popPose();
		}
		// a skirt of dust where the mound tears out of the ground
		pose.pushPose();
		pose.translate(0f, 0.05f, -0.3f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees((t * 6f) % 360f));
		pose.scale(5.2f, 0.9f, 6.0f);
		EarthModels.dust(collector, WindModels.ring(), s, pose, light, 0x90FFFFFF);
		pose.popPose();
		pose.popPose();
		super.submit(s, pose, collector, camera);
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
