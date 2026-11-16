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
 * Draws the Koizilla's whirlpool as a real funnel in the sea (decision 129; round 20 laid a turning disc on the water,
 * which the owner called a 2D plate). The sea's own surface is not drawn inside it ({@link WhirlpoolHoles} and the fluid
 * renderer's mixin), and in its place a funnel of water turns down into the sea: shallow at the rim, steeper and
 * steeper towards the eye, {@code depth} blocks down at the throat, where it narrows into a dark shaft with La's blue
 * light far below. Its wall is the dark turning sea with spiral arms painted in it, foam streaks run down it faster
 * than the water (everything turns faster nearer the eye), light ripples over it and a heaving ring of foam stands round
 * the rim. Opening and closing it grows and fills in with the whirlpool's strength; outside the funnel's rim, up to the
 * whirlpool's full radius, a flat ring of sea stands in for the hidden surface.
 */
public class WhirlpoolRenderer extends EntityRenderer<WhirlpoolEntity, WhirlpoolRenderer.State> {
	private static final Identifier SEA = AvatarBending.id("textures/entity/koizilla/whirlpool.png");
	private static final Identifier FOAM = AvatarBending.id("textures/entity/koizilla/whirlpool_foam.png");
	private static final Identifier CAUSTICS = AvatarBending.id("textures/entity/koizilla/caustics.png");
	private static final int SEGMENTS = 72, RINGS = 30;
	private static final float TWO_PI = (float) (Math.PI * 2);
	/** Where the funnel's wall ends and its shaft begins, as a part of the radius. */
	private static final float THROAT = 0.12f;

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
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SEA), (p, b) -> {
				wall(st, p, b, 0f, 0.004f, true);
				sea(st, p, b);
				shaft(st, p, b);
			});
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(FOAM), (p, b) -> wall(st, p, b, 0.18f, 0.009f, false));
			collector.order(3).submitCustomGeometry(pose, RenderTypes.energySwirl(CAUSTICS, 0f, (-st.time * 0.004f) % 1f), (p, b) -> shimmer(st, p, b));
			collector.order(3).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(FOAM), (p, b) -> rim(st, p, b));
			collector.order(4).submitCustomGeometry(pose, SoftGlow.type(), (p, b) -> eye(st, p, b));
		}
		super.submit(st, pose, collector, camera);
	}

	/** The funnel's rim radius right now (it opens and closes with its strength). */
	private static float rimRadius(State st) {
		return st.radius * (0.55f + 0.45f * st.strength);
	}

	/** How deep the funnel's wall is at {@code r} (0 the eye, 1 the rim): shallow at the rim, steeper towards the eye. */
	static float drop(State st, float r) {
		float t = Mth.clamp((1f - r) / (1f - THROAT), 0f, 1f);
		return st.depth * st.strength * (float) Math.pow(t, 2.2);
	}

	/** How far round the water at {@code r} has turned: much faster near the eye. */
	private static float turn(State st, float r, float speed) {
		return st.time * speed * (1f + 2.6f / (0.25f + r * 3f)) * st.strength;
	}

	/**
	 * The funnel's wall from its rim down to the throat, {@code lift} blocks off it (the foam rides on the water): its
	 * texture laid on as a disc (the spiral is painted in it) and each ring turned by its own angle, so the arms wind
	 * tighter as they go down. {@code sea}: the dark water, darkening with depth; otherwise the foam streaks.
	 */
	private static void wall(State st, PoseStack.Pose p, VertexConsumer b, float lift, float speed, boolean sea) {
		float R = rimRadius(st);
		for (int ring = 0; ring < RINGS; ring++) {
			float r0 = 1f - (1f - THROAT) * ring / (float) RINGS, r1 = 1f - (1f - THROAT) * (ring + 1) / (float) RINGS;
			float t0 = turn(st, r0, speed), t1 = turn(st, r1, speed);
			float a0 = sea ? alphaSea(st, r0) : alphaFoam(st, r0), a1 = sea ? alphaSea(st, r1) : alphaFoam(st, r1);
			for (int s = 0; s < SEGMENTS; s++) {
				float g0 = s * TWO_PI / SEGMENTS, g1 = (s + 1) * TWO_PI / SEGMENTS;
				corner(b, p, st, R, r0, g0, t0, lift, a0, sea);
				corner(b, p, st, R, r0, g1, t0, lift, a0, sea);
				corner(b, p, st, R, r1, g1, t1, lift, a1, sea);
				corner(b, p, st, R, r1, g0, t1, lift, a1, sea);
			}
		}
	}

	private static float alphaSea(State st, float r) {
		return Mth.clamp(0.82f + 0.16f * (1f - r), 0f, 1f) * Math.min(1f, st.strength * 3f);
	}

	private static float alphaFoam(State st, float r) {
		// foam thick near the rim, in streaks down the wall, thin near the throat
		return st.strength * (0.35f + 0.55f * Mth.clamp((r - 0.2f) / 0.6f, 0f, 1f));
	}

	private static void corner(VertexConsumer b, PoseStack.Pose p, State st, float R, float r, float g, float turn, float lift, float alpha, boolean sea) {
		float x = Mth.cos(g) * r * R, z = Mth.sin(g) * r * R;
		float y = -drop(st, r) + lift;
		// the texture's own polar spiral, turned by this ring's angle
		float tg = g - turn;
		float u = 0.5f + Mth.cos(tg) * r * 0.5f, v = 0.5f + Mth.sin(tg) * r * 0.5f;
		// deeper water is darker; the foam is white
		int rgb = sea ? KoizillaRenderer.scale(0xFFFFFF, 0.55f + 0.45f * r) : 0xFFFFFF;
		int a = (int) (Mth.clamp(alpha, 0f, 1f) * 255);
		// the wall's normal leans in towards the eye as it steepens
		float slope = (drop(st, Math.max(0f, r - 0.02f)) - drop(st, r)) / Math.max(0.01f, 0.02f * R);
		float nl = Mth.sqrt(1f + slope * slope);
		b.addVertex(p, x, y, z).setColor(a << 24 | rgb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT)
				.setNormal(p, -Mth.cos(g) * slope / nl, 1f / nl, -Mth.sin(g) * slope / nl);
	}

	/**
	 * The flat ring of sea round the funnel up to the whirlpool's full radius (the sea's own surface is hidden there):
	 * calm water at the edge, already turning towards the rim.
	 */
	private static void sea(State st, PoseStack.Pose p, VertexConsumer b) {
		float R = rimRadius(st), full = st.radius * 1.02f;
		if (full <= R + 0.05f) return;
		float turnRim = turn(st, 1f, 0.004f);
		for (int s = 0; s < SEGMENTS; s++) {
			float g0 = s * TWO_PI / SEGMENTS, g1 = (s + 1) * TWO_PI / SEGMENTS;
			flat(b, p, R, g0, turnRim, 0.95f);
			flat(b, p, R, g1, turnRim, 0.95f);
			flat(b, p, full, g1, turnRim * 0.3f, 0.9f);
			flat(b, p, full, g0, turnRim * 0.3f, 0.9f);
		}
	}

	private static void flat(VertexConsumer b, PoseStack.Pose p, float r, float g, float turn, float alpha) {
		float x = Mth.cos(g) * r, z = Mth.sin(g) * r;
		float u = 0.5f + Mth.cos(g - turn) * 0.49f, v = 0.5f + Mth.sin(g - turn) * 0.49f;
		b.addVertex(p, x, -0.02f, z).setColor((int) (alpha * 255) << 24 | 0xFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
	}

	/** The dark shaft below the throat, narrowing as it goes down into the dark. */
	private static void shaft(State st, PoseStack.Pose p, VertexConsumer b) {
		float R = rimRadius(st);
		float top = -drop(st, THROAT), r0 = THROAT * R;
		float bottom = top - st.depth * 0.6f * st.strength, r1 = r0 * 0.35f;
		float turn = turn(st, THROAT, 0.006f);
		for (int s = 0; s < SEGMENTS / 2; s++) {
			float g0 = s * TWO_PI / (SEGMENTS / 2f), g1 = (s + 1) * TWO_PI / (SEGMENTS / 2f);
			shaftCorner(b, p, r0, top, g0, turn, 0.85f, 0.4f);
			shaftCorner(b, p, r0, top, g1, turn, 0.85f, 0.4f);
			shaftCorner(b, p, r1, bottom, g1, turn * 1.5f, 1f, 0.1f);
			shaftCorner(b, p, r1, bottom, g0, turn * 1.5f, 1f, 0.1f);
		}
	}

	private static void shaftCorner(VertexConsumer b, PoseStack.Pose p, float r, float y, float g, float turn, float alpha, float light) {
		float x = Mth.cos(g) * r, z = Mth.sin(g) * r;
		float u = 0.5f + Mth.cos(g - turn) * 0.08f, v = 0.5f + Mth.sin(g - turn) * 0.08f;
		b.addVertex(p, x, y, z).setColor((int) (alpha * 255) << 24 | KoizillaRenderer.scale(0xFFFFFF, light)).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, -Mth.cos(g), 0f, -Mth.sin(g));
	}

	/** Light rippling over the turning wall. */
	private static void shimmer(State st, PoseStack.Pose p, VertexConsumer b) {
		float R = rimRadius(st);
		int rings = 14;
		for (int ring = 0; ring < rings; ring++) {
			float r0 = 1f - (1f - THROAT) * ring / (float) rings, r1 = 1f - (1f - THROAT) * (ring + 1) / (float) rings;
			float k0 = st.strength * 0.5f * r0, k1 = st.strength * 0.5f * r1;
			float t0 = turn(st, r0, 0.006f), t1 = turn(st, r1, 0.006f);
			for (int s = 0; s < 48; s++) {
				float g0 = s * TWO_PI / 48, g1 = (s + 1) * TWO_PI / 48;
				shimmerCorner(b, p, st, R, r0, g0, t0, k0);
				shimmerCorner(b, p, st, R, r0, g1, t0, k0);
				shimmerCorner(b, p, st, R, r1, g1, t1, k1);
				shimmerCorner(b, p, st, R, r1, g0, t1, k1);
			}
		}
	}

	private static void shimmerCorner(VertexConsumer b, PoseStack.Pose p, State st, float R, float r, float g, float turn, float k) {
		float x = Mth.cos(g) * r * R, z = Mth.sin(g) * r * R;
		float u = (Mth.cos(g - turn) * r) * 3f, v = (Mth.sin(g - turn) * r) * 3f;
		b.addVertex(p, x, -drop(st, r) + 0.25f, z).setColor(0xFF000000 | KoizillaRenderer.scale(0x2F6E9E, k)).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
	}

	/** The ring of foam heaped up and tumbling round the rim, where the sea starts to fall in. */
	private static void rim(State st, PoseStack.Pose p, VertexConsumer b) {
		float R = rimRadius(st);
		int seg = 120;
		float turn = st.time * 0.012f * st.strength;
		for (int s = 0; s < seg; s++) {
			float g0 = s * TWO_PI / seg, g1 = (s + 1) * TWO_PI / seg;
			// three bands: the outer foot on the sea, the crest, the inner face going over into the funnel
			float[] rs = {1.1f, 1.0f, 0.9f};
			float[] hs = {0.1f, 0.9f + 0.6f * st.strength, -drop(st, 0.9f) + 0.1f};
			for (int band = 0; band < 2; band++) {
				float ra = rs[band], rb = rs[band + 1];
				float ha0 = hs[band] * heave(st, g0, band), ha1 = hs[band] * heave(st, g1, band);
				float hb0 = hs[band + 1] * heave(st, g0, band + 1), hb1 = hs[band + 1] * heave(st, g1, band + 1);
				int aa = (int) (255 * st.strength * (band == 0 ? 0.55f : 0.9f)), ab = (int) (255 * st.strength * (band == 0 ? 0.9f : 0.35f));
				rimCorner(b, p, R * ra, g0, ha0, aa, g0 - turn, ra);
				rimCorner(b, p, R * ra, g1, ha1, aa, g1 - turn, ra);
				rimCorner(b, p, R * rb, g1, hb1, ab, g1 - turn, rb);
				rimCorner(b, p, R * rb, g0, hb0, ab, g0 - turn, rb);
			}
		}
	}

	/** The rim rises and falls as the water piles up and slides in (the inner face, below the sea, stays put). */
	private static float heave(State st, float g, int band) {
		if (band == 2) return 1f;
		return 0.75f + 0.25f * Mth.sin(g * 7f + st.time * 0.13f) + 0.15f * Mth.sin(g * 13f - st.time * 0.21f);
	}

	private static void rimCorner(VertexConsumer b, PoseStack.Pose p, float r, float g, float h, int alpha, float tg, float rr) {
		float x = Mth.cos(g) * r, z = Mth.sin(g) * r;
		float u = 0.5f + Mth.cos(tg) * rr * 0.45f, v = 0.5f + Mth.sin(tg) * rr * 0.45f;
		b.addVertex(p, x, 0.05f + h, z).setColor(Mth.clamp(alpha, 0, 255) << 24 | 0xFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
	}

	/** La's light deep in the throat, and a little of it on the wall above. */
	private static void eye(State st, PoseStack.Pose p, VertexConsumer b) {
		float pulse = 0.8f + 0.2f * Mth.sin(st.time * 0.09f);
		float k = st.strength * pulse;
		float R = rimRadius(st);
		float throat = -drop(st, THROAT);
		float deep = throat - st.depth * 0.6f * st.strength;
		SoftGlow.blob(p, b, 0f, deep + 1f, 0f, R * 0.06f, KoizillaRenderer.scale(0xDFF6FF, 0.9f * k));
		SoftGlow.ellipsoid(p, b, 0f, deep + 2f, 0f, R * 0.12f, st.depth * 0.4f, R * 0.12f, KoizillaRenderer.scale(0x3F9EEF, 0.6f * k));
		SoftGlow.ellipsoid(p, b, 0f, throat * 0.6f, 0f, R * 0.35f, st.depth * 0.3f, R * 0.35f, KoizillaRenderer.scale(0x1E5FA8, 0.25f * k));
	}
}
