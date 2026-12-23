package com.avatarbending.client.look.game;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

import com.avatarbending.anim.AnimationDef;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.earth.Armor;
import com.avatarbending.client.look.earth.Fists;

/**
 * Stone on a body (decision 139): the suit of Stone Armor and the great stones of Stone Fists, drawn on the body parts of
 * whoever wears them, so they follow every animation; on players and NPC benders alike, in the inventory's picture and on
 * the arms seen in first person. What they are made of is kept with the wearer ({@code EarthLooks}).
 */
public class StoneLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	static final String ARMOR = "earth.stone_armor", FISTS = "earth.stone_fists", PUNCH = "earth/stone_fists_combo_";

	public StoneLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		Integer entity = state.getData(Hands.ENTITY);
		if (entity == null) return;
		Worn armor = Looks.wearing(entity, ARMOR), fists = Looks.wearing(entity, FISTS);
		if (armor == null && fists == null) return;
		M model = getParentModel();
		ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
		pose.pushPose();
		model.root().translateAndRotate(pose);
		for (int i = 0; i < parts.length; i++) {
			boolean arm = i == Armor.RIGHT_ARM || i == Armor.LEFT_ARM;
			if (!parts[i].visible || armor == null && !arm) continue;
			pose.pushPose();
			parts[i].translateAndRotate(pose);
			stones(pose, collector, light, i, armor, fists, false);
			pose.popPose();
		}
		pose.popPose();
	}

	/** First person: what the arm carries. */
	public static void firstPerson(PoseStack pose, SubmitNodeCollector collector, int light, ModelPart arm, boolean right) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Worn armor = Looks.wearing(mc.player.getId(), ARMOR), fists = Looks.wearing(mc.player.getId(), FISTS);
		if (armor == null && fists == null) return;
		pose.pushPose();
		// (an arm that does its move has its place in the stack already)
		if (!OwnArms.drawing()) arm.translateAndRotate(pose);
		stones(pose, collector, light, right ? Armor.RIGHT_ARM : Armor.LEFT_ARM, armor, fists, true);
		pose.popPose();
	}

	private static void stones(PoseStack pose, SubmitNodeCollector collector, int light, int which, Worn armor, Worn fists, boolean own) {
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Looks.held(pose, collector, light, p -> {
			if (armor != null) Armor.draw(p, which, EarthLooks.gear(armor).soil, armor.age + partial, armor.value, armor.seed);
			if (fists != null && (which == Armor.RIGHT_ARM || which == Armor.LEFT_ARM)) fist(p, which == Armor.RIGHT_ARM, fists, partial, own);
		});
	}

	private static void fist(Paint p, boolean right, Worn w, float partial, boolean own) {
		EarthLooks.Gear g = EarthLooks.gear(w);
		float t = w.age + partial;
		Fists.draw(p, right, g.soil, t, Rand.lerp(g.before, g.guard, partial), punch(w, right, partial), t, w.seed + (right ? 2 : 3), own);
	}

	/** How hot a fist is from its blow, 0 to 1: it lights up as it lands. */
	private static float punch(Worn w, boolean right, float partial) {
		PoseLayer.Playing move = PoseLayer.playing(w.entity, PUNCH, partial);
		if (move == null) return 0f;
		AnimationDef def = move.def();
		// a right cross, a left hook, a right uppercut
		if (right == def.id.endsWith("2")) return 0f;
		float since = move.time() - def.event("hit");
		return since < 0f ? Rand.smooth(-3f, 0f, since) : 1f - Rand.smooth(1f, 7f, since);
	}
}
