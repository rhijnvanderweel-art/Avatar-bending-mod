package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.EarthBoulder;

/**
 * A boulder of the ground it was raised from (decision 131: round 22's smooth faceted rock looked wrong to the owner):
 * a rough lump of small real blocks of that ground, turf on top of earth where it came out of a lawn, stone where it
 * came out of stone, every boulder its own shape; it turns slowly while it floats, clods of it circling, and tumbles
 * while it flies or falls. Lit by the world.
 */
public class BoulderRenderer extends EntityRenderer<EarthBoulder, BoulderRenderer.State> {
	public static class State extends EntityRenderState {
		float size;
		int stage;
		int seed;
		int material;
		net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.ZERO;
	}

	public BoulderRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(EarthBoulder entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		state.stage = entity.state();
		state.seed = entity.getId();
		state.material = entity.material();
		state.at = entity.blockPosition();
	}

	@Override
	protected boolean affectedByCulling(EarthBoulder entity) {
		return entity.size() < 2.5f; // the Sky Crash boulder is much bigger than the entity box
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		boolean tumbling = s.stage == EarthBoulder.FLYING || s.stage == EarthBoulder.FALLING;
		pose.pushPose();
		pose.translate(0f, s.size * 0.5f, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(s.seed * 37f + t * (tumbling ? 9f : 1.2f)));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(s.seed * 11f + (tumbling ? t * 14f : 0f)));
		BlockCubes.Material top = EarthMaterial.top(s.material, s.at), body = EarthMaterial.body(s.material, s.at);
		int cells = Math.max(5, Math.round(s.size / 0.28f));
		BlockCubes.submit(collector, pose, VoxelRock.cubes(cells, s.seed, s.size, top, body), s.lightCoords);
		if (s.stage != EarthBoulder.FLYING && s.stage != EarthBoulder.FALLING) {
			// clods of it circling while it floats
			for (int k = 0; k < 3; k++) {
				double a = t * 0.12 + k * Math.PI * 2 / 3;
				float c = s.size * (0.09f + 0.03f * k);
				pose.pushPose();
				pose.translate((float) Math.cos(a) * s.size * 0.75f, s.size * 0.15f * (float) Math.sin(t * 0.2f + k), (float) Math.sin(a) * s.size * 0.75f);
				WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 6f + k * 50f));
				WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 4f + k * 30f));
				BlockCubes.submit(collector, pose, java.util.List.of(new BlockCubes.Cube(-c / 2, -c / 2, -c / 2, c, c, c, body, BlockCubes.ALL)),
						s.lightCoords);
				pose.popPose();
			}
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
