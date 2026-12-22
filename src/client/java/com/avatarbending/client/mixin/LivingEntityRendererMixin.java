package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Benders;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.DustClouds;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.FrozenPoses;
import com.avatarbending.entity.StandingRide;

/**
 * Samples the entity's bending animation once per frame and stores it (and the public bender state) on the render state;
 * hides name tags inside dust clouds.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At("TAIL"))
	private void avatarbending$samplePose(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		// Deep Freeze: a frozen creature keeps the exact pose (and bending animation frame) it froze in
		FrozenPoses.apply(entity, state);
		// a creature possessed by Puppet Master is drawn where its bloodbender is, with no delay (decision 115)
		com.avatarbending.client.render.PossessedBodies.pin(entity, state, partialTick);
		long frozenAt = FrozenPoses.frozenAt(entity);
		if (state instanceof HumanoidRenderState humanoid) {
			state.setData(PoseLayer.POSE, frozenAt >= 0 ? PoseLayer.sampleAt(entity, frozenAt, 0f) : PoseLayer.sample(entity, partialTick));
			state.setData(DaggerLayer.PUBLIC, Benders.publicState(entity));
			// whose fists the hands layer notes (decision 139)
			state.setData(com.avatarbending.client.look.game.Hands.ENTITY, entity.getId());
			// Fire Daggers: how grown the blades are and where the playing animation points them (decision 125)
			state.setData(com.avatarbending.client.render.DaggerVisuals.SAMPLE,
					com.avatarbending.client.render.DaggerVisuals.sample(entity, Benders.publicState(entity), state.getData(PoseLayer.POSE), partialTick));
			// Fire Bow: the bow's phase and how long it has been in it (decision 121)
			state.setData(com.avatarbending.client.render.FireBowVisuals.SAMPLE,
					com.avatarbending.client.render.FireBowVisuals.sample(entity, Benders.publicState(entity), partialTick));
			// the open wind-staff glider, drawn on the body by GliderLayer (decision 122)
			state.setData(com.avatarbending.client.render.GliderVisuals.SAMPLE,
					com.avatarbending.client.render.GliderVisuals.sample(entity, Benders.publicState(entity), partialTick));
			// Fire Jet: lying along the flight like a flying hero (decision 134)
			state.setData(com.avatarbending.client.fire.FireJetPose.WEIGHT, com.avatarbending.client.fire.FireJetPose.weight(entity));
			// Stone Armor climbs up the body when it forms (decision 118)
			state.setData(com.avatarbending.client.render.EarthLayers.ARMOR_AGE, com.avatarbending.client.render.ShellGrowth.armorAge(entity, partialTick));
			// riding a Water Spout, a Crashing Wave or an Earth Wave: standing on it, not sitting (applied at the model, see
			// HumanoidModelMixin)
			boolean standing = entity.getVehicle() instanceof StandingRide;
			humanoid.setData(FrozenPoses.HUMANOID, FrozenPoses.humanoid(entity, standing));
			// gliding: the staff in hand is the open glider over the head, not a second staff (decision 115)
			if (humanoid.isFallFlying && Benders.publicState(entity).visual(com.avatarbending.item.WindStaffItem.GLIDE_VISUAL) != 0) {
				if (humanoid.rightHandItemStack.is(com.avatarbending.registry.ModItems.WIND_STAFF)) humanoid.rightHandItemState.clear();
				if (humanoid.leftHandItemStack.is(com.avatarbending.registry.ModItems.WIND_STAFF)) humanoid.leftHandItemState.clear();
			}
		}
		// seismic sense: whoever is felt through the ground shows their name (decision 115)
		if (com.avatarbending.client.earth.SeismicClient.felt(entity) && state.nameTag == null) {
			state.nameTag = entity.getDisplayName();
			state.nameTagAttachment = new net.minecraft.world.phys.Vec3(0, entity.getBbHeight(), 0);
		}
		// Dust Veil: no name tag inside a dust cloud (LivingEntityRenderer decides name tags itself, so this is the place)
		if (DustClouds.hidesName(entity)) {
			state.nameTag = null;
			state.scoreText = null;
		}
	}
}
