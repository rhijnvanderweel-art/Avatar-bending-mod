package com.avatarbending.client.look.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.FabricOrderedSubmitNodeCollector;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Mesh;
import com.avatarbending.client.look.Paint;

/**
 * Hands what a {@link Paint} drew to the game (decision 139). The solid layers go with the game's solid geometry. The
 * blended ones go after the see-through terrain, so water, wind and light are right in front of ice and water; when they
 * are seen through it ("veiled") they go before it. The game reads a mesh later in the frame than it is handed over, so
 * the meshes are lent out and only used again two frames later.
 */
public final class LookRenderer {
	private static final Layer[] LAYERS = Layer.values();
	/** Later is drawn over earlier, within the same phase. */
	private static final int[] ORDER = new int[LAYERS.length];
	private static final int MOST_LENT = 2048;
	private static final ArrayDeque<Mesh> FREE = new ArrayDeque<>();
	private static List<Mesh> lent = new ArrayList<>(), resting = new ArrayList<>();
	private static int warmed;

	static {
		ORDER[Layer.WATER.ordinal()] = 2;
		ORDER[Layer.WIND.ordinal()] = 3;
		ORDER[Layer.GLOW.ordinal()] = 4;
	}

	private LookRenderer() {
	}

	/** Once a frame, before anything is drawn: meshes lent out two frames ago are free again. */
	static void frame() {
		for (Mesh m : resting) {
			if (FREE.size() < 256) FREE.add(m);
		}
		resting.clear();
		List<Mesh> was = resting;
		resting = lent;
		lent = was;
	}

	private static Mesh fresh() {
		Mesh m = FREE.poll();
		return m == null ? new Mesh() : m;
	}

	/** Submits everything the paint holds and empties it. The corners are already in the collector's own space. */
	public static void submit(Paint paint, PoseStack pose, SubmitNodeCollector collector, boolean veiled) {
		for (Layer layer : LAYERS) {
			if (paint.mesh(layer).isEmpty()) continue;
			Mesh mesh = paint.take(layer, fresh());
			if (lent.size() < MOST_LENT) lent.add(mesh);
			RenderType type = LookTypes.of(layer);
			SubmitNodeCollector.CustomGeometryRenderer draw = (at, out) -> write(mesh, out);
			int order = ORDER[layer.ordinal()];
			if (layer.blended && !veiled) {
				((FabricOrderedSubmitNodeCollector) collector.order(order)).submitCustom(SubmitRenderPhases.AFTER_TERRAIN,
						new CustomFeatureRenderer.Submit(pose.last().copy(), type, draw));
			} else {
				collector.order(order).submitCustomGeometry(pose, type, draw);
			}
		}
	}

	private static void write(Mesh mesh, VertexConsumer out) {
		float[] f = mesh.floats();
		int[] n = mesh.ints();
		for (int i = 0, a = 0, b = 0, count = mesh.count(); i < count; i++, a += Mesh.FLOATS, b += Mesh.INTS) {
			// the overlay and light coordinates carry the shape's size and code instead (two shorts each)
			out.addVertex(f[a], f[a + 1], f[a + 2], n[b], f[a + 3], f[a + 4], n[b + 1], n[b + 2], f[a + 5], f[a + 6], f[a + 7]);
		}
	}

	/**
	 * Draws a speck of every layer under the camera's feet for the first frames of a world, so the shaders are compiled
	 * while it loads and not in the middle of the first fight.
	 */
	static void warmUp(Paint paint) {
		if (warmed >= 3) return;
		warmed++;
		for (Layer layer : LAYERS) paint.use(layer, 0, Ink.FIRE).life(0f).flat(0f, -1.9f, 0f, 0.01f, 0.01f, 0f);
	}
}
