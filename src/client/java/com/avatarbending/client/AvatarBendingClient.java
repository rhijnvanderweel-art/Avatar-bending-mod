package com.avatarbending.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec2;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.air.ScooterRide;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.AirClientFx;
import com.avatarbending.client.fx.AirParticle;
import com.avatarbending.client.fx.AvatarClientFx;
import com.avatarbending.client.fx.DustClouds;
import com.avatarbending.client.fx.EarthClientFx;
import com.avatarbending.client.fx.FireClientFx;
import com.avatarbending.client.fx.GliderClientFx;
import com.avatarbending.client.fx.FireParticle;
import com.avatarbending.client.fx.WaterClientFx;
import com.avatarbending.client.fx.WaterParticle;
import com.avatarbending.client.hud.AvatarHud;
import com.avatarbending.client.hud.SpiritHud;
import com.avatarbending.client.render.SpiritFishRenderer;
import com.avatarbending.client.fx.SpiritClientFx;
import com.avatarbending.client.hud.FightingHud;
import com.avatarbending.client.hud.StaminaHud;
import com.avatarbending.client.input.FightingInput;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.net.ClientNetworking;
import com.avatarbending.client.render.AirProjectileRenderer;
import com.avatarbending.client.render.AvatarEyesLayer;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.render.BoulderRenderer;
import com.avatarbending.client.render.DustCloudRenderer;
import com.avatarbending.client.render.EarthLayers;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.FireProjectileRenderer;
import com.avatarbending.client.render.IceSpikeRenderer;
import com.avatarbending.client.render.NpcRenderer;
import com.avatarbending.client.render.SunLensRenderer;
import com.avatarbending.client.render.TwisterRenderer;
import com.avatarbending.client.render.WaterBlobRenderer;
import com.avatarbending.client.render.WaterLayers;
import com.avatarbending.client.render.EarthWaveRenderer;
import com.avatarbending.client.render.WaterSpoutRenderer;
import com.avatarbending.client.render.WaterWaveRenderer;
import com.avatarbending.client.water.LocalRestraint;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.ClientBridge;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.entity.IceSpike;
import com.avatarbending.entity.WaterBlob;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.entity.WaterWave;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.npc.Npcs;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.registry.ModParticles;
import com.avatarbending.client.sound.ClientSounds;

/**
 * Client entrypoint: key mappings, client networking, entity and block entity renderers, particle providers, the HUD
 * elements (fighting hotbar in place of the vanilla hotbar, stamina bar, Avatar State glow, meditation ring) and the
 * per-tick client systems (input, pose layer, frozen poses, sounds, scooter ride, element effects).
 */
public class AvatarBendingClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Keys.register();
		ClientNetworking.register();
		registerEffects();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			FightingInput.tick(mc);
			PoseLayer.tick();
			com.avatarbending.client.render.FrozenPoses.tick();
			com.avatarbending.client.render.ShellGrowth.tick(mc);
			ClientSounds.tick();
			ScooterRide.tick(mc);
			com.avatarbending.client.air.GliderFlight.tick(mc);
			com.avatarbending.client.water.TsunamiClient.tick(mc);
			com.avatarbending.client.koizilla.KoizillaClient.tick(mc);
			com.avatarbending.client.fire.FireJetClient.tick(mc);
			com.avatarbending.client.fog.InsanityClient.tick(mc);
			com.avatarbending.client.koh.KohClient.tick(mc);
			com.avatarbending.client.water.TsunamiView.tick(mc);
			com.avatarbending.client.render.ClashRenderer.tick(mc);
			BendingConfig.saveIfDirty();
		});
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, delta) -> {
			if (FightingHud.active()) FightingHud.extract(graphics, delta);
			else original.extractRenderState(graphics, delta);
		});
		// the stamina bar takes the experience bar's place while fighting (also in creative, where there is no XP bar)
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("stamina"), StaminaHud::extract);
		// decision 128: the Fog of Lost Souls' insanity meter and the view closing in
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("insanity"), com.avatarbending.client.fog.InsanityClient::hud);
		// decision 128: Koh's keys, scares and jumpscare go over everything else
		HudElementRegistry.addLast(AvatarBending.id("koh"), com.avatarbending.client.koh.KohClient::hud);
		// Avatar State flash and edge glow, under the rest of the HUD
		HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR, AvatarBending.id("avatar_state"), AvatarHud::extract);
		// inside the tsunami: the murk over the view (decision 121)
		HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR, AvatarBending.id("tsunami"), com.avatarbending.client.water.TsunamiView::hud);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("spirit"), SpiritHud::extract);
		// cutscene bars and impact frames go over everything (decision 109)
		HudElementRegistry.addLast(AvatarBending.id("cinema"), com.avatarbending.client.fx.Cinema::hud);
		// the wind staff glider's boost meter and cooldowns (decision 121)
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("glider"), com.avatarbending.client.air.GliderFlight::hud);
		// the beam clash meter (decision 115)
		HudElementRegistry.addLast(AvatarBending.id("clash"), com.avatarbending.client.render.ClashRenderer::hud);
		HudElementRegistry.addLast(AvatarBending.id("blackout"), com.avatarbending.client.fx.SanctuaryClientFx::hud);
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, original -> (graphics, delta) -> {
			if (!FightingHud.active()) original.extractRenderState(graphics, delta);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, original -> (graphics, delta) -> {
			if (!FightingHud.active()) original.extractRenderState(graphics, delta);
		});
		ClientTickEvents.START_CLIENT_TICK.register(com.avatarbending.client.render.Vfx::tick); // decision 128: the soft sprites move on
		ClientTickEvents.START_CLIENT_TICK.register(AirClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(FireClientFx::tick); // after AirClientFx reset the shared particle budget
		ClientTickEvents.START_CLIENT_TICK.register(EarthClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(DustClouds::tick);
		ClientTickEvents.START_CLIENT_TICK.register(WaterClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(AvatarClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(GliderClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(LocalRestraint::tick);
		ClientTickEvents.START_CLIENT_TICK.register(com.avatarbending.client.fx.AvatarMovesClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(com.avatarbending.client.render.SummonedMoonRenderer::tick);
		ClientTickEvents.START_CLIENT_TICK.register(com.avatarbending.client.fx.SanctuaryClientFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(com.avatarbending.client.fx.SanctuaryDoorFx::tick);
		ClientTickEvents.START_CLIENT_TICK.register(com.avatarbending.client.earth.SeismicClient::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> BendingConfig.saveNow());
		AvatarBending.LOGGER.info("Avatar Bending client initialized");
	}

	/** Particles, 3D effect renderers and the bridge that lets effect entities draw on the client. */
	private static void registerEffects() {
		ParticleProviderRegistry particles = ParticleProviderRegistry.getInstance();
		particles.register(ModParticles.AIR_PUFF, sprites -> AirParticle.provider(sprites, AirParticle.Style.PUFF));
		particles.register(ModParticles.WIND_STREAK, sprites -> AirParticle.provider(sprites, AirParticle.Style.STREAK));
		particles.register(ModParticles.AIR_RING, sprites -> AirParticle.provider(sprites, AirParticle.Style.RING));
		particles.register(ModParticles.FLAME, sprites -> FireParticle.provider(sprites, FireParticle.Style.FLAME, false));
		particles.register(ModParticles.FLAME_BLUE, sprites -> FireParticle.provider(sprites, FireParticle.Style.FLAME, true));
		particles.register(ModParticles.EMBER, sprites -> FireParticle.provider(sprites, FireParticle.Style.EMBER, false));
		particles.register(ModParticles.EMBER_BLUE, sprites -> FireParticle.provider(sprites, FireParticle.Style.EMBER, true));
		particles.register(ModParticles.SMOKE, sprites -> FireParticle.provider(sprites, FireParticle.Style.SMOKE, false));
		particles.register(ModParticles.SPARK, sprites -> FireParticle.provider(sprites, FireParticle.Style.SPARK, false));
		particles.register(ModParticles.SPARK_BLUE, sprites -> FireParticle.provider(sprites, FireParticle.Style.SPARK, true));
		particles.register(ModParticles.WATER_DROP, sprites -> WaterParticle.provider(sprites, WaterParticle.Style.DROP));
		particles.register(ModParticles.SPRAY, sprites -> WaterParticle.provider(sprites, WaterParticle.Style.SPRAY));
		particles.register(ModParticles.STEAM, sprites -> WaterParticle.provider(sprites, WaterParticle.Style.STEAM));
		particles.register(ModParticles.ICE_SHARD, sprites -> WaterParticle.provider(sprites, WaterParticle.Style.SHARD));
		particles.register(ModParticles.BLOOD_MOTE, sprites -> WaterParticle.provider(sprites, WaterParticle.Style.MOTE));
		particles.register(ModParticles.DUST, sprites -> FireParticle.provider(sprites, FireParticle.Style.DUST, false));
		// gusts, blades, twisters and fire projectiles are 3D models
		EntityRendererRegistry.register(ModEntities.AIR_PROJECTILE, AirProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.TWISTER, TwisterRenderer::new);
		EntityRendererRegistry.register(ModEntities.FIRE_PROJECTILE, FireProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.EARTH_BOULDER, BoulderRenderer::new);
		EntityRendererRegistry.register(ModEntities.DUST_CLOUD, DustCloudRenderer::new);
		EntityRendererRegistry.register(ModEntities.WATER_SPOUT, WaterSpoutRenderer::new);
		EntityRendererRegistry.register(ModEntities.WATER_WAVE, WaterWaveRenderer::new);
		EntityRendererRegistry.register(ModEntities.EARTH_WAVE, EarthWaveRenderer::new);
		EntityRendererRegistry.register(ModEntities.ICE_SPIKE, IceSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.WATER_BLOB, WaterBlobRenderer::new);
		EntityRendererRegistry.register(ModEntities.SPIRIT_FISH, SpiritFishRenderer::new);
		EntityRendererRegistry.register(ModEntities.AVATAR_SPIRIT, com.avatarbending.client.render.AvatarSpiritRenderer::new);
		// the Avatar State's giant moves (decision 109)
		EntityRendererRegistry.register(ModEntities.MAELSTROM, com.avatarbending.client.render.MaelstromRenderer::new);
		EntityRendererRegistry.register(ModEntities.TSUNAMI, com.avatarbending.client.render.TsunamiRenderer::new);
		EntityRendererRegistry.register(ModEntities.TSUNAMI_DEBRIS, com.avatarbending.client.render.TsunamiDebrisRenderer::new);
		EntityRendererRegistry.register(ModEntities.PHOENIX, com.avatarbending.client.render.PhoenixRenderer::new);
		EntityRendererRegistry.register(ModEntities.COMET, com.avatarbending.client.render.CometRenderer::new);
		EntityRendererRegistry.register(ModEntities.TITAN_WALL, com.avatarbending.client.render.TitanWallRenderer::new);
		EntityRendererRegistry.register(ModEntities.EARTHEN_MOON, com.avatarbending.client.render.EarthenMoonRenderer::new);
		// the Koizilla (decision 126): its body, the lump of ground it throws; the pieces that take its hits are never drawn
		EntityRendererRegistry.register(ModEntities.KOIZILLA, com.avatarbending.client.render.KoizillaRenderer::new);
		EntityRendererRegistry.register(ModEntities.KOI_CHUNK, com.avatarbending.client.render.KoiChunkRenderer::new);
		EntityRendererRegistry.register(ModEntities.LIFTED_EARTH, com.avatarbending.client.render.LiftedEarthRenderer::new);
		EntityRendererRegistry.register(ModEntities.KOI_BODY, NoopRenderer::new);
		// decision 128: the water form and the whirlpool
		EntityRendererRegistry.register(ModEntities.KOI_WATER, com.avatarbending.client.render.KoiWaterRenderer::new);
		EntityRendererRegistry.register(ModEntities.WHIRLPOOL, com.avatarbending.client.render.WhirlpoolRenderer::new);
		EntityRendererRegistry.register(ModEntities.LOST_SOUL, com.avatarbending.client.render.LostSoulRenderer::new);
		EntityRendererRegistry.register(ModEntities.WAN_SHI_TONG, com.avatarbending.client.render.WanShiTongRenderer::new);
		EntityRendererRegistry.register(ModEntities.KOH, com.avatarbending.client.render.KohRenderer::new);
		// the Avatar trials (decision 135): the white orb and the air trial's rings
		EntityRendererRegistry.register(ModEntities.TRIAL_ORB, com.avatarbending.client.render.TrialOrbRenderer::new);
		EntityRendererRegistry.register(ModEntities.TRIAL_RING, com.avatarbending.client.render.TrialRingRenderer::new);
		for (com.avatarbending.npc.Spirit.Kind kind : com.avatarbending.npc.Spirit.Kind.values()) {
			EntityRendererRegistry.register(ModEntities.spiritType(kind), ctx -> new com.avatarbending.client.render.SpiritRenderer(ctx, kind));
		}
		// fire daggers, stone armour and stone fists on players (NPC benders register theirs with their renderer)
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new DaggerLayer<>(avatar));
				helper.register(new com.avatarbending.client.render.FireBowLayer<>(avatar));
				helper.register(new com.avatarbending.client.render.GliderLayer<>(avatar));
				helper.register(new EarthLayers<>(avatar));
				helper.register(new WaterLayers<>(avatar));
				helper.register(new AvatarEyesLayer<>(avatar));
				helper.register(new com.avatarbending.client.render.FacelessLayer<>(avatar));
			}
		});
		// hostile benders: player-shaped, same pose layer and bending layers as players
		BlockEntityRendererRegistry.register(ModBlocks.SUN_LENS_ENTITY, SunLensRenderer::new);
		BlockEntityRendererRegistry.register(ModBlocks.STATUE_ENTITY, com.avatarbending.client.render.StatueRenderer::new);
		BlockEntityRendererRegistry.register(ModBlocks.SANCTUARY_DOOR_ENTITY, com.avatarbending.client.render.SanctuaryDoorRenderer::new);
		Npcs.TYPES.forEach((variant, type) -> {
			// Hama has slim arms
			if (variant.slim()) EntityRendererRegistry.register(type, ctx -> new NpcRenderer(ctx, true));
			else EntityRendererRegistry.register(type, NpcRenderer::new);
		});
		// scooter ball, wind sphere, vortex rings and shockwaves around benders, in world space (shows in first person too)
		LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> BenderVisualsRenderer.submit(ctx.poseStack(), ctx.submitNodeCollector()));
		ClientBridge.install(new ClientBridge() {
			@Override
			public void effectTick(BendingEffectEntity entity) {
				if (entity instanceof com.avatarbending.entity.KoizillaEntity || entity instanceof com.avatarbending.entity.KoiChunk
						|| entity instanceof com.avatarbending.entity.KoiWaterEntity || entity instanceof com.avatarbending.entity.WhirlpoolEntity) {
					com.avatarbending.client.fx.KoizillaClientFx.effectTick(entity);
				} else if (entity instanceof FireProjectile fire) FireClientFx.effectTick(fire);
				else if (entity instanceof EarthBoulder || entity instanceof DustCloud) EarthClientFx.effectTick(entity);
				else if (entity instanceof WaterSpout || entity instanceof WaterWave || entity instanceof IceSpike || entity instanceof WaterBlob) {
					WaterClientFx.effectTick(entity);
				} else AirClientFx.effectTick(entity);
			}

			@Override
			public Vec2 localMoveInput(Entity rider) {
				Minecraft mc = Minecraft.getInstance();
				return rider == mc.player && mc.player != null ? mc.player.input.getMoveVector() : null;
			}
		});
		AirClientFx.register();
		com.avatarbending.client.fx.GliderClientFx.register();
		FireClientFx.register();
		EarthClientFx.register();
		WaterClientFx.register();
		AvatarClientFx.register();
		com.avatarbending.client.fx.AvatarMovesClientFx.register();
		com.avatarbending.client.fx.KoizillaClientFx.register();
		SpiritClientFx.register();
		com.avatarbending.client.fx.LibraryClientFx.register();
		com.avatarbending.client.fx.KohClientFx.register();
		com.avatarbending.client.fx.ClashFx.register();
		com.avatarbending.client.fx.SanctuaryClientFx.register();
		com.avatarbending.client.fx.SanctuaryDoorFx.register();
		com.avatarbending.client.fx.OasisClientFx.register();
		com.avatarbending.client.fx.EntranceClientFx.register();
		com.avatarbending.client.fx.TrialsClientFx.register();
	}
}
