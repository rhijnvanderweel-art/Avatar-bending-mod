package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * Water particles from white sprites, coloured in code: droplets that fall and stretch, spray that bursts out and
 * fades, white steam that rises and swells (water meeting fire), ice shards that tumble and fall, and the faint dark-red
 * motes of bloodbending. All are lit by the world except the blood motes, which glow a little.
 */
public class WaterParticle extends SingleQuadParticle {
	public enum Style { DROP, SPRAY, STEAM, SHARD, MOTE }

	private final SpriteSet sprites;
	private final Style style;
	private final float startSize;
	private final float spin;

	protected WaterParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites,
			Style style, RandomSource random) {
		super(level, x, y, z, xd, yd, zd, sprites.first());
		this.sprites = sprites;
		this.style = style;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		switch (style) {
			case DROP -> {
				this.lifetime = 14 + random.nextInt(14);
				this.quadSize = 0.05f + random.nextFloat() * 0.05f;
				this.gravity = 0.9f;
				this.friction = 0.98f;
				this.hasPhysics = true;
				this.alpha = 0.9f;
				set(0.55f, 0.78f, 1f);
			}
			case SPRAY -> {
				this.lifetime = 10 + random.nextInt(10);
				this.quadSize = 0.14f + random.nextFloat() * 0.18f;
				this.gravity = 0.15f;
				this.friction = 0.86f;
				this.hasPhysics = false;
				this.alpha = 0.7f;
				set(0.78f, 0.9f, 1f);
			}
			case STEAM -> {
				this.lifetime = 22 + random.nextInt(18);
				this.quadSize = 0.2f + random.nextFloat() * 0.2f;
				this.gravity = 0f;
				this.friction = 0.9f;
				this.hasPhysics = false;
				this.alpha = 0.55f;
				set(0.95f, 0.97f, 1f);
			}
			case SHARD -> {
				this.lifetime = 16 + random.nextInt(16);
				this.quadSize = 0.06f + random.nextFloat() * 0.08f;
				this.gravity = 1.0f;
				this.friction = 0.96f;
				this.hasPhysics = true;
				this.alpha = 0.95f;
				set(0.86f, 0.95f, 1f);
			}
			case MOTE -> {
				this.lifetime = 14 + random.nextInt(14);
				this.quadSize = 0.04f + random.nextFloat() * 0.04f;
				this.gravity = 0f;
				this.friction = 0.9f;
				this.hasPhysics = false;
				this.alpha = 0.9f;
				set(0.62f, 0.04f, 0.1f);
			}
		}
		this.startSize = this.quadSize;
		this.spin = style == Style.SHARD ? (random.nextFloat() - 0.5f) * 0.6f : style == Style.STEAM || style == Style.SPRAY
				? (random.nextFloat() - 0.5f) * 0.1f : 0f;
		this.roll = random.nextFloat() * (float) Math.PI * 2;
		this.oRoll = this.roll;
		setSpriteFromAge(sprites);
	}

	private void set(float r, float g, float b) {
		this.rCol = r;
		this.gCol = g;
		this.bCol = b;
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
			case DROP -> {
				if (onGround) remove(); // a drop that lands is gone
				alpha = 0.9f * (1f - t * t);
			}
			case SPRAY -> {
				quadSize = startSize * (1f + t * 1.4f);
				alpha = 0.7f * (1f - t);
			}
			case STEAM -> {
				yd += 0.004;
				quadSize = startSize * (1f + t * 2f);
				alpha = 0.55f * (1f - t);
			}
			case SHARD -> alpha = 0.95f * (1f - t * t * t);
			case MOTE -> {
				quadSize = startSize * (1f - t * 0.5f);
				alpha = 0.9f * (1f - t);
			}
		}
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return style == Style.MOTE ? 0xA000A0 : super.getLightCoords(partialTick);
	}

	@Override
	protected SingleQuadParticle.Layer getLayer() {
		return SingleQuadParticle.Layer.TRANSLUCENT;
	}

	public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, Style style) {
		return (type, level, x, y, z, xd, yd, zd, random) -> new WaterParticle(level, x, y, z, xd, yd, zd, sprites, style, random);
	}
}
