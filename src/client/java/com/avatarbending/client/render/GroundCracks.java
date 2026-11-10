package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cracks torn into the ground (decisions 121, 122: Stomp Burst): jagged dark lines running out from a point in every
 * direction, forking, narrowing towards their ends. They lie on the top of the ground block by block and, where the
 * ground steps up or down, run down or up the step's face, so they follow uneven ground; a step too high, a drop or
 * water ends a crack. They race out in a few ticks, stay, then fade. Each crack is worked out once from the burst's
 * seed and the blocks under it, so every client draws the same cracks. Stomp Burst's dust sprays out of them
 * ({@link #points}).
 */
public final class GroundCracks {
	/** One crack line: its points, the direction its width spreads in along each segment, and its width at the start. */
	private record Line(List<Vec3> pts, List<Vec3> sides, float width) {
	}

	private record Cracks(Vec3 centre, float radius, long start, float life, List<Line> lines) {
	}

	private static final List<Cracks> ALL = new ArrayList<>();
	private static final float GROW_TICKS = 5f, FADE_TICKS = 20f;
	/** Steps along a crack (blocks), how far it sits off the surface, the highest step it climbs or drops. */
	private static final double STEP = 0.35, LIFT = 0.025, MAX_STEP = 2.1, FACE_OFF = 0.03;

	private GroundCracks() {
	}

	public static void clear() {
		ALL.clear();
	}

	/** Cracks round {@code centre}, out to {@code radius}, lasting {@code life} ticks (the last of them fading). */
	public static void add(ClientLevel level, Vec3 centre, float radius, float life, int seed) {
		Random rnd = new Random(seed);
		List<Line> lines = new ArrayList<>();
		int main = 7 + rnd.nextInt(4);
		for (int k = 0; k < main; k++) {
			double a = k * Math.PI * 2 / main + (rnd.nextDouble() - 0.5) * 0.5;
			float len = radius * (0.75f + rnd.nextFloat() * 0.35f);
			Line line = walk(level, centre, a, len, rnd, 0.32f);
			if (line.pts.size() < 2) continue;
			lines.add(line);
			// a fork or two off the main crack, from a point on the ground (not on a step's face)
			for (int f = 0; f < 2; f++) {
				if (line.pts.size() < 6 || rnd.nextFloat() < 0.35f) continue;
				int at = 1 + rnd.nextInt(line.pts.size() - 2);
				if (line.sides.get(at - 1).y != 0 || line.sides.get(at).y != 0 || Math.abs(line.pts.get(at).y - line.pts.get(at - 1).y) > 1e-3) continue;
				double fa = a + (rnd.nextBoolean() ? 1 : -1) * (0.5 + rnd.nextDouble() * 0.5);
				Line fork = walk(level, line.pts.get(at).subtract(0, LIFT, 0), fa, len * (0.25f + rnd.nextFloat() * 0.25f), rnd, 0.18f);
				if (fork.pts.size() >= 2) lines.add(fork);
			}
		}
		if (ALL.size() > 24) ALL.remove(0);
		ALL.add(new Cracks(centre, radius, level.getGameTime(), life, lines));
	}

	/**
	 * A crooked line from {@code from} heading {@code angle}, {@code len} long, on top of the ground: flat across each
	 * block's top, straight up or down the face where the ground steps.
	 */
	private static Line walk(ClientLevel level, Vec3 from, double angle, float len, Random rnd, float width) {
		List<Vec3> pts = new ArrayList<>();
		List<Vec3> sides = new ArrayList<>();
		double x = from.x, z = from.z, a = angle;
		double y = surface(level, x, z, from.y);
		if (Double.isNaN(y)) y = from.y;
		pts.add(new Vec3(x, y + LIFT, z));
		int n = 0;
		for (double d = 0; d < len; d += STEP) {
			if (n++ % 2 == 0) a += (rnd.nextDouble() - 0.5) * 0.7;
			double nx = x + Math.cos(a) * STEP, nz = z + Math.sin(a) * STEP;
			int bx = Mth.floor(x), bz = Mth.floor(z);
			int nbx = Mth.floor(nx), nbz = Mth.floor(nz);
			// across a corner: go along x first (a small jog; cracks are jagged anyway)
			if (nbx != bx && nbz != bz) {
				nz = z;
				nbz = bz;
			}
			Vec3 flat = new Vec3(-Math.sin(a), 0, Math.cos(a));
			if (nbx == bx && nbz == bz) {
				x = nx;
				z = nz;
				pts.add(new Vec3(x, y + LIFT, z));
				sides.add(flat);
				continue;
			}
			double ny = surface(level, nx, nz, y);
			if (Double.isNaN(ny) || Math.abs(ny - y) > MAX_STEP) break; // a wall, a drop or water: the crack ends
			if (Math.abs(ny - y) > 1e-3) {
				// a step: across the top to its edge, then down (or up) its face, just off the block
				boolean acrossX = nbx != bx;
				double edge = acrossX ? Math.max(bx, nbx) : Math.max(bz, nbz);
				double t = acrossX ? (edge - x) / (nx - x) : (edge - z) / (nz - z);
				double cx = x + (nx - x) * t, cz = z + (nz - z) * t;
				double dir = Math.signum(acrossX ? nx - x : nz - z) * (ny < y ? FACE_OFF : -FACE_OFF);
				double fx = cx + (acrossX ? dir : 0), fz = cz + (acrossX ? 0 : dir);
				pts.add(new Vec3(fx, y + LIFT, fz));
				sides.add(flat);
				pts.add(new Vec3(fx, ny + LIFT, fz));
				sides.add(acrossX ? new Vec3(0, 1, 1) : new Vec3(1, 1, 0)); // y = 1 marks a segment on a face
			}
			x = nx;
			z = nz;
			y = ny;
			pts.add(new Vec3(x, y + LIFT, z));
			sides.add(flat);
		}
		return new Line(pts, sides, width);
	}

	/**
	 * The top of the ground in the block column at (x, z), within {@link #MAX_STEP} of {@code near}; NaN where a wall
	 * rises there, the ground drops away or water covers it. Leaves, plants and other things without collision are
	 * looked through; a snow layer counts as ground.
	 */
	private static double surface(ClientLevel level, double x, double z, double near) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		int base = Mth.floor(near + 0.01);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int by = base + 2; by >= base - 3; by--) {
			p.set(bx, by, bz);
			BlockState state = level.getBlockState(p);
			if (!state.getFluidState().isEmpty()) return Double.NaN;
			double top;
			if (state.is(Blocks.SNOW)) {
				top = state.getShape(level, p).max(Direction.Axis.Y);
			} else {
				VoxelShape shape = state.getCollisionShape(level, p);
				if (shape.isEmpty() || state.is(BlockTags.LEAVES)) continue;
				top = shape.max(Direction.Axis.Y);
				if (top > 1.0) return Double.NaN; // a fence or a wall
			}
			if (by == base + 2) return Double.NaN; // solid right up there: a wall too high to climb
			return by + top;
		}
		return Double.NaN;
	}

	/** Points along the cracks round {@code centre} still standing (for the dust that sprays out of them). */
	public static List<Vec3> points(Vec3 centre, double within) {
		List<Vec3> out = new ArrayList<>();
		for (Cracks c : ALL) {
			if (c.centre.distanceToSqr(centre) > within * within) continue;
			for (Line l : c.lines) out.addAll(l.pts);
		}
		return out;
	}

	static void render(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		Iterator<Cracks> it = ALL.iterator();
		while (it.hasNext()) {
			Cracks c = it.next();
			float t = (float) (now - c.start);
			if (t > c.life) {
				it.remove();
				continue;
			}
			float grow = Mth.clamp(t / GROW_TICKS, 0f, 1f);
			float fade = Mth.clamp((c.life - t) / FADE_TICKS, 0f, 1f);
			int light = EarthVisualsRenderer.lightAt(level, c.centre.add(0, 1, 0));
			int color = (int) (fade * 235) << 24 | 0x1A1714;
			pose.pushPose();
			pose.translate(-cam.x, -cam.y, -cam.z);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(EarthModels.ROCK), (p, buffer) -> {
				for (Line l : c.lines) {
					int shown = Math.max(1, (int) ((l.pts.size() - 1) * grow));
					for (int i = 0; i < shown; i++) {
						float w = l.width * (1f - i / (float) l.pts.size()) + 0.04f;
						quad(p, buffer, l.pts.get(i), l.pts.get(i + 1), l.sides.get(i), w, color, light);
					}
				}
			});
			pose.popPose();
		}
	}

	/**
	 * A strip from {@code a} to {@code b}, {@code w} wide: across the ground (spreading along the horizontal
	 * {@code side}), or on a step's face (a side with y = 1: spreading along its x and z).
	 */
	private static void quad(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 side, float w, int color, int light) {
		boolean face = side.y != 0;
		Vec3 s = face ? new Vec3(side.x, 0, side.z) : side;
		if (s.lengthSqr() < 1e-6 || a.distanceToSqr(b) < 1e-8) return;
		s = s.normalize().scale(w * 0.5);
		Vec3[] v = {a.subtract(s), a.add(s), b.add(s), b.subtract(s)};
		float[][] uv = {{0, 0}, {0.25f, 0}, {0.25f, 1}, {0, 1}};
		float nx = face ? (float) (side.z) : 0f, ny = face ? 0f : 1f, nz = face ? (float) (side.x) : 0f;
		for (int k = 0; k < 4; k++) {
			buffer.addVertex(p, (float) v[k].x, (float) v[k].y, (float) v[k].z).setColor(color).setUv(uv[k][0], uv[k][1])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
		}
		// and the back, so it shows whichever way the quad's winding faces
		for (int k = 3; k >= 0; k--) {
			buffer.addVertex(p, (float) v[k].x, (float) v[k].y, (float) v[k].z).setColor(color).setUv(uv[k][0], uv[k][1])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
		}
	}
}
