package com.avatarbending.client.render;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.spirit.AvatarSpirit;

/**
 * The spirits of Avatars Roku and Kyoshi (decision 115): the player model wearing a washed-out, see-through copy of
 * their skin ({@code textures/entity/npc/<name>_spirit.png}), drawn glowing and translucent and bobbing gently in the
 * air. Only avatars are ever sent the entity, so only they see it.
 */
public class AvatarSpiritRenderer extends HumanoidMobRenderer<AvatarSpirit, AvatarSpiritRenderer.State, HumanoidModel<AvatarSpiritRenderer.State>> {
	private static final Identifier ROKU = AvatarBending.id("textures/entity/npc/roku_spirit.png");
	private static final Identifier KYOSHI = AvatarBending.id("textures/entity/npc/kyoshi_spirit.png");

	public static class State extends HumanoidRenderState {
		int variant;
	}

	public AvatarSpiritRenderer(EntityRendererProvider.Context context) {
		super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0f);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(AvatarSpirit entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.variant();
		// a slow float up and down
		state.y += 0.12 * Math.sin(state.ageInTicks * 0.06);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return state.variant == AvatarSpirit.KYOSHI ? KYOSHI : ROKU;
	}

	@Override
	protected RenderType getRenderType(State state, boolean bodyVisible, boolean translucent, boolean glowing) {
		return RenderTypes.entityTranslucentEmissive(getTextureLocation(state));
	}
}
