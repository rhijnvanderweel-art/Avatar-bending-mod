package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * The mod's air particles: puffs that swirl, grow and fade; streaks that fly along their velocity; rings that
 * expand. White sprites, so later elements can tint them.
 */
public class AirParticle extends SingleQuadParticle {
	public enum Style { PUFF, STREAK, RING }

	private final SpriteSet sprites;
	private final Style style;
	private final float startSize;
	private final float spin;

	protected AirParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites,
			Style style, RandomSource random) {
		super(level, x, y, z, xd, yd, zd, sprites.first());
		this.sprites = sprites;
		this.style = style;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		this.hasPhysics = false;
		this.gravity = 0f;
		switch (style) {
			case PUFF -> {
				this.lifetime = 12 + random.nextInt(8);
				this.quadSize = 0.16f + random.nextFloat() * 0.14f;
				this.friction = 0.86f;
				this.alpha = 0.8f;
			}
			case STREAK -> {
				this.lifetime = 7 + random.nextInt(5);
				this.quadSize = 0.22f + random.nextFloat() * 0.14f;
				this.friction = 0.96f;
				this.alpha = 0.6f;
			}
			case RING -> {
				this.lifetime = 12;
				this.quadSize = 0.4f;
				this.friction = 1f;
				this.alpha = 0.8f;
			}
		}
		this.startSize = this.quadSize;
		// puffs swirl as they drift; streaks keep a small random tilt
		this.spin = style == Style.PUFF ? (random.nextBoolean() ? 1 : -1) * (0.12f + random.nextFloat() * 0.18f) : 0f;
		this.roll = style == Style.STREAK ? (random.nextFloat() - 0.5f) * 0.6f : random.nextFloat() * (float) Math.PI * 2;
		this.oRoll = this.roll;
		float shade = 0.92f + random.nextFloat() * 0.08f;
		this.rCol = shade;
		this.gCol = shade;
		this.bCol = shade;
		setSpriteFromAge(sprites);
	}

	@Override
	public void tick() {
		super.tick();
		if (!isAlive()) return;
		setSpriteFromAge(sprites);
		oRoll = roll;
		roll += spin;
		float t = age / (float) lifetime;
		switch (style) {
			case PUFF -> {
				quadSize = startSize * (1f + t * 1.4f);
				alpha = 0.8f * (1f - t * t);
			}
			case STREAK -> alpha = 0.6f * (1f - t * t);
			case RING -> {
				quadSize = startSize + t * 3.5f;
				alpha = 0.8f * (1f - t);
			}
		}
	}

	@Override
	protected SingleQuadParticle.Layer getLayer() {
		return SingleQuadParticle.Layer.TRANSLUCENT;
	}

	public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, Style style) {
		return (type, level, x, y, z, xd, yd, zd, random) -> new AirParticle(level, x, y, z, xd, yd, zd, sprites, style, random);
	}
}
