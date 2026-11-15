package com.avatarbending.client.render;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.npc.LostSoul;

/**
 * Draws a lost soul of the Fog of Lost Souls (decision 128) with one of its four skins: its head hangs, staring at the
 * ground, and now and then it twitches as if something else moves it; it shuffles with its arms hardly swinging.
 */
public class LostSoulRenderer extends HumanoidMobRenderer<LostSoul, LostSoulRenderer.State, HumanoidModel<LostSoulRenderer.State>> {
	private static final Identifier[] SKINS = new Identifier[LostSoul.VARIANTS];

	static {
		for (int k = 0; k < SKINS.length; k++) SKINS[k] = AvatarBending.id("textures/entity/npc/lost_soul_" + k + ".png");
	}

	public static class State extends HumanoidRenderState {
		int variant;
	}

	public LostSoulRenderer(EntityRendererProvider.Context context) {
		super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(LostSoul entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.variant();
		float t = entity.tickCount + partialTick;
		// the head hangs; every few seconds it jerks aside and back
		float twitch = (entity.getId() * 37 + (int) t) % 97 < 3 ? Mth.sin(t * 2.7f) * 18f : 0f;
		state.xRot = 52f + Mth.sin(t * 0.05f + entity.getId()) * 4f;
		state.yRot = Mth.sin(t * 0.031f + entity.getId() * 0.7f) * 8f + twitch;
		// a shuffle: the limbs hardly swing
		state.walkAnimationSpeed *= 0.45f;
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return SKINS[Math.floorMod(state.variant, SKINS.length)];
	}
}
