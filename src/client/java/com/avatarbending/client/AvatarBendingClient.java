package com.avatarbending.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.renderer.entity.NoopRenderer;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.AirClientFx;
import com.avatarbending.client.fx.AirParticle;
import com.avatarbending.client.hud.FightingHud;
import com.avatarbending.client.hud.StaminaHud;
import com.avatarbending.client.input.FightingInput;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.net.ClientNetworking;
import com.avatarbending.client.render.AirProjectileRenderer;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.render.TwisterRenderer;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.ClientBridge;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.registry.ModParticles;

public class AvatarBendingClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Keys.register();
		ClientNetworking.register();
		registerEffects();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			FightingInput.tick(mc);
			PoseLayer.tick();
			BendingConfig.saveIfDirty();
		});
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, delta) -> {
			if (FightingHud.active()) FightingHud.extract(graphics, delta);
			else original.extractRenderState(graphics, delta);
		});
		// the stamina bar takes the experience bar's place while fighting (also in creative, where there is no XP bar)
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("stamina"), StaminaHud::extract);
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, original -> (graphics, delta) -> {
			if (!FightingHud.active()) original.extractRenderState(graphics, delta);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, original -> (graphics, delta) -> {
			if (!FightingHud.active()) original.extractRenderState(graphics, delta);
		});
		ClientTickEvents.START_CLIENT_TICK.register(AirClientFx::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> BendingConfig.saveNow());
		AvatarBending.LOGGER.info("Avatar Bending client initialized");
	}

	/** Particles, 3D effect renderers and the bridge that lets effect entities draw on the client. */
	private static void registerEffects() {
		ParticleProviderRegistry particles = ParticleProviderRegistry.getInstance();
		particles.register(ModParticles.AIR_PUFF, sprites -> AirParticle.provider(sprites, AirParticle.Style.PUFF));
		particles.register(ModParticles.WIND_STREAK, sprites -> AirParticle.provider(sprites, AirParticle.Style.STREAK));
		particles.register(ModParticles.AIR_RING, sprites -> AirParticle.provider(sprites, AirParticle.Style.RING));
		// gusts, blades and twisters are 3D wind models; the tailwind zone is only streaks around the viewer (AirClientFx)
		EntityRendererRegistry.register(ModEntities.AIR_PROJECTILE, AirProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.TWISTER, TwisterRenderer::new);
		EntityRendererRegistry.register(ModEntities.TAILWIND, NoopRenderer::new);
		// scooter ball, wind sphere, vortex rings and shockwaves around benders, in world space (shows in first person too)
		LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> BenderVisualsRenderer.submit(ctx.poseStack(), ctx.submitNodeCollector()));
		ClientBridge.install(new ClientBridge() {
			@Override
			public void effectTick(BendingEffectEntity entity) {
				AirClientFx.effectTick(entity);
			}
		});
		AirClientFx.register();
	}
}
