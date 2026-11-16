package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * Fire particles from white sprites, coloured in code so the same sprites serve orange and blue fire: flames that
 * rise, shrink and cool from white-yellow to red (or white-cyan to deep blue); embers that drift up and flicker; smoke
 * that rises, grows and fades; short lightning sparks; sandy earthbending dust that billows out and settles. Flames,
 * embers and sparks are fully lit, so they glow at night.
 */
public class FireParticle extends SingleQuadParticle {
	public enum Style { FLAME, EMBER, SMOKE, SPARK, DUST }

	private static final int FULL_BRIGHT = 0xF000F0;
	private final SpriteSet sprites;
	private final Style style;
	private final boolean blue;
	private final float startSize;
	private final float spin;

	protected FireParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites,
			Style style, boolean blue, RandomSource random) {
		super(level, x, y, z, xd, yd, zd, sprites.first());
		this.sprites = sprites;
		this.style = style;
		this.blue = blue;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		this.hasPhysics = false;
		this.gravity = 0f;
		switch (style) {
			case FLAME -> {
				this.lifetime = 10 + random.nextInt(7);
				this.quadSize = 0.17f + random.nextFloat() * 0.16f;
				this.friction = 0.88f;
				this.alpha = 0.95f;
			}
			case EMBER -> {
				this.lifetime = 18 + random.nextInt(18);
				this.quadSize = 0.06f + random.nextFloat() * 0.05f;
				this.friction = 0.94f;
				this.alpha = 1f;
			}
			case SMOKE -> {
				this.lifetime = 24 + random.nextInt(16);
				this.quadSize = 0.22f + random.nextFloat() * 0.18f;
				this.friction = 0.9f;
				this.alpha = 0.45f;
			}
			case DUST -> {
				this.lifetime = 30 + random.nextInt(25);
				this.quadSize = 0.35f + random.nextFloat() * 0.35f;
				this.friction = 0.86f;
				this.alpha = 0.55f;
			}
			case SPARK -> {
				this.lifetime = 4 + random.nextInt(4);
				this.quadSize = 0.12f + random.nextFloat() * 0.1f;
				this.friction = 0.8f;
				this.alpha = 1f;
			}
		}
		this.startSize = this.quadSize;
		this.spin = style == Style.FLAME || style == Style.SMOKE || style == Style.DUST ? (random.nextFloat() - 0.5f) * 0.12f : 0f;
		this.roll = random.nextFloat() * (style == Style.FLAME ? 0.5f : (float) Math.PI * 2) - (style == Style.FLAME ? 0.25f : 0f);
		this.oRoll = this.roll;
		color(0f);
		setSpriteFromAge(sprites);
	}

	/** Colour over life (0..1): flames cool from a hot core colour to the edge colour, embers flicker, sparks stay bright. */
	private void color(float t) {
		switch (style) {
			case FLAME -> {
				if (blue) set(lerp(0.88f, 0.15f, t), lerp(0.97f, 0.35f, t), 1f);
				else set(1f, lerp(0.92f, 0.28f, t), lerp(0.62f, 0.05f, t));
			}
			case EMBER -> {
				float f = 0.75f + 0.25f * (float) Math.sin((age + random.nextFloat()) * 1.7f);
				if (blue) set(0.45f * f, 0.75f * f, 1f * f);
				else set(1f * f, 0.62f * f, 0.2f * f);
			}
			case SMOKE -> {
				float g = lerp(0.42f, 0.28f, t);
				set(g, g, g * (blue ? 1.12f : 1f));
			}
			case DUST -> {
				float g = 0.9f + 0.1f * (1f - t);
				set(0.78f * g, 0.68f * g, 0.52f * g);
			}
			case SPARK -> {
				if (blue) set(0.68f, 0.6f, 1f);
				else set(0.92f, 0.96f, 1f);
			}
		}
	}

	private void set(float r, float g, float b) {
		this.rCol = Math.min(1f, r);
		this.gCol = Math.min(1f, g);
		this.bCol = Math.min(1f, b);
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	@Override
	public void tick() {
		super.tick();
		if (!isAlive()) return;
		setSpriteFromAge(sprites);
		oRoll = roll;
		roll += spin;
		float t = age / (float) lifetime;
		color(t);
		switch (style) {
			case FLAME -> {
				yd += 0.012;
				quadSize = startSize * (1f - t * 0.55f);
				alpha = 0.95f * (1f - t * t);
			}
			case EMBER -> {
				yd += 0.004;
				xd += (random.nextFloat() - 0.5f) * 0.01f;
				zd += (random.nextFloat() - 0.5f) * 0.01f;
				alpha = 1f - t * t;
			}
			case SMOKE -> {
				yd += 0.006;
				quadSize = startSize * (1f + t * 1.6f);
				alpha = 0.45f * (1f - t);
			}
			case SPARK -> alpha = 1f - t;
			case DUST -> {
				yd -= 0.002; // dust settles
				quadSize = startSize * (1f + t * 1.2f);
				alpha = 0.55f * (1f - t * t);
			}
		}
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return style == Style.SMOKE || style == Style.DUST ? super.getLightCoords(partialTick) : FULL_BRIGHT;
	}

	@Override
	protected SingleQuadParticle.Layer getLayer() {
		return SingleQuadParticle.Layer.TRANSLUCENT;
	}

	public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, Style style, boolean blue) {
		return (type, level, x, y, z, xd, yd, zd, random) -> new FireParticle(level, x, y, z, xd, yd, zd, sprites, style, blue, random);
	}
}
