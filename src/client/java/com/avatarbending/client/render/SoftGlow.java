package com.avatarbending.client.render;

import java.util.Arrays;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * Soft light added to the picture (decision 125): the glow round a blade of fire, a firebird or the point where two
 * beams meet. A blob is three crossed squares of a round gaussian texture, so it reads as a ball of light from every
 * side; a streak is the same stretched along a line. The colour is the brightness: black adds nothing. (26.3 blends
 * this render type by alpha rather than adding it, so the brightness is drawn as alpha: {@link #haze}.)
 */
public final class SoftGlow {
	private static final Identifier SOFT = AvatarBending.id("textures/entity/avatar/eye_glow.png");
	private static final float[][] CORNER = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
	private static final float[][] UV = {{0f, 0f}, {1f, 0f}, {1f, 1f}, {0f, 1f}};

	private SoftGlow() {
	}

	/** The additive render type every blob and streak is drawn with. */
	public static RenderType type() {
		return RenderTypes.eyes(SOFT);
	}

	/** {@link #type()} for fire and air: blended together with see-through blocks ({@link #over(Identifier)}). */
	public static RenderType overType() {
		return over(SOFT);
	}

	/**
	 * The render type of fire and air sprites and glows (decision 133). {@code eyes} is drawn before see-through blocks
	 * (ice, water, stained glass) and writes no depth, so those blocks were then painted over it: fire shot over ice
	 * vanished wherever ice lay behind it and showed only against the grass beside. The translucent entity type is
	 * blended in the same pass as those blocks, so the fire shows in front of the ice. It blends by alpha just like
	 * {@code eyes}, and draws at full light.
	 */
	public static RenderType over(Identifier texture) {
		return RenderTypes.entityTranslucentEmissive(texture);
	}

	/**
	 * The colour a blob is drawn with: the render type blends by alpha (it does not add, decision 127), so a dim colour
	 * would lay a dark haze over the picture. The brightness becomes the alpha instead, over the colour at full strength:
	 * a dim light is a faint one, never a dark one.
	 */
	static int haze(int rgb) {
		int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
		int m = Math.max(r, Math.max(g, b));
		if (m <= 2) return 0;
		float k = 255f / m;
		return m << 24 | Math.min(255, Math.round(r * k)) << 16 | Math.min(255, Math.round(g * k)) << 8 | Math.min(255, Math.round(b * k));
	}

	/** A ball of light of radius {@code r} at ({@code x}, {@code y}, {@code z}) in the pose's space. */
	public static void blob(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float r, int rgb) {
		ellipsoid(p, buffer, x, y, z, r, r, r, rgb);
	}

	/** {@link #blob} for {@link #overType()}, which culls nothing: each square goes once (twice would double it). */
	public static void blobOver(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float r, int rgb) {
		ellipsoid(p, buffer, x, y, z, r, r, r, rgb, 1);
	}

	/** {@link #ellipsoid} for {@link #overType()}: each square goes once. */
	public static void ellipsoidOver(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float rx, float ry, float rz, int rgb) {
		ellipsoid(p, buffer, x, y, z, rx, ry, rz, rgb, 1);
	}

	/** A blob stretched to the half sizes {@code rx}, {@code ry}, {@code rz} along the pose's axes. */
	public static void ellipsoid(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float rx, float ry, float rz, int rgb) {
		ellipsoid(p, buffer, x, y, z, rx, ry, rz, rgb, 2);
	}

	/** The squares of a blob, each sent {@code windings} times (both ways round for {@link #type()}, which culls). */
	private static void ellipsoid(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float rx, float ry, float rz, int rgb,
			int windings) {
		int color = haze(rgb);
		if (color == 0) return;
		for (int plane = 0; plane < 3; plane++) {
			for (int pass = 0; pass < windings; pass++) {
				for (int k = 0; k < 4; k++) {
					int i = pass == 0 ? k : 3 - k;
					float a = CORNER[i][0], b = CORNER[i][1];
					float vx = plane == 2 ? 0f : a * rx;
					float vy = plane == 0 ? b * ry : plane == 2 ? a * ry : 0f;
					float vz = plane == 0 ? 0f : b * rz;
					buffer.addVertex(p, x + vx, y + vy, z + vz).setColor(color).setUv(UV[i][0], UV[i][1]).setOverlay(OverlayTexture.NO_OVERLAY)
							.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
				}
			}
		}
	}

	/**
	 * Balls of light turned to the eye (decision 135): one square each, faced to the camera the way the fire and air
	 * sprites are ({@link Vfx#billboard}, {@link Vfx#emit}), so a ball shows the same from every side and never as a
	 * crossed square seen edge on. The trials' orb and rings are drawn this way. Gathered first, then sent in one go.
	 */
	public static final class Facing {
		private final float ex, ey, ez;
		private final float[] quad = new float[20];
		private float[] pos = new float[20 * 16];
		private int[] col = new int[16];
		private int n;

		/** {@code eye}: the camera in the pose's own space (for an entity, the camera's position minus the entity's). */
		public Facing(Vec3 eye) {
			this.ex = (float) eye.x;
			this.ey = (float) eye.y;
			this.ez = (float) eye.z;
		}

		/** A ball of radius {@code r} at ({@code x}, {@code y}, {@code z}); the colour is its brightness ({@link #haze}). */
		public void ball(float x, float y, float z, float r, int rgb) {
			int c = haze(rgb);
			if (c == 0 || !Vfx.billboard(quad, x, y, z, ex, ey, ez, r, r, 0f, 0f, 0f, 1f, 1f)) return;
			if (n == col.length) {
				pos = Arrays.copyOf(pos, pos.length * 2);
				col = Arrays.copyOf(col, col.length * 2);
			}
			System.arraycopy(quad, 0, pos, n * 20, 20);
			col[n++] = c;
		}

		/** Sends the balls gathered so far, with {@link #overType()}, in layer {@code order}. */
		public void submit(PoseStack pose, SubmitNodeCollector collector, int order) {
			submit(pose, collector, order, overType());
		}

		/** Sends the balls gathered so far with a texture of their own ({@link SoftGlow#over(Identifier)}). */
		public void submit(PoseStack pose, SubmitNodeCollector collector, int order, RenderType type) {
			if (n == 0) return;
			float[] p2 = Arrays.copyOf(pos, n * 20);
			int[] c2 = Arrays.copyOf(col, n);
			collector.order(order).submitCustomGeometry(pose, type, (p, b) -> Vfx.emit(p, b, p2, c2));
		}
	}
}
