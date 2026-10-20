package com.avatarbending.client.render;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.NpcVariant;

/**
 * Hostile benders: the player model (with its outer skin layer) and a generated skin per variant. As humanoid models
 * they get the same bending pose layer as players, and the same fire dagger, stone armour / fists and water layers.
 */
public class NpcRenderer extends HumanoidMobRenderer<BenderNpc, NpcRenderer.State, HumanoidModel<NpcRenderer.State>> {
	private static final Identifier[][] SKINS = new Identifier[NpcVariant.values().length][NpcVariant.SKINS];

	static {
		for (NpcVariant v : NpcVariant.values()) {
			for (int k = 0; k < NpcVariant.SKINS; k++) {
				SKINS[v.ordinal()][k] = AvatarBending.id("textures/entity/npc/" + v.id() + "_" + k + ".png");
			}
		}
	}

	public static class State extends HumanoidRenderState {
		NpcVariant variant = NpcVariant.FIRE;
		int skin;
	}

	public NpcRenderer(EntityRendererProvider.Context context) {
		super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
		addLayer(new DaggerLayer<>(this));
		addLayer(new EarthLayers<>(this));
		addLayer(new WaterLayers<>(this));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(BenderNpc entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.variant();
		state.skin = Math.floorMod(entity.skin(), NpcVariant.SKINS);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return SKINS[state.variant.ordinal()][state.skin];
	}
}
