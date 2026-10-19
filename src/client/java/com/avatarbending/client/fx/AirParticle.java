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
				this.lifetime = 10 + random.nextInt(8);
				this.quadSize = 0.12f + random.nextFloat() * 0.12f;
				this.friction = 0.86f;
				this.alpha = 0.75f;
			}
			case STREAK -> {
				this.lifetime = 6 + random.nextInt(5);
				this.quadSize = 0.18f + random.nextFloat() * 0.1f;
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
		float t = age / (float) lifetime;
		switch (style) {
			case PUFF -> {
				quadSize = startSize * (1f + t * 1.6f);
				alpha = 0.75f * (1f - t);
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
