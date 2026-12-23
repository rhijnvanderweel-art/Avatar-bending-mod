package com.avatarbending.client.gui;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * Draws the symbols of the bending moves (decision 139). They are 64 pixels wide and stand in slots of 16 GUI units (32, 48
 * or 64 pixels of the screen): the game would skip rows of them to make them fit, so they go through a pipeline of our own
 * whose shader ({@code shaders/core/gui_symbol.fsh}) gives every pixel of the screen the mean of what it covers.
 */
public final class Symbols {
	private static RenderPipeline pipeline;

	private Symbols() {
	}

	/** The game's own pipeline for pictures on the screen, with our fragment shader (made on first use). */
	private static RenderPipeline pipeline() {
		if (pipeline == null) {
			pipeline = RenderPipeline.builder()
					.withLocation(AvatarBending.id("pipeline/gui_symbol"))
					.withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
					.withFragmentShader(AvatarBending.id("core/gui_symbol"))
					.withBindGroupLayout(BindGroupLayouts.GLOBALS)
					.withBindGroupLayout(BindGroupLayouts.PROJECTION)
					.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
					.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
					.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
					.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
					.withPrimitiveTopology(PrimitiveTopology.QUADS)
					.build();
		}
		return pipeline;
	}

	/** A symbol (a GUI sprite) multiplied by an ARGB colour. */
	public static void draw(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int argb) {
		g.blitSprite(pipeline(), id, x, y, w, h, argb);
	}

	public static void draw(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h) {
		draw(g, id, x, y, w, h, Ui.WHITE);
	}

	/** The size a move's medallion has in the skill tree and the hotbar tab, in slots 22 wide: its own ring is the slot's. */
	private static final int MEDAL = 24;

	/** A move's medallion on a slot of 22 by 22 that starts at (x, y). */
	public static void medal(GuiGraphicsExtractor g, Identifier id, int x, int y, int argb) {
		draw(g, id, x - 1, y - 1, MEDAL, MEDAL, argb);
	}

	/** The ring round the slot at (x, y) that says "this one". */
	public static void halo(GuiGraphicsExtractor g, int x, int y, int argb) {
		Ui.sprite(g, Sprites.NODE_HALO, x - 4, y - 4, 30, 30, argb);
	}

	/**
	 * A part of a picture of its own (not a sprite of the game's sheet) at any size, such as the cards of the element selection:
	 * from (u, v) of the picture, {@code partW} by {@code partH} of its pixels; a negative part is mirrored.
	 */
	public static void picture(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h, int u, int v, int partW, int partH, int fullW, int fullH, int argb) {
		g.blit(pipeline(), texture, x, y, u, v, w, h, partW, partH, fullW, fullH, argb);
	}
}
