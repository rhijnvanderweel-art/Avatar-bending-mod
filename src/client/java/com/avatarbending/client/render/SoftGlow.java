package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * Soft light added to the picture (decision 125): the glow round a blade of fire, a firebird or the point where two
 * beams meet. A blob is three crossed squares of a round gaussian texture drawn additively, so it reads as a ball of
 * light from every side; a streak is the same stretched along a line. The colour is the brightness: black adds nothing.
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

	/** A ball of light of radius {@code r} at ({@code x}, {@code y}, {@code z}) in the pose's space. */
	public static void blob(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float r, int rgb) {
		ellipsoid(p, buffer, x, y, z, r, r, r, rgb);
	}

	/** A blob stretched to the half sizes {@code rx}, {@code ry}, {@code rz} along the pose's axes. */
	public static void ellipsoid(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float rx, float ry, float rz, int rgb) {
		int color = 0xFF000000 | (rgb & 0xFFFFFF);
		for (int plane = 0; plane < 3; plane++) {
			for (int pass = 0; pass < 2; pass++) {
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
}
