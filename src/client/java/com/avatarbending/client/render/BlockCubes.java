package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Real Minecraft blocks drawn as loose cubes (decision 120): each face wears the sprite and tint of that face of a block
 * state's own model, so a piece made of these looks like the very block it was torn from: the debris the tsunami
 * carries (decision 121). Faces are drawn with the block atlas in an entity render type (cut out, back faces culled),
 * lit by the light at the effect.
 */
public final class BlockCubes {
	/** Face order: down, up, north, south, west, east; normals and corners (counter-clockwise seen from outside). */
	private static final int[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
	private static final float[][][] CORNERS = {
			{{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}},
			{{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
			{{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}},
			{{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}},
			{{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
			{{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}}};
	private static final Direction[] FACE_DIR = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
	/** Bit masks of {@link #NORMALS}' faces. */
	public static final int ALL = 0b111111, NO_BOTTOM = 0b111110;

	/** One kind of block: per face a sprite, a tint (ARGB) and which of the block's tints that is (-1 none). */
	public record Material(TextureAtlasSprite[] sprites, int[] tints, int[] kinds) {
	}

	/** A cube of a material: its corner, its size on each axis (in the pose's units), which faces show. */
	public record Cube(float x, float y, float z, float sx, float sy, float sz, Material m, int faces) {
	}

	private static final Map<BlockState, Material> CACHE = new HashMap<>();

	private BlockCubes() {
	}

	public static void clearCache() {
		CACHE.clear();
	}

	/** The block state of a state id from the server, or {@code fallback} if it is air or unknown. */
	public static BlockState state(int id, BlockState fallback) {
		BlockState s = id <= 0 ? null : Block.stateById(id);
		return s == null || s.isAir() ? fallback : s;
	}

	/** The sprites and tints of a block state's faces (tinted for {@code at}'s biome), cached per state. */
	public static Material material(BlockState state, BlockPos at) {
		Material cached = CACHE.get(state);
		if (cached != null) return cached;
		Minecraft mc = Minecraft.getInstance();
		BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(RandomSource.create(42), parts);
		TextureAtlasSprite particle = model.particleMaterial().sprite();
		TextureAtlasSprite[] sprites = new TextureAtlasSprite[6];
		int[] tints = new int[6], kinds = new int[6];
		for (int d = 0; d < 6; d++) {
			sprites[d] = particle;
			tints[d] = 0xFFFFFFFF;
			kinds[d] = -1;
			for (BlockStateModelPart part : parts) {
				List<BakedQuad> quads = part.getQuads(FACE_DIR[d]);
				if (quads.isEmpty()) continue;
				BakedQuad.MaterialInfo info = quads.get(0).materialInfo();
				sprites[d] = info.sprite();
				if (info.isTinted()) {
					kinds[d] = info.tintIndex();
					tints[d] = 0xFF000000 | tint(state, kinds[d], at);
				}
				break;
			}
		}
		Material m = new Material(sprites, tints, kinds);
		if (CACHE.size() > 256) CACHE.clear();
		CACHE.put(state, m);
		return m;
	}

	/** The colour (rgb) one of a block's tints has at a place: turf is another green in every land. */
	public static int tint(BlockState state, int index, BlockPos at) {
		Minecraft mc = Minecraft.getInstance();
		BlockTintSource source = mc.getBlockColors().getTintSource(state, index);
		if (source == null) return 0xFFFFFF;
		return (mc.level != null ? source.colorInWorld(state, mc.level, at) : source.color(state)) & 0xFFFFFF;
	}

	/** Submits the cubes under the current pose, all at one light level. */
	public static void submit(SubmitNodeCollector collector, PoseStack pose, List<Cube> cubes, int light) {
		if (cubes.isEmpty()) return;
		collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), (p, buffer) -> {
			for (Cube c : cubes) cube(p, buffer, c, light);
		});
	}

	/** One cube into a buffer: the sprite covers each face once, whatever the cube's size. */
	public static void cube(PoseStack.Pose p, VertexConsumer buffer, Cube c, int light) {
		for (int d = 0; d < 6; d++) {
			if ((c.faces & (1 << d)) == 0) continue;
			TextureAtlasSprite s = c.m.sprites[d];
			int tint = c.m.tints[d];
			float[][] k = CORNERS[d];
			int[] n = NORMALS[d];
			for (int i = 0; i < 4; i++) {
				// tops and bottoms map x/z; the sides keep the texture upright
				float u = d < 2 ? k[i][0] : d < 4 ? k[i][0] : k[i][2];
				float v = d < 2 ? k[i][2] : 1 - k[i][1];
				buffer.addVertex(p, c.x + k[i][0] * c.sx, c.y + k[i][1] * c.sy, c.z + k[i][2] * c.sz).setColor(tint)
						.setUv(s.getU0() + (s.getU1() - s.getU0()) * u, s.getV0() + (s.getV1() - s.getV0()) * v)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
			}
		}
	}
}
