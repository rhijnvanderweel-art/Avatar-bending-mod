package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.WindModels.WindModel;

/**
 * Drawing fire and lightning: the same box shapes as the wind effects (ball, ring, crescent) plus a dagger and a beam
 * segment, drawn with an original rising-flame texture (orange, or blue for blue-fire benders) in the translucent
 * scrolling render type, and a second additive pass (the charged-creeper "energy swirl" render type) for the glow.
 * Everything is fully lit, so fire lights up the dark.
 */
public final class FireModels {
	public static final Identifier FIRE = AvatarBending.id("textures/entity/fire/fire.png");
	public static final Identifier FIRE_BLUE = AvatarBending.id("textures/entity/fire/fire_blue.png");
	public static final Identifier LIGHTNING = AvatarBending.id("textures/entity/fire/lightning.png");
	/** Blue fire colour as sent by the server ({@code FireCombat.BLUE}). */
	public static final int BLUE_RGB = 0x3F8CF0;

	private static WindModel dagger;
	private static WindModel segment;

	private FireModels() {
	}

	/** True if a colour sent by the server is the blue-fire colour. */
	public static boolean isBlue(int rgb) {
		return (rgb & 0xFFFFFF) == BLUE_RGB;
	}

	/** Blade of a fire dagger, pointing along -Z from the fist (pixels: about 11 long). */
	static LayerDefinition createDagger() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("grip", CubeListBuilder.create().texOffs(0, 0).addBox(-1f, -1f, -1.5f, 2f, 2f, 3f), PartPose.ZERO);
		root.addOrReplaceChild("base", CubeListBuilder.create().texOffs(10, 6).addBox(-1.3f, -0.45f, -7f, 2.6f, 0.9f, 5.5f), PartPose.ZERO);
		root.addOrReplaceChild("mid", CubeListBuilder.create().texOffs(20, 14).addBox(-0.95f, -0.35f, -10f, 1.9f, 0.7f, 3.2f), PartPose.ZERO);
		root.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(30, 22).addBox(-0.5f, -0.25f, -12f, 1f, 0.5f, 2.2f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** Unit beam along +Z: one block long, one pixel thick (scaled per lightning segment). */
	static LayerDefinition createSegment() {
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild("beam", CubeListBuilder.create().texOffs(0, 0).addBox(-0.5f, -0.5f, 0f, 1f, 1f, 16f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static WindModel dagger() {
		if (dagger == null) dagger = new WindModel(createDagger().bakeRoot());
		return dagger;
	}

	public static WindModel segment() {
		if (segment == null) segment = new WindModel(createSegment().bakeRoot());
		return segment;
	}

	/** The flame body: rising fire texture, translucent, tinted by {@code argb} (alpha = opacity). */
	public static void fire(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, boolean blue, int argb) {
		float rise = (state.ageInTicks * 0.06f) % 1f;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(blue ? FIRE_BLUE : FIRE, 0f, -rise),
				WindModels.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}

	/** Additive glow pass around a flame (or a lightning bolt): {@code rgb} times {@code strength} is added to the scene. */
	public static void glow(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, Identifier texture,
			int rgb, float strength) {
		float t = state.ageInTicks;
		collector.order(2).submitModel(model, state, pose, RenderTypes.energySwirl(texture, (t * 0.02f) % 1f, (t * 0.07f) % 1f),
				WindModels.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, scale(rgb, strength), null, EntityRenderState.NO_OUTLINE);
	}

	/** Opaque-alpha colour with its channels scaled (additive passes use the colour as brightness). */
	public static int scale(int rgb, float k) {
		k = Math.max(0f, Math.min(1f, k));
		int r = (int) (((rgb >> 16) & 0xFF) * k);
		int g = (int) (((rgb >> 8) & 0xFF) * k);
		int b = (int) ((rgb & 0xFF) * k);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** The glow colour of a fire colour: warm orange, or the blue of blue fire. */
	public static int glowColor(boolean blue) {
		return blue ? 0x2F7CFF : 0xFF6A10;
	}
}
