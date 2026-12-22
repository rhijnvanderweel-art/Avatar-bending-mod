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
 * NPC benders: the player model (with its outer skin layer; slim arms for Hama) and the skins of their variant. As humanoid models
 * they get the same bending pose layer as players, and the same fire dagger, stone armour / fists and water layers.
 */
public class NpcRenderer extends HumanoidMobRenderer<BenderNpc, NpcRenderer.State, HumanoidModel<NpcRenderer.State>> {
	private static final Identifier[][] SKINS = new Identifier[NpcVariant.values().length][];

	static {
		for (NpcVariant v : NpcVariant.values()) {
			SKINS[v.ordinal()] = new Identifier[v.skins()];
			for (int k = 0; k < v.skins(); k++) {
				SKINS[v.ordinal()][k] = AvatarBending.id("textures/entity/npc/" + v.id() + "_" + k + ".png");
			}
		}
	}

	public static class State extends HumanoidRenderState {
		NpcVariant variant = NpcVariant.FIRE;
		int skin;
		boolean blessing;
		boolean away;
	}

	public NpcRenderer(EntityRendererProvider.Context context) {
		this(context, false);
	}

	/** Slim: the player model with 3-pixel arms (Hama). */
	public NpcRenderer(EntityRendererProvider.Context context, boolean slim) {
		super(context, new HumanoidModel<>(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER)), 0.5f);
		addLayer(new com.avatarbending.client.look.game.HandsLayer<>(this));
		addLayer(new DaggerLayer<>(this));
		addLayer(new FireBowLayer<>(this));
		addLayer(new EarthLayers<>(this));
		addLayer(new WaterLayers<>(this));
		addLayer(new BlessingLayer(this));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(BenderNpc entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.variant();
		state.skin = Math.floorMod(entity.skin(), entity.variant().skins());
		state.blessing = entity.showBlessing();
		state.away = entity.away();
	}

	/** Hama away from a full moon (decision 128) is not drawn at all. */
	@Override
	public void submit(State state, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
			net.minecraft.client.renderer.state.level.CameraRenderState camera) {
		if (state.away) return;
		super.submit(state, pose, collector, camera);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return SKINS[state.variant.ordinal()][state.skin];
	}
}
