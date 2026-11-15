package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.entity.WhirlpoolEntity;

/**
 * Draws the Koizilla's whirlpool (decision 128). The sea's own surface stays where it is (a hole cut into it would only
 * show under the flat water), so the whirlpool is drawn lying on the water: a wide disc of dark, turning sea painted
 * with spiral arms that sink towards a black eye, a second disc of foam streaks turning faster over it, light rippling
 * over both, a ring of churning foam heaped up round the rim, and La's blue light glowing deep in the eye. Everything
 * turns faster nearer the middle; it opens and closes with the whirlpool's strength.
 */
public class WhirlpoolRenderer extends EntityRenderer<WhirlpoolEntity, WhirlpoolRenderer.State> {
	private static final Identifier SEA = AvatarBending.id("textures/entity/koizilla/whirlpool.png");
	private static final Identifier FOAM = AvatarBending.id("textures/entity/koizilla/whirlpool_foam.png");
	private static final Identifier CAUSTICS = AvatarBending.id("textures/entity/koizilla/caustics.png");
	private static final int SEGMENTS = 64, RINGS = 18;
	private static final float TWO_PI = (float) (Math.PI * 2);

	public static class State extends EntityRenderState {
		float radius, strength, time, depth;
	}

	public WhirlpoolRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected boolean affectedByCulling(WhirlpoolEntity entity) {
		return false;
	}

	@Override
	public void extractRenderState(WhirlpoolEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.radius = entity.radius();
		state.strength = entity.strength(partialTick);
		state.time = entity.tickCount + partialTick;
		state.depth = entity.depth();
	}

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (st.strength > 0.01f && st.radius > 0.5f) {
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SEA), (p, b) -> disc(st, p, b, 0.06f, 1.0f, 0.004f, true));
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(FOAM), (p, b) -> disc(st, p, b, 0.14f, 1.08f, 0.009f, false));
			collector.order(3).submitCustomGeometry(pose, RenderTypes.energySwirl(CAUSTICS, 0f, (-st.time * 0.004f) % 1f),
					(p, b) -> shimmer(st, p, b));
			collector.order(3).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(FOAM), (p, b) -> rim(st, p, b));
			collector.order(4).submitCustomGeometry(pose, SoftGlow.type(), (p, b) -> eye(st, p, b));
		}
		super.submit(st, pose, collector, camera);
	}

	/** How far round the water at {@code r} (0 the eye, 1 the rim) has turned: much faster near the eye. */
	private static float turn(State st, float r, float speed) {
		return st.time * speed * (1f + 2.6f / (0.25f + r * 3f)) * st.strength;
	}

	/**
	 * A disc of the whirlpool, {@code lift} above the water: its texture is laid on flat (the spiral is painted in it) and
	 * each ring of it turned by its own angle, so the arms wind tighter as they go in. {@code sea}: the dark water, which
	 * fades into the sea round it; otherwise the foam.
	 */
	private static void disc(State st, PoseStack.Pose p, VertexConsumer b, float lift, float extent, float speed, boolean sea) {
		float R = st.radius * extent * (0.55f + 0.45f * st.strength);
		for (int ring = 0; ring < RINGS; ring++) {
			float r0 = ring / (float) RINGS, r1 = (ring + 1) / (float) RINGS;
			// rings closer together near the eye, where the turning is fastest
			r0 = r0 * r0 * 0.4f + r0 * 0.6f;
			r1 = r1 * r1 * 0.4f + r1 * 0.6f;
			float a0 = sea ? alphaSea(r0, st) : alphaFoam(r0, st), a1 = sea ? alphaSea(r1, st) : alphaFoam(r1, st);
			float t0 = turn(st, r0, speed), t1 = turn(st, r1, speed);
			for (int s = 0; s < SEGMENTS; s++) {
				float g0 = s * TWO_PI / SEGMENTS, g1 = (s + 1) * TWO_PI / SEGMENTS;
				corner(b, p, st, R, r0, g0, t0, lift, a0, sea);
				corner(b, p, st, R, r0, g1, t0, lift, a0, sea);
				corner(b, p, st, R, r1, g1, t1, lift, a1, sea);
				corner(b, p, st, R, r1, g0, t1, lift, a1, sea);
			}
		}
	}

	/** The dark sea is clear at its edge (it becomes the sea) and dense towards the eye. */
	private static float alphaSea(float r, State st) {
		float edge = 1f - Mth.clamp((r - 0.72f) / 0.28f, 0f, 1f);
		return st.strength * (0.55f + 0.4f * (1f - r)) * edge;
	}

	private static float alphaFoam(float r, State st) {
		float edge = 1f - Mth.clamp((r - 0.8f) / 0.2f, 0f, 1f);
		float eye = Mth.clamp((r - 0.06f) / 0.12f, 0f, 1f);
		return st.strength * 0.85f * edge * eye;
	}

	private static void corner(VertexConsumer b, PoseStack.Pose p, State st, float R, float r, float g, float turn, float lift, float alpha, boolean sea) {
		float x = Mth.cos(g) * r * R, z = Mth.sin(g) * r * R;
		// the texture's own polar spiral, turned by this ring's angle
		float tg = g - turn;
		float u = 0.5f + Mth.cos(tg) * r * 0.5f, v = 0.5f + Mth.sin(tg) * r * 0.5f;
		// the foam stands a little higher towards the rim; the dark sea sinks a hair towards the eye (still above the water)
		float y = lift + (sea ? 0f : 0.25f * r);
		int a = (int) (Mth.clamp(alpha, 0f, 1f) * 255);
		b.addVertex(p, x, y, z).setColor(a << 24 | 0xFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT)
				.setNormal(p, 0f, 1f, 0f);
	}

	/** Light rippling over the turning water. */
	private static void shimmer(State st, PoseStack.Pose p, VertexConsumer b) {
		float R = st.radius * (0.55f + 0.45f * st.strength);
		int rings = 10;
		for (int ring = 0; ring < rings; ring++) {
			float r0 = ring / (float) rings, r1 = (ring + 1) / (float) rings;
			float k0 = st.strength * 0.5f * (1f - r0), k1 = st.strength * 0.5f * (1f - r1);
			float t0 = turn(st, r0, 0.006f), t1 = turn(st, r1, 0.006f);
			for (int s = 0; s < 48; s++) {
				float g0 = s * TWO_PI / 48, g1 = (s + 1) * TWO_PI / 48;
				shimmerCorner(b, p, R, r0, g0, t0, k0);
				shimmerCorner(b, p, R, r0, g1, t0, k0);
				shimmerCorner(b, p, R, r1, g1, t1, k1);
				shimmerCorner(b, p, R, r1, g0, t1, k1);
			}
		}
	}

	private static void shimmerCorner(VertexConsumer b, PoseStack.Pose p, float R, float r, float g, float turn, float k) {
		float x = Mth.cos(g) * r * R, z = Mth.sin(g) * r * R;
		float u = (Mth.cos(g - turn) * r) * 3f, v = (Mth.sin(g - turn) * r) * 3f;
		b.addVertex(p, x, 0.2f, z).setColor(0xFF000000 | KoizillaRenderer.scale(0x2F6E9E, k)).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
	}

	/** The ring of foam heaped up and tumbling round the rim. */
	private static void rim(State st, PoseStack.Pose p, VertexConsumer b) {
		float R = st.radius * (0.55f + 0.45f * st.strength);
		int seg = 96;
		float turn = st.time * 0.012f * st.strength;
		for (int s = 0; s < seg; s++) {
			float g0 = s * TWO_PI / seg, g1 = (s + 1) * TWO_PI / seg;
			// three bands: the outer foot, the crest, the inner face falling into the turning water
			float[] rs = {1.12f, 1.0f, 0.86f};
			float[] hs = {0.15f, 1.0f + 0.5f * st.strength, 0.25f};
			for (int band = 0; band < 2; band++) {
				float ra = rs[band], rb = rs[band + 1];
				float ha0 = hs[band] * heave(st, g0), ha1 = hs[band] * heave(st, g1), hb0 = hs[band + 1] * heave(st, g0), hb1 = hs[band + 1] * heave(st, g1);
				int aa = (int) (255 * st.strength * (band == 0 ? 0.6f : 0.85f)), ab = (int) (255 * st.strength * (band == 0 ? 0.95f : 0.4f));
				rimCorner(b, p, R * ra, g0, ha0, aa, g0 - turn, ra);
				rimCorner(b, p, R * ra, g1, ha1, aa, g1 - turn, ra);
				rimCorner(b, p, R * rb, g1, hb1, ab, g1 - turn, rb);
				rimCorner(b, p, R * rb, g0, hb0, ab, g0 - turn, rb);
			}
		}
	}

	/** The rim rises and falls as the water piles up and slides in. */
	private static float heave(State st, float g) {
		return 0.75f + 0.25f * Mth.sin(g * 7f + st.time * 0.13f) + 0.15f * Mth.sin(g * 13f - st.time * 0.21f);
	}

	private static void rimCorner(VertexConsumer b, PoseStack.Pose p, float r, float g, float h, int alpha, float tg, float rr) {
		float x = Mth.cos(g) * r, z = Mth.sin(g) * r;
		float u = 0.5f + Mth.cos(tg) * rr * 0.45f, v = 0.5f + Mth.sin(tg) * rr * 0.45f;
		b.addVertex(p, x, 0.1f + h, z).setColor(Mth.clamp(alpha, 0, 255) << 24 | 0xFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
	}

	/** La's light deep in the eye. */
	private static void eye(State st, PoseStack.Pose p, VertexConsumer b) {
		float pulse = 0.8f + 0.2f * Mth.sin(st.time * 0.09f);
		float k = st.strength * pulse;
		float R = st.radius * (0.55f + 0.45f * st.strength);
		SoftGlow.blob(p, b, 0f, 0.4f, 0f, R * 0.07f, KoizillaRenderer.scale(0xDFF6FF, 0.8f * k));
		SoftGlow.ellipsoid(p, b, 0f, 0.3f, 0f, R * 0.22f, 1.2f, R * 0.22f, KoizillaRenderer.scale(0x3F9EEF, 0.55f * k));
		SoftGlow.ellipsoid(p, b, 0f, 0.2f, 0f, R * 0.6f, 0.8f, R * 0.6f, KoizillaRenderer.scale(0x1E5FA8, 0.25f * k));
	}
}
