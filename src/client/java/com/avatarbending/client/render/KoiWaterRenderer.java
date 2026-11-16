package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.koizilla.WaterShape;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.KoiWaterEntity;

/**
 * Draws a Koizilla's water form (decision 128): a mass of living water round its player, never the same shape twice.
 *
 * <p>The water is the surface of a field worked out every frame: a soft ellipsoid as long and wide as the space round
 * it allows in each of the {@link WaterShape} directions, with slow swells running through it, a few lobes rolling round
 * its sides like a slime's, its top dragging behind when it moves and squashing when it lands. The surface is found on
 * a grid in the water's own frame (surface nets: one vertex in every cell the surface passes through, a quad across
 * every edge it crosses) and drawn as translucent water, with light rippling over it and La's blue light moving inside.
 * Blocks hide what reaches into them, so in a tunnel the water fills the tunnel.
 *
 * <p>Whatever part of it is in water is not drawn at all, only the spirit's light: in a lake the player is invisible
 * but for that light. Its own player sees the outline of those parts instead, glowing, so they can still find their way.
 */
public class KoiWaterRenderer extends EntityRenderer<KoiWaterEntity, KoiWaterRenderer.State> {
	private static final Identifier WATER = AvatarBending.id("textures/entity/koizilla/water_form.png");
	private static final Identifier CAUSTICS = AvatarBending.id("textures/entity/koizilla/caustics.png");
	private static final Identifier RIM = AvatarBending.id("textures/entity/koizilla/rim.png");
	/** Grid samples the field is worked out at, at most (the cell size follows the water's size). */
	private static final int SAMPLES = 6000;

	/** One water form's mesh, kept between frames (its arrays are reused). */
	private static final class Mesh {
		float[] field = new float[0];
		int[] cellVertex = new int[0];
		float[] vx = new float[0], vy = new float[0], vz = new float[0], nx = new float[0], ny = new float[0], nz = new float[0];
		boolean[] wet = new boolean[0];
		int vertices;
		int[] quads = new int[0];
		int quadCount;
		/** The water's motion as last seen (smoothed), in its own frame: sideways, up, forward. */
		float mx, my, mz, squash;
		double lastX = Double.NaN, lastY, lastZ;
		final WaterShape shape = new WaterShape();
		boolean shaped;
	}

	private static final Map<Integer, Mesh> MESHES = new HashMap<>();

	public static class State extends EntityRenderState {
		Mesh mesh;
		/** The water's frame: its feet relative to the render origin, its yaw (radians). */
		float ox, oy, oz, yaw;
		float time, alpha, glow;
		boolean own, anyWet;
		/** Decision 129: the giant's shape forming in the water before it stands up (its alpha, height in blocks, yaw in degrees). */
		float giant, giantHeight, giantYaw;
		/** Points of La's light inside the water (relative to the render origin), and their sizes. */
		final float[] lights = new float[5 * 4];
		int lightCount;
		/** The camera, relative to the render origin. */
		float camX, camY, camZ;
	}

	public KoiWaterRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected boolean affectedByCulling(KoiWaterEntity entity) {
		return false;
	}

	@Override
	public void extractRenderState(KoiWaterEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.mesh = null;
		LivingEntity player = entity.player();
		Level level = entity.level();
		if (player == null && entity.phase() != KoiWaterEntity.FADING) return;
		if (MESHES.size() > 8) MESHES.clear();
		Mesh mesh = MESHES.computeIfAbsent(entity.getId(), id -> new Mesh());
		// the shape blends from the last measure towards the newest, so walls never make it jump
		if (!mesh.shaped) {
			mesh.shape.set(entity.shape());
			mesh.shaped = true;
		} else mesh.shape.approach(entity.shape(), 0.12f);
		WaterShape shape = mesh.shape;
		Vec3 origin = new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()), Mth.lerp(partialTick, entity.yo, entity.getY()),
				Mth.lerp(partialTick, entity.zo, entity.getZ()));
		boolean fading = entity.phase() == KoiWaterEntity.FADING;
		Vec3 feet = fading || player == null ? origin : entity.feet(partialTick);
		state.ox = (float) (feet.x - origin.x);
		state.oy = (float) (feet.y - origin.y);
		state.oz = (float) (feet.z - origin.z);
		float yawDeg = entity.facing(partialTick);
		state.yaw = (float) Math.toRadians(yawDeg);
		state.time = entity.tickCount + partialTick;
		Minecraft mc = Minecraft.getInstance();
		state.own = player != null && player == mc.player;
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		state.camX = (float) (cam.x - origin.x);
		state.camY = (float) (cam.y - origin.y);
		state.camZ = (float) (cam.z - origin.z);

		// what the water is doing changes its size and how clear it is
		float age = entity.phaseAge(partialTick);
		float grow = 1f, tall = 1f, alpha = 1f, churn = 1f, glow = 1f;
		var c = BendingConfig.get().section("abilities.koizilla.water_form");
		// decision 129: as big as the giant's own pool: what it starts as, and what it swells to before the giant stands up
		float big = Math.max(1f, c.f("poolReach") / Math.max(1f, Math.max(shape.halfLength, shape.halfWidth)));
		float bigTall = Math.max(1f, c.f("poolHeight") / Math.max(1f, shape.height));
		state.giant = 0f;
		switch (entity.phase()) {
			case KoiWaterEntity.FORMING -> {
				// decision 129: the giant slumped into a pool its own size; that great mass slowly draws in to the size
				// the player steers (quickly at first, then slower and slower)
				float t = Mth.clamp(age / Math.max(1f, c.f("formTicks")), 0f, 1f);
				float e = 1f - (float) Math.pow(1f - t, 2.2);
				grow = Mth.lerp(e, big, 1f);
				tall = Mth.lerp(e, bigTall, 1f);
				alpha = Mth.clamp(age / 4f, 0f, 1f);
				churn = Mth.lerp(e, 2.6f, 1f);
				glow = Mth.lerp(e, 2f, 1f);
			}
			case KoiWaterEntity.REGROW -> {
				// decision 129: it swells into a tower of water as big as the giant's foot, then the giant's shape forms in it
				// out of that water (the tower flowing into it), and at the end the giant stands up for real
				float t = Mth.clamp(age / Math.max(1f, c.f("regrowTicks")), 0f, 1f);
				float a = smooth(Mth.clamp(t / 0.35f, 0f, 1f));
				float b = smooth(Mth.clamp((t - 0.35f) / 0.55f, 0f, 1f));
				grow = Mth.lerp(a, 1f, big) * (1f - 0.45f * b);
				tall = Mth.lerp(a, 1f, bigTall * 1.6f) * (1f - 0.7f * b);
				churn = 1f + 2.5f * a;
				glow = 1f + 1.5f * a;
				state.giant = 0.85f * b;
				state.giantHeight = BendingConfig.get().f("koizilla.height") * (0.55f + 0.45f * b);
				state.giantYaw = yawDeg;
			}
			case KoiWaterEntity.FADING -> {
				// what is left of the tower runs off round the giant's foot
				float t = Mth.clamp(age / Math.max(1f, BendingConfig.get().f("koizilla.growTicks")), 0f, 1f);
				grow = big * 0.55f * (1f + 0.3f * t);
				tall = bigTall * 0.5f * (1f - 0.6f * t);
				alpha = 1f - t;
				churn = 3f;
				glow = 2f * (1f - t);
			}
			default -> {
			}
		}
		state.alpha = alpha;
		state.glow = glow;
		if (alpha <= 0.01f) return;

		// its motion, in its own frame: the top drags behind, a landing squashes it
		if (!Double.isNaN(mesh.lastX)) {
			double dx = feet.x - mesh.lastX, dy = feet.y - mesh.lastY, dz = feet.z - mesh.lastZ;
			if (dx * dx + dy * dy + dz * dz < 64) {
				float fx = (float) (-Math.sin(state.yaw)), fz = (float) Math.cos(state.yaw);
				float side = (float) (dx * -Math.cos(state.yaw) + dz * -Math.sin(state.yaw)), fwd = (float) (dx * fx + dz * fz);
				mesh.mx += (side - mesh.mx) * 0.15f;
				mesh.mz += (fwd - mesh.mz) * 0.15f;
				float fall = (float) dy;
				if (mesh.my < -0.25f && fall > -0.05f) mesh.squash = Math.min(1f, -mesh.my * 1.5f);
				mesh.my += (fall - mesh.my) * 0.3f;
			}
		}
		mesh.lastX = feet.x;
		mesh.lastY = feet.y;
		mesh.lastZ = feet.z;
		mesh.squash *= 0.9f;

		boolean inWater = player != null && player.isInWater();
		build(mesh, shape, grow, tall, churn, inWater, state.time);
		state.anyWet = wet(mesh, level, feet, state.yaw);
		state.mesh = mesh.quadCount > 0 ? mesh : null;
		lights(state, shape, grow, tall, inWater);
	}

	// ------------------------------------------------------------------ the field and its surface

	/** The field's parameters for this frame (kept in fields while one mesh is built: the client draws on one thread). */
	private static WaterShape fShape;
	private static float fGrow, fTall, fChurn, fTime, fCy, fHy, fScale, fLeanX, fLeanZ, fSquash, fBottom;
	/** The lobes of this frame: x, y, z and one over their size squared. */
	private static final float[] LOBES = new float[3 * 4];

	/**
	 * The field at a point of the water's own frame (x sideways, y up from the feet, z forward): above 0 inside the
	 * water. A soft star-shaped ellipsoid, swells through it and lobes rolling round it.
	 */
	private static float field(float x, float y, float z) {
		// the top drags behind the motion
		float up = Mth.clamp((y - fBottom) / Math.max(0.5f, fHy * 2f), 0f, 1f);
		x -= fLeanX * up;
		z -= fLeanZ * up;
		float rho2 = x * x + z * z;
		double a = Math.atan2(x, z);
		float s = 1f / Math.max(1f, fScale);
		float t = fTime;
		// its outline is never an oval: it bulges out here and draws in there, and the bulges wander round it
		float fa = (float) a;
		float outline = 0.15f * Mth.sin(3f * fa + t * 0.043f) + 0.1f * Mth.sin(5f * fa - t * 0.061f + 1.3f)
				+ 0.06f * Mth.sin(8f * fa + t * 0.097f + 2.1f);
		float reach = fShape.reach(a) * fGrow * (1f + outline);
		// its top heaves: higher here, lower there
		float heave = 1f + 0.22f * Mth.sin(x * 1.05f * s + t * 0.06f) * Mth.cos(z * 0.9f * s - t * 0.045f)
				+ 0.1f * Mth.sin((x - z) * 2.2f * s + t * 0.083f);
		float hy = fHy * heave * (1f - 0.35f * fSquash);
		float dy = (y - fCy) / Math.max(0.3f, hy);
		float q = rho2 / Math.max(0.09f, reach * reach) * (1f - 0.15f * fSquash) + dy * dy;
		float f = 1f - q;
		// slow swells running through it
		float swell = Mth.sin(x * 0.9f * s * 3f + t * 0.11f) * Mth.sin(z * 0.8f * s * 3f - t * 0.083f) * 0.5f
				+ Mth.sin((y * 1.1f + x * 0.7f) * s * 3f + t * 0.15f) * 0.33f + Mth.sin((z * 2.3f + y) * s * 3f + t * 0.19f) * 0.17f;
		f += swell * 0.18f * fChurn;
		// three lobes rolling round its sides, like a slime's
		for (int k = 0; k < 3; k++) {
			float lx = LOBES[k * 4], ly = LOBES[k * 4 + 1], lz = LOBES[k * 4 + 2];
			float d2 = ((x - lx) * (x - lx) + (y - ly) * (y - ly) + (z - lz) * (z - lz)) * LOBES[k * 4 + 3];
			f += 0.42f / (1f + d2 + 0.5f * d2 * d2);
		}
		return f;
	}

	/** Builds the water's surface for this frame into {@code m}. */
	private static void build(Mesh m, WaterShape shape, float grow, float tall, float churn, boolean inWater, float time) {
		float h = shape.height * tall;
		fShape = shape;
		fGrow = grow;
		fTall = tall;
		fChurn = churn;
		fTime = time;
		// on the ground it slumps like a slime: a low dome, widest just over the ground (the part under the ground is hidden
		// by the ground); in water it floats round the player
		fCy = inWater ? 0.3f : h * 0.2f;
		fHy = inWater ? h * 0.5f : h * 0.8f;
		fBottom = fCy - fHy;
		fScale = Math.max(2f, Math.max(shape.halfLength, shape.halfWidth));
		fLeanX = Mth.clamp(m.mx * 6f, -fScale * 0.4f, fScale * 0.4f);
		fLeanZ = Mth.clamp(m.mz * 6f, -fScale * 0.4f, fScale * 0.4f);
		fSquash = m.squash;
		for (int k = 0; k < 3; k++) {
			float ang = time * (0.021f + k * 0.007f) + k * 2.094f;
			float r = shape.reach(ang) * grow * 0.62f;
			LOBES[k * 4] = Mth.sin(ang) * r;
			LOBES[k * 4 + 1] = fCy + fHy * 0.25f * Mth.sin(time * 0.05f + k * 1.7f);
			LOBES[k * 4 + 2] = Mth.cos(ang) * r;
			LOBES[k * 4 + 3] = 1f / Math.max(0.1f, r * r * 0.22f);
		}
		// the box the water can reach in its own frame
		float xr = 0.8f, zr = 0.8f;
		for (int i = 0; i < WaterShape.DIRS; i++) {
			double a = i * Math.PI * 2 / WaterShape.DIRS;
			xr = Math.max(xr, (float) Math.abs(Math.sin(a)) * shape.radius[i]);
			zr = Math.max(zr, (float) Math.abs(Math.cos(a)) * shape.radius[i]);
		}
		xr = xr * grow * 1.35f + Math.abs(fLeanX) + 0.6f;
		zr = zr * grow * 1.35f + Math.abs(fLeanZ) + 0.6f;
		float y0 = fBottom - fHy * 0.3f - 0.5f, y1 = fCy + fHy * 1.4f + 0.5f;
		double volume = (2.0 * xr) * (2.0 * zr) * (y1 - y0);
		float cell = (float) Math.max(0.2, Math.cbrt(volume / SAMPLES));
		int nx = Math.max(2, Mth.ceil(2 * xr / cell)), ny = Math.max(2, Mth.ceil((y1 - y0) / cell)), nz = Math.max(2, Mth.ceil(2 * zr / cell));
		float x0 = -xr, z0 = -zr;
		int sx = nx + 1, sy = ny + 1, sz = nz + 1;
		int samples = sx * sy * sz;
		if (m.field.length < samples) m.field = new float[samples];
		float[] fv = m.field;
		for (int k = 0; k < sz; k++) {
			float z = z0 + k * cell;
			for (int j = 0; j < sy; j++) {
				float y = y0 + j * cell;
				int row = (k * sy + j) * sx;
				for (int i = 0; i < sx; i++) fv[row + i] = field(x0 + i * cell, y, z);
			}
		}
		// one vertex in every cell the surface passes through, where its edges cross it on average
		int cells = nx * ny * nz;
		if (m.cellVertex.length < cells) m.cellVertex = new int[cells];
		int cap = Math.max(256, cells / 3);
		if (m.vx.length < cap) {
			m.vx = new float[cap];
			m.vy = new float[cap];
			m.vz = new float[cap];
			m.nx = new float[cap];
			m.ny = new float[cap];
			m.nz = new float[cap];
			m.wet = new boolean[cap];
		}
		int v = 0;
		int[] corner = new int[8];
		for (int k = 0; k < nz; k++) {
			for (int j = 0; j < ny; j++) {
				for (int i = 0; i < nx; i++) {
					int cIdx = (k * ny + j) * nx + i;
					int base = (k * sy + j) * sx + i;
					corner[0] = base;
					corner[1] = base + 1;
					corner[2] = base + sx;
					corner[3] = base + sx + 1;
					corner[4] = base + sx * sy;
					corner[5] = base + sx * sy + 1;
					corner[6] = base + sx * sy + sx;
					corner[7] = base + sx * sy + sx + 1;
					int inside = 0;
					for (int q = 0; q < 8; q++) if (fv[corner[q]] > 0f) inside++;
					if (inside == 0 || inside == 8 || v >= cap) {
						m.cellVertex[cIdx] = -1;
						continue;
					}
					float ax = 0, ay = 0, az = 0;
					int n = 0;
					// the twelve edges of the cell: corner pairs differing in one axis
					for (int e = 0; e < 12; e++) {
						int ca = EDGE_A[e], cb = EDGE_B[e];
						float fa = fv[corner[ca]], fb = fv[corner[cb]];
						if ((fa > 0f) == (fb > 0f)) continue;
						float t = fa / (fa - fb);
						ax += (CX[ca] + (CX[cb] - CX[ca]) * t);
						ay += (CY[ca] + (CY[cb] - CY[ca]) * t);
						az += (CZ[ca] + (CZ[cb] - CZ[ca]) * t);
						n++;
					}
					float px = x0 + (i + ax / n) * cell, py = y0 + (j + ay / n) * cell, pz = z0 + (k + az / n) * cell;
					m.vx[v] = px;
					m.vy[v] = py;
					m.vz[v] = pz;
					// the normal: the field falls away outwards (its slope across the cell, from the corners)
					float gx = (fv[corner[0]] + fv[corner[2]] + fv[corner[4]] + fv[corner[6]]) - (fv[corner[1]] + fv[corner[3]] + fv[corner[5]] + fv[corner[7]]);
					float gy = (fv[corner[0]] + fv[corner[1]] + fv[corner[4]] + fv[corner[5]]) - (fv[corner[2]] + fv[corner[3]] + fv[corner[6]] + fv[corner[7]]);
					float gz = (fv[corner[0]] + fv[corner[1]] + fv[corner[2]] + fv[corner[3]]) - (fv[corner[4]] + fv[corner[5]] + fv[corner[6]] + fv[corner[7]]);
					float len = Mth.sqrt(gx * gx + gy * gy + gz * gz);
					if (len < 1e-6f) {
						gx = 0;
						gy = 1;
						gz = 0;
						len = 1;
					}
					m.nx[v] = gx / len;
					m.ny[v] = gy / len;
					m.nz[v] = gz / len;
					m.cellVertex[cIdx] = v++;
				}
			}
		}
		m.vertices = v;
		// a quad across every grid edge the surface crosses, joining the four cells round that edge
		int qcap = v * 3 + 16;
		if (m.quads.length < qcap * 4) m.quads = new int[qcap * 4];
		int q = 0;
		for (int k = 1; k < nz; k++) {
			for (int j = 1; j < ny; j++) {
				for (int i = 1; i < nx; i++) {
					int s0 = (k * sy + j) * sx + i;
					float f0 = fv[s0];
					boolean in0 = f0 > 0f;
					// the edge along x from this sample
					if (i < nx && (fv[s0 + 1] > 0f) != in0 && q < qcap) {
						q = quad(m, q, in0, cellIndex(nx, ny, i, j - 1, k - 1), cellIndex(nx, ny, i, j, k - 1), cellIndex(nx, ny, i, j, k),
								cellIndex(nx, ny, i, j - 1, k));
					}
					if (j < ny && (fv[s0 + sx] > 0f) != in0 && q < qcap) {
						q = quad(m, q, in0, cellIndex(nx, ny, i - 1, j, k - 1), cellIndex(nx, ny, i - 1, j, k), cellIndex(nx, ny, i, j, k),
								cellIndex(nx, ny, i, j, k - 1));
					}
					if (k < nz && (fv[s0 + sx * sy] > 0f) != in0 && q < qcap) {
						q = quad(m, q, in0, cellIndex(nx, ny, i - 1, j - 1, k), cellIndex(nx, ny, i, j - 1, k), cellIndex(nx, ny, i, j, k),
								cellIndex(nx, ny, i - 1, j, k));
					}
				}
			}
		}
		m.quadCount = q;
	}

	private static int cellIndex(int nx, int ny, int i, int j, int k) {
		return (k * ny + j) * nx + i;
	}

	/** Adds the quad of four cells' vertices (wound so its front faces out of the water); skips it if a cell has none. */
	private static int quad(Mesh m, int q, boolean insideFirst, int a, int b, int c, int d) {
		if (a < 0 || b < 0 || c < 0 || d < 0 || a >= m.cellVertex.length || b >= m.cellVertex.length || c >= m.cellVertex.length
				|| d >= m.cellVertex.length) return q;
		int va = m.cellVertex[a], vb = m.cellVertex[b], vc = m.cellVertex[c], vd = m.cellVertex[d];
		if (va < 0 || vb < 0 || vc < 0 || vd < 0) return q;
		int o = q * 4;
		if (insideFirst) {
			m.quads[o] = va;
			m.quads[o + 1] = vb;
			m.quads[o + 2] = vc;
			m.quads[o + 3] = vd;
		} else {
			m.quads[o] = vd;
			m.quads[o + 1] = vc;
			m.quads[o + 2] = vb;
			m.quads[o + 3] = va;
		}
		return q + 1;
	}

	// the corners of a cell (x, y, z offsets) and its twelve edges
	private static final float[] CX = {0, 1, 0, 1, 0, 1, 0, 1}, CY = {0, 0, 1, 1, 0, 0, 1, 1}, CZ = {0, 0, 0, 0, 1, 1, 1, 1};
	private static final int[] EDGE_A = {0, 2, 4, 6, 0, 1, 4, 5, 0, 1, 2, 3}, EDGE_B = {1, 3, 5, 7, 2, 3, 6, 7, 4, 5, 6, 7};

	/** Marks the vertices that are in water (nothing of the water is drawn there, but for the spirit's light). */
	private static boolean wet(Mesh m, Level level, Vec3 feet, float yaw) {
		boolean any = false;
		float cs = Mth.cos(yaw), sn = Mth.sin(yaw);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		long lastKey = Long.MIN_VALUE;
		boolean lastWater = false;
		float lastTop = 0f;
		for (int i = 0; i < m.vertices; i++) {
			double wx = feet.x + (-sn * m.vz[i] - cs * m.vx[i]), wy = feet.y + m.vy[i], wz = feet.z + (cs * m.vz[i] - sn * m.vx[i]);
			p.set(Mth.floor(wx), Mth.floor(wy), Mth.floor(wz));
			long key = p.asLong();
			if (key != lastKey) {
				lastKey = key;
				FluidState f = level.getFluidState(p);
				lastWater = f.is(FluidTags.WATER);
				lastTop = lastWater ? p.getY() + f.getHeight(level, p) : 0f;
			}
			boolean w = lastWater && wy < lastTop + 0.05;
			m.wet[i] = w;
			any |= w;
		}
		return any;
	}

	/** La's light inside the water: the core where the player is, and motes drifting round inside it. */
	private static void lights(State st, WaterShape shape, float grow, float tall, boolean inWater) {
		float h = shape.height * tall;
		float cy = inWater ? 0.3f : h * 0.3f;
		int n = 0;
		st.lights[n * 4] = 0f;
		st.lights[n * 4 + 1] = Math.min(cy, 1.2f);
		st.lights[n * 4 + 2] = 0f;
		st.lights[n * 4 + 3] = Mth.clamp(0.9f + 0.25f * Math.max(shape.halfWidth, h * 0.3f), 1f, 6f);
		n++;
		for (int k = 0; k < 4; k++) {
			float t = st.time * (0.017f + 0.006f * k) + k * 1.57f;
			float r = shape.reach(t) * grow * (0.25f + 0.15f * Mth.sin(st.time * 0.031f + k));
			st.lights[n * 4] = Mth.sin(t) * r;
			st.lights[n * 4 + 1] = cy + h * 0.22f * Mth.sin(st.time * 0.043f + k * 2.1f);
			st.lights[n * 4 + 2] = Mth.cos(t) * r;
			st.lights[n * 4 + 3] = Mth.clamp(0.35f + 0.12f * Math.max(shape.halfWidth, h * 0.3f), 0.4f, 3.2f);
			n++;
		}
		st.lightCount = n;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Mesh m = st.mesh;
		if (m != null) {
			float t = st.time;
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> body(st, m, p, buffer));
			collector.order(3).submitCustomGeometry(pose, RenderTypes.energySwirl(CAUSTICS, 0.07f * Mth.sin(t * 0.017f), (-t * 0.006f) % 1f),
					(p, buffer) -> shimmer(st, m, p, buffer));
			if (st.own && st.anyWet) {
				collector.order(3).submitCustomGeometry(pose, RenderTypes.energySwirl(RIM, 0f, 0f), (p, buffer) -> outline(st, m, p, buffer));
			}
		}
		if (st.alpha > 0.01f && st.lightCount > 0) collector.order(4).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> glow(st, p, buffer));
		if (st.giant > 0.01f) {
			pose.pushPose();
			pose.translate(st.ox, st.oy, st.oz);
			KoizillaRenderer.submitWaterGiant(pose, collector, st.giantHeight, st.giantYaw, st.giant, st.time);
			pose.popPose();
		}
		super.submit(st, pose, collector, camera);
	}

	private static float smooth(float t) {
		return t * t * (3f - 2f * t);
	}

	/** A vertex of the water's own frame, in the render origin's space. */
	private static float wx(State st, float x, float z) {
		return st.ox + (-Mth.sin(st.yaw) * z - Mth.cos(st.yaw) * x);
	}

	private static float wz(State st, float x, float z) {
		return st.oz + (Mth.cos(st.yaw) * z - Mth.sin(st.yaw) * x);
	}

	/** How much a vertex faces away from the camera (0 facing it, 1 edge on). */
	private static float edge(State st, Mesh m, int i, float x, float y, float z) {
		float cx = st.camX - x, cy = st.camY - y, cz = st.camZ - z;
		float len = Mth.sqrt(cx * cx + cy * cy + cz * cz);
		if (len < 1e-4f) return 0f;
		float nwx = -Mth.sin(st.yaw) * m.nz[i] - Mth.cos(st.yaw) * m.nx[i], nwz = Mth.cos(st.yaw) * m.nz[i] - Mth.sin(st.yaw) * m.nx[i];
		float d = (cx * nwx + cy * m.ny[i] + cz * nwz) / len;
		return 1f - Math.abs(d);
	}

	private static void body(State st, Mesh m, PoseStack.Pose p, VertexConsumer buffer) {
		float t = st.time;
		for (int q = 0; q < m.quadCount; q++) {
			for (int c = 0; c < 4; c++) {
				int i = m.quads[q * 4 + c];
				float x = wx(st, m.vx[i], m.vz[i]), y = st.oy + m.vy[i], z = wz(st, m.vx[i], m.vz[i]);
				float rim = edge(st, m, i, x, y, z);
				// deep blue facing the eye, pale and clearer at the edges; nothing of it where it is in water
				float a = m.wet[i] ? 0f : st.alpha * (0.5f + 0.38f * rim * rim);
				int r = (int) Mth.lerp(rim, 40, 150), g = (int) Mth.lerp(rim, 118, 214), b = (int) Mth.lerp(rim, 196, 255);
				int argb = (int) (Mth.clamp(a, 0f, 1f) * 255) << 24 | r << 16 | g << 8 | b;
				float u = (m.vx[i] + m.vz[i] * 0.6f) * 0.11f + t * 0.004f, v = m.vy[i] * 0.11f - t * 0.011f;
				vertex(buffer, p, x, y, z, argb, u, v, st, m, i);
			}
		}
	}

	/** Light rippling over the water (not where it is in water: there only the spirit's own light is seen). */
	private static void shimmer(State st, Mesh m, PoseStack.Pose p, VertexConsumer buffer) {
		for (int q = 0; q < m.quadCount; q++) {
			for (int c = 0; c < 4; c++) {
				int i = m.quads[q * 4 + c];
				float x = wx(st, m.vx[i], m.vz[i]), y = st.oy + m.vy[i], z = wz(st, m.vx[i], m.vz[i]);
				float k = m.wet[i] ? 0f : st.alpha * (0.55f + 0.45f * st.glow * 0.5f);
				int rgb = KoizillaRenderer.scale(0x3A7FB8, k);
				vertex(buffer, p, x, y, z, 0xFF000000 | rgb, m.vx[i] * 0.07f, (m.vy[i] + m.vz[i]) * 0.07f, st, m, i);
			}
		}
	}

	/** Its own player sees the edge of the water that is in water, glowing (to find their way under water). */
	private static void outline(State st, Mesh m, PoseStack.Pose p, VertexConsumer buffer) {
		for (int q = 0; q < m.quadCount; q++) {
			for (int c = 0; c < 4; c++) {
				int i = m.quads[q * 4 + c];
				float x = wx(st, m.vx[i], m.vz[i]), y = st.oy + m.vy[i], z = wz(st, m.vx[i], m.vz[i]);
				float rim = edge(st, m, i, x, y, z);
				float k = m.wet[i] ? st.alpha * (0.08f + 0.92f * (float) Math.pow(rim, 3.0)) : 0f;
				int rgb = KoizillaRenderer.scale(0x6FE0FF, k);
				vertex(buffer, p, x, y, z, 0xFF000000 | rgb, 0.5f, 0.5f, st, m, i);
			}
		}
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose p, float x, float y, float z, int argb, float u, float v, State st, Mesh m,
			int i) {
		float nwx = -Mth.sin(st.yaw) * m.nz[i] - Mth.cos(st.yaw) * m.nx[i], nwz = Mth.cos(st.yaw) * m.nz[i] - Mth.sin(st.yaw) * m.nx[i];
		buffer.addVertex(p, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT)
				.setNormal(p, nwx, m.ny[i], nwz);
	}

	/** La's blue light: seen in water and out of it, by everyone. */
	private static void glow(State st, PoseStack.Pose p, VertexConsumer buffer) {
		float pulse = 0.82f + 0.18f * Mth.sin(st.time * 0.11f);
		for (int k = 0; k < st.lightCount; k++) {
			float lx = st.lights[k * 4], ly = st.lights[k * 4 + 1], lz = st.lights[k * 4 + 2], r = st.lights[k * 4 + 3];
			float x = wx(st, lx, lz), y = st.oy + ly, z = wz(st, lx, lz);
			float strength = Math.min(1.6f, st.alpha * st.glow) * pulse;
			if (k == 0) {
				SoftGlow.blob(p, buffer, x, y, z, r * 0.35f, KoizillaRenderer.scale(0xE8F8FF, 0.9f * strength));
				SoftGlow.blob(p, buffer, x, y, z, r, KoizillaRenderer.scale(0x59B8FF, 0.6f * strength));
			} else {
				SoftGlow.blob(p, buffer, x, y, z, r, KoizillaRenderer.scale(0x7FD0FF, 0.45f * strength));
			}
		}
	}

	/** Forgets every mesh (a level was left). */
	public static void clear() {
		MESHES.clear();
	}
}
