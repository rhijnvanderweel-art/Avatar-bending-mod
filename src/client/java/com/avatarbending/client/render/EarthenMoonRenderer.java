package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.VoxelAsset;
import com.avatarbending.entity.EarthenMoonEntity;

/**
 * Earthen Moon (decisions 109, 113): a moon of real blocks. Its shape was modelled in Blender and turned into blocks
 * ({@code tools/blender/build_earthen_moon.py}, {@code models/voxel/earthen_moon.abv}): a lumpy sphere with boulders
 * and torn slabs jutting out and craters punched in, one block per cell at full size. While the avatar gathers it the
 * ball grows from its heart outwards (every cell up to the synced build progress shows), with loose blocks circling
 * it; then it turns slowly in flight. Each block wears the textures of one of the blocks really torn from the ground
 * (the synced palette; patches by the model's material regions, as common as they were torn up; grass keeps its green
 * top and biome tint). Only faces between a built block and air are drawn, and only those turned towards the camera.
 * If the shape cannot be read, the older look (rock chunks on a sphere in the ground's colour) stands in.
 */
public class EarthenMoonRenderer extends EntityRenderer<EarthenMoonEntity, EarthenMoonRenderer.State> {
	private static final Identifier MODEL = AvatarBending.id("models/voxel/earthen_moon.abv");
	private static final int CHUNKS = 260;
	private static final int LOOSE = 28;
	/** Used until the ball has torn anything up (or in the animation test). */
	private static final String DEFAULT_PALETTE = "grass_block:5,dirt:4,stone:3,gravel:1";
	/** Corners of each face (a {@link VoxelAsset#DIRS} index), counter-clockwise seen from outside, cell-relative. */
	private static final float[][][] CORNERS = {
			{{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}},
			{{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
			{{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}},
			{{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}},
			{{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
			{{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}}};
	private static final Direction[] FACE_DIR = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

	/** One kind of block in the ball: per face direction a sprite and a tint. */
	private record Material(TextureAtlasSprite[] sprites, int[] tints) {
	}

	private record Palette(String key, Material[] byRegion) {
	}

	private Palette palette;

	public static class State extends EntityRenderState {
		float radius;
		float fullRadius;
		float build;
		int color;
		String palette = "";
		Vec3 center = Vec3.ZERO;
		BlockPos blockPos = BlockPos.ZERO;
	}

	public EarthenMoonRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(EarthenMoonEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.radius = entity.size();
		state.fullRadius = entity.fullRadius();
		state.build = entity.build();
		state.color = entity.color();
		state.palette = entity.palette();
		state.center = new Vec3(net.minecraft.util.Mth.lerp(partialTick, entity.xo, entity.getX()),
				net.minecraft.util.Mth.lerp(partialTick, entity.yo, entity.getY()), net.minecraft.util.Mth.lerp(partialTick, entity.zo, entity.getZ()));
		state.blockPos = entity.blockPosition();
	}

	@Override
	protected boolean affectedByCulling(EarthenMoonEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		VoxelAsset shape = VoxelAsset.get(MODEL);
		if (shape == null) {
			legacy(state, pose, collector);
		} else {
			blocks(shape, state, pose, collector);
		}
		super.submit(state, pose, collector, camera);
	}

	private void blocks(VoxelAsset shape, State state, PoseStack pose, SubmitNodeCollector collector) {
		float t = state.ageInTicks;
		float spinY = t * 0.6f % 360f, spinX = t * 0.25f % 360f;
		float unit = state.fullRadius / shape.radius;
		int threshold = Math.max(0, Math.min(255, (int) (state.build * 255.999f)));
		int[] faces = shape.faces(threshold);
		Palette pal = palette(state.palette.isEmpty() ? DEFAULT_PALETTE : state.palette, state.blockPos);
		// the camera in the ball's own (turning, scaled) frame: faces turned away from it are skipped
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(state.center);
		Quaternionf spin = new Quaternionf().rotateY((float) Math.toRadians(spinY)).rotateX((float) Math.toRadians(spinX));
		Vector3f eye = new Quaternionf(spin).conjugate().transform(new Vector3f((float) cam.x, (float) cam.y, (float) cam.z)).div(unit);
		float half = shape.size * 0.5f;
		int light = state.lightCoords;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(spinY));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(spinX));
		pose.scale(unit, unit, unit);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), (p, buffer) -> {
			for (int packed : faces) {
				int i = packed >> 3, d = packed & 7;
				float x = shape.x[i] - half, y = shape.y[i] - half, z = shape.z[i] - half;
				int[] n = VoxelAsset.DIRS[d];
				float cx = x + 0.5f + n[0] * 0.5f, cy = y + 0.5f + n[1] * 0.5f, cz = z + 0.5f + n[2] * 0.5f;
				if ((eye.x - cx) * n[0] + (eye.y - cy) * n[1] + (eye.z - cz) * n[2] <= 0) continue;
				Material m = pal.byRegion[shape.region[i]];
				face(p, buffer, x, y, z, d, m.sprites[d], m.tints[d], light);
			}
			// loose blocks circling the ball while it is gathered
			if (state.build < 1f) {
				RandomSource rnd = RandomSource.create(11);
				float outer = shape.radius * Math.max(0.35f, (float) Math.cbrt(state.build));
				for (int k = 0; k < LOOSE; k++) {
					float a = rnd.nextFloat() * 6.283f + t * (0.02f + rnd.nextFloat() * 0.03f);
					float tilt = (rnd.nextFloat() - 0.5f) * 2.4f;
					float r = outer * (1.12f + rnd.nextFloat() * 0.4f);
					float bx = (float) (Math.cos(a) * r), bz = (float) (Math.sin(a) * r), by = (float) (Math.sin(a + tilt) * r * 0.45f);
					Material m = pal.byRegion[rnd.nextInt(256)];
					for (int d = 0; d < 6; d++) face(p, buffer, bx - 0.5f, by - 0.5f, bz - 0.5f, d, m.sprites[d], m.tints[d], light);
				}
			}
		});
		pose.popPose();
	}

	private static void face(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, int d, TextureAtlasSprite s, int tint, int light) {
		float[][] c = CORNERS[d];
		int[] n = VoxelAsset.DIRS[d];
		for (int k = 0; k < 4; k++) {
			// tops and bottoms map x/z; the sides keep the texture upright
			float u = d < 2 ? c[k][0] : d < 4 ? c[k][0] : c[k][2];
			float v = d < 2 ? c[k][2] : 1 - c[k][1];
			buffer.addVertex(p, x + c[k][0], y + c[k][1], z + c[k][2]).setColor(tint)
					.setUv(s.getU0() + (s.getU1() - s.getU0()) * u, s.getV0() + (s.getV1() - s.getV0()) * v)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[0], n[1], n[2]);
		}
	}

	/** The palette for "id:count,..." (block state ids, or block names for the default), cached until it changes. */
	private Palette palette(String key, BlockPos at) {
		if (palette != null && palette.key.equals(key)) return palette;
		List<BlockState> states = new ArrayList<>();
		List<Integer> weights = new ArrayList<>();
		for (String part : key.split(",")) {
			String[] kv = part.split(":");
			if (kv.length != 2) continue;
			BlockState st;
			try {
				st = Character.isDigit(kv[0].charAt(0)) ? Block.stateById(Integer.parseInt(kv[0]))
						: net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(kv[0])).defaultBlockState();
				weights.add(Math.max(1, Integer.parseInt(kv[1])));
			} catch (RuntimeException e) {
				continue;
			}
			states.add(st);
		}
		if (states.isEmpty()) {
			states.add(Blocks.DIRT.defaultBlockState());
			weights.add(1);
		}
		Material[] mats = new Material[states.size()];
		for (int k = 0; k < mats.length; k++) mats[k] = material(states.get(k), at);
		// the regions are evenly spread 0-255: give each kind a share as large as its count
		int total = weights.stream().mapToInt(Integer::intValue).sum();
		Material[] byRegion = new Material[256];
		int k = 0, acc = weights.get(0);
		for (int r = 0; r < 256; r++) {
			while (k < mats.length - 1 && r >= acc * 256L / total) acc += weights.get(++k);
			byRegion[r] = mats[k];
		}
		palette = new Palette(key, byRegion);
		return palette;
	}

	/** The sprite and tint of each face of a block, from its own model. */
	private static Material material(BlockState state, BlockPos at) {
		Minecraft mc = Minecraft.getInstance();
		BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(RandomSource.create(42), parts);
		TextureAtlasSprite particle = model.particleMaterial().sprite();
		TextureAtlasSprite[] sprites = new TextureAtlasSprite[6];
		int[] tints = new int[6];
		for (int d = 0; d < 6; d++) {
			sprites[d] = particle;
			tints[d] = 0xFFFFFFFF;
			for (BlockStateModelPart part : parts) {
				List<BakedQuad> quads = part.getQuads(FACE_DIR[d]);
				if (quads.isEmpty()) continue;
				BakedQuad.MaterialInfo info = quads.get(0).materialInfo();
				sprites[d] = info.sprite();
				if (info.isTinted()) tints[d] = 0xFF000000 | tint(state, info.tintIndex(), at);
				break;
			}
		}
		return new Material(sprites, tints);
	}

	private static int tint(BlockState state, int index, BlockPos at) {
		Minecraft mc = Minecraft.getInstance();
		BlockTintSource source = mc.getBlockColors().getTintSource(state, index);
		if (source == null) return 0xFFFFFF;
		return (mc.level != null ? source.colorInWorld(state, mc.level, at) : source.color(state)) & 0xFFFFFF;
	}

	/** The look before the Blender model: a core boulder with rock chunks on a sphere, in the ground's colour. */
	private static void legacy(State state, PoseStack pose, SubmitNodeCollector collector) {
		float r = state.radius;
		float t = state.ageInTicks;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 0.6f % 360f));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 0.25f % 360f));
		pose.pushPose();
		pose.scale(r * 1.75f, r * 1.75f, r * 1.75f);
		EarthModels.rock(collector, EarthModels.boulder(), state, pose, state.lightCoords, 0xFF000000 | tint(state.color, 0.8f));
		pose.popPose();
		RandomSource rnd = RandomSource.create(7);
		double golden = Math.PI * (3 - Math.sqrt(5));
		int n = Math.max(12, (int) (CHUNKS * Math.min(1f, r / 10f)));
		for (int i = 0; i < n; i++) {
			double y = 1 - (i + 0.5) * 2.0 / n;
			double rr = Math.sqrt(1 - y * y);
			double a = golden * i;
			float jitter = rnd.nextFloat();
			float d = r * (0.92f + jitter * 0.12f);
			pose.pushPose();
			pose.translate((float) (Math.cos(a) * rr) * d, (float) y * d, (float) (Math.sin(a) * rr) * d);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(jitter * 360f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(jitter * 170f));
			float s = Math.max(0.6f, r * 0.22f) * (0.7f + jitter * 0.6f);
			pose.scale(s, s, s);
			EarthModels.rock(collector, EarthModels.chunk(), state, pose, state.lightCoords, 0xFF000000 | tint(state.color, 0.75f + 0.5f * jitter));
			pose.popPose();
		}
		pose.popPose();
	}

	private static int tint(int rgb, float k) {
		int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k + 40));
		int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k + 32));
		int b = Math.min(255, (int) ((rgb & 0xFF) * k + 24));
		return r << 16 | g << 8 | b;
	}
}
