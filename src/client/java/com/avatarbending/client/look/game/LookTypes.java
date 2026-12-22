package com.avatarbending.client.look.game;

import java.util.Locale;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.mixin.RenderTypeInvoker;

/**
 * How the game draws each {@link Layer} of the looks (decision 139): a render type of our own per layer, with our own
 * shaders ({@code shaders/core/look_*.fsh}) and the {@link Ink}s as its texture (earth also has the game's picture of all
 * blocks). The solid layers are cut out of their shapes and write depth like blocks; the blended ones also have the three
 * pipelines the game's improved transparency asks for. The game compiles them the first time they are used
 * ({@link LookRenderer#warmUp}).
 */
final class LookTypes {
	private static final Identifier INKS = AvatarBending.id("look/inks");
	private static final RenderType[] TYPES = new RenderType[Layer.values().length];
	private static boolean inked;

	private LookTypes() {
	}

	/** The render type of a layer (made on first use, on the render thread). */
	static RenderType of(Layer layer) {
		RenderType type = TYPES[layer.ordinal()];
		if (type == null) {
			if (!inked) inks();
			type = TYPES[layer.ordinal()] = make(layer);
		}
		return type;
	}

	/** The inks as a small picture on the graphics card, one row each. */
	private static void inks() {
		inked = true;
		int[] tones = Ink.picture();
		NativeImage image = new NativeImage(Ink.WIDTH, tones.length / Ink.WIDTH, false);
		for (int i = 0; i < tones.length; i++) image.setPixel(i % Ink.WIDTH, i / Ink.WIDTH, tones[i]);
		Minecraft.getInstance().getTextureManager().register(INKS, new DynamicTexture(() -> "Avatar Bending inks", image));
	}

	private static RenderType make(Layer layer) {
		String name = "look_" + layer.name().toLowerCase(Locale.ROOT);
		// water closes over what lies in it, so it writes depth; wind and light let everything through
		boolean depth = !layer.blended || layer == Layer.WATER;
		RenderPipeline.Builder pipeline = shaders(name, layer)
				.withLocation(AvatarBending.id("pipeline/" + name))
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, depth))
				.withColorTargetState(switch (layer) {
					case WATER, WIND -> new ColorTargetState(BlendFunction.TRANSLUCENT);
					case GLOW -> new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA);
					default -> ColorTargetState.DEFAULT;
				});
		RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(pipeline.build()).withTexture("Sampler0", INKS);
		if (layer == Layer.BLOCK) setup.withTexture("Sampler1", TextureAtlas.LOCATION_BLOCKS);
		if (layer.blended) {
			setup.setOitPipelines(OitPipelineSet.builder("avatarbending_" + name,
					shaders(name, layer).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))).build());
			if (layer != Layer.GLOW) setup.sortOnUpload();
		}
		return RenderTypeInvoker.avatarbending$create("avatarbending:" + name, setup.createRenderSetup());
	}

	/** What a layer's pipelines have in common. */
	private static RenderPipeline.Builder shaders(String name, Layer layer) {
		return RenderPipeline.builder()
				.withVertexShader(AvatarBending.id("core/look"))
				.withFragmentShader(AvatarBending.id("core/" + name))
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				// bent earth also wears the pictures of the world's blocks
				.withBindGroupLayout(layer == Layer.BLOCK ? BindGroupLayouts.SAMPLER0_SAMPLER1 : BindGroupLayouts.SAMPLER0)
				.withVertexBinding(0, DefaultVertexFormat.ENTITY)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				// only water has an outside and an inside; everything else is seen from both sides
				.withCull(layer == Layer.WATER);
	}
}
