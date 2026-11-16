package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.npc.Spirit;

/**
 * Draws the wild spirits of the spirit wilds (decision 128) from their Blender meshes ({@code models/mesh/creatures.json},
 * {@code tools/blender/build_spirits.py}): the moving loop (walking for the stag and the crab, by how far they walked, so
 * their feet do not slide; floating, swimming or drifting for the others, by time) and, while one attacks, its attack
 * from the tick it began, so the blow is drawn on the frame the server lands it. Glow maps are added on top; the lantern
 * wisp is translucent light all through. Hurt, they flash red; dying, they sink and fade. Decision 129: the bog lurker
 * hidden in the water shows only its glow (eyes and lure) and keeps its dragging pose while it holds someone; the root
 * warden asleep stands still with dim eyes; the petal swarm has no body here (its moths are soft sprites).
 */
public class SpiritRenderer extends EntityRenderer<Spirit, SpiritRenderer.State> {
	public static class State extends EntityRenderState {
		Spirit.Kind kind = Spirit.Kind.WISP;
		float yaw, frame, attackFrame = -1f, hurt, death;
		/** Decision 129: the bog lurker under water (only its eyes and lure show), the root warden asleep. */
		boolean hidden;
	}

	/** Per kind: the moving loop, the attack, the texture, the glow map (or null), frames and ticks per frame, scale. */
	private record Look(Identifier loop, Identifier attack, Identifier texture, Identifier glow, int loopFrames, float loopTicks, int attackFrames,
			float attackTicks, float scale, float blocksPerLoop) {
	}

	private static Look look(Spirit.Kind kind) {
		String n = kind.id;
		Identifier tex = AvatarBending.id("textures/entity/" + n + "/" + n + ".png");
		Identifier glow = switch (kind) {
			case WISP, SERPENT, CRAB, LURKER, WARDEN -> AvatarBending.id("textures/entity/" + n + "/" + n + "_glow.png");
			default -> null;
		};
		return switch (kind) {
			case WISP -> new Look(mesh(n + "_idle"), mesh(n + "_attack"), tex, glow, 16, 2f, 8, 1f, 0.75f, 0f);
			case STAG -> new Look(mesh(n + "_walk"), mesh(n + "_attack"), tex, glow, 16, 1.5f, 10, 1f, 1.0f, 0.8f);
			case SERPENT -> new Look(mesh(n + "_swim"), mesh(n + "_attack"), tex, glow, 16, 1f, 10, 1f, 2.0f, 0f);
			case WATCHER -> new Look(mesh(n + "_idle"), mesh(n + "_attack"), tex, glow, 16, 2f, 10, 1f, 1.0f, 0f);
			case CRAB -> new Look(mesh(n + "_walk"), mesh(n + "_attack"), tex, glow, 16, 1f, 10, 1f, 1.0f, 0.6f);
			case LURKER -> new Look(mesh(n + "_idle"), mesh(n + "_attack"), tex, glow, 16, 2f, 10, 1f, 1.0f, 0f);
			case WARDEN -> new Look(mesh(n + "_walk"), mesh(n + "_attack"), tex, glow, 16, 1.5f, 10, 1f, 1.0f, 1.2f);
			// the swarm has no body: its moths are soft sprites (SpiritClientFx)
			case SWARM -> new Look(null, null, tex, null, 1, 1f, 1, 1f, 1.0f, 0f);
		};
	}

	private static Identifier mesh(String name) {
		return AvatarBending.id("models/mesh/" + name + ".abm");
	}

	private final Look look;

	public SpiritRenderer(EntityRendererProvider.Context context, Spirit.Kind kind) {
		super(context);
		this.look = look(kind);
		this.shadowRadius = kind == Spirit.Kind.SWARM ? 0f : kind.floats ? 0.3f : kind == Spirit.Kind.WARDEN ? 0.9f : 0.6f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Spirit entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.kind = entity.kind();
		state.yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
		float age = entity.tickCount + partialTick;
		if (look.blocksPerLoop > 0f) {
			// walkers: the loop follows the ground walked, so the feet stay planted
			float walked = entity.walkAnimation.position(partialTick) / 0.6f;
			state.frame = (walked / look.blocksPerLoop * look.loopFrames) % look.loopFrames;
			if (entity.walkAnimation.speed(partialTick) < 0.02f) state.frame = 0f;
		} else {
			state.frame = (age / look.loopTicks) % look.loopFrames;
		}
		state.attackFrame = entity.anim() == Spirit.ATTACK ? Math.min(look.attackFrames - 1, Math.max(0f, entity.level().getGameTime() - entity.animStart() + partialTick) / look.attackTicks)
				: -1f;
		// decision 129: the lurker keeps its dragging pose while it holds someone; a sleeping warden stands still
		if (entity.anim() == Spirit.HOLD) state.attackFrame = 6.5f + 0.5f * Mth.sin(age * 0.3f);
		state.hidden = entity.hidden();
		if (state.hidden && state.kind == Spirit.Kind.WARDEN) state.frame = 0f;
		state.hurt = entity.hurtTime > 0 ? entity.hurtTime / 10f : 0f;
		state.death = entity.deathTime > 0 ? Math.min(1f, (entity.deathTime + partialTick) / 20f) : 0f;
	}

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		boolean attacking = st.attackFrame >= 0f;
		MeshAsset mesh = look.loop == null ? null : MeshAsset.get(attacking ? look.attack : look.loop);
		if (mesh != null) {
			float frame = attacking ? st.attackFrame : st.frame;
			pose.pushPose();
			pose.translate(0f, -0.6f * st.death, 0f);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(-st.yaw));
			if (st.death > 0f) WindModels.rotate(pose, Axis.ZP.rotationDegrees(70f * st.death));
			pose.scale(look.scale, look.scale, look.scale);
			// a hit flashes it red
			int gb = (int) (255 - 160 * st.hurt);
			int tint = 0xFF0000 | gb << 8 | gb;
			float alpha = 1f - st.death;
			int light = st.lightCoords;
			boolean underWater = st.hidden && st.kind == Spirit.Kind.LURKER;
			if (underWater) {
				// hidden in the water: only its glowing eyes and lure show (the glow pass below)
			} else if (st.kind == Spirit.Kind.WISP) {
				collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(look.texture),
						(p, b) -> mesh.submit(p, b, frame, 0f, 0f, tint, 0.9f * alpha, WindModels.FULL_BRIGHT));
			} else {
				collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(look.texture),
						(p, b) -> mesh.submit(p, b, frame, 0f, 0f, tint, alpha, light));
			}
			if (look.glow != null) {
				float pulse = 0.8f + 0.2f * Mth.sin(st.ageInTicks * 0.15f);
				if (st.hidden && st.kind == Spirit.Kind.WARDEN) pulse = 0.12f;  // asleep: its eyes are dim knots
				int glow = KoizillaRenderer.scale(0xFFFFFF, pulse * alpha);
				collector.order(2).submitCustomGeometry(pose, RenderTypes.energySwirl(look.glow, 0f, 0f),
						(p, b) -> mesh.submit(p, b, frame, 0f, 0f, glow, 1f, WindModels.FULL_BRIGHT));
			}
			pose.popPose();
		}
		super.submit(st, pose, collector, camera);
	}
}
