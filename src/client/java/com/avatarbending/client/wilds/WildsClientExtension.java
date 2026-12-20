package com.avatarbending.client.wilds;

import org.joml.Vector4f;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.fog.FogData;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.extension.ClientExtension;
import com.avatarbending.client.fog.InsanityClient;
import com.avatarbending.client.fx.EntranceClientFx;
import com.avatarbending.client.fx.KohClientFx;
import com.avatarbending.client.fx.LibraryClientFx;
import com.avatarbending.client.fx.SpiritClientFx;
import com.avatarbending.client.koh.KohClient;
import com.avatarbending.client.render.FacelessLayer;
import com.avatarbending.client.render.KohRenderer;
import com.avatarbending.client.render.LostSoulRenderer;
import com.avatarbending.client.render.SpiritRenderer;
import com.avatarbending.client.render.WanShiTongRenderer;
import com.avatarbending.client.talk.TalkClient;
import com.avatarbending.npc.Spirit;
import com.avatarbending.spirit.koh.KohCue;
import com.avatarbending.spirit.wilds.WildsEntities;

/**
 * The spirit wilds' client half (decisions 128 to 131; an extension since decision 138): the lost souls, wild spirits,
 * Wan Shi Tong and Koh drawn, a stolen face, the fog's insanity meter and Koh's keys, scares and jumpscares on the HUD,
 * Koh's lair closing the fog in black, the wilds' bursts and the voices of their two speakers.
 */
public final class WildsClientExtension implements ClientExtension {
	@Override
	public void init() {
		EntityRendererRegistry.register(WildsEntities.LOST_SOUL, LostSoulRenderer::new);
		EntityRendererRegistry.register(WildsEntities.WAN_SHI_TONG, WanShiTongRenderer::new);
		EntityRendererRegistry.register(WildsEntities.KOH, KohRenderer::new);
		for (Spirit.Kind kind : Spirit.Kind.values()) {
			EntityRendererRegistry.register(WildsEntities.spiritType(kind), ctx -> new SpiritRenderer(ctx, kind));
		}
		// a face Koh took (decision 128), on players
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new FacelessLayer<>(avatar));
		});
		// the Fog of Lost Souls' insanity meter and the view closing in (decision 128)
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("insanity"), InsanityClient::hud);
		// Koh's keys, scares and jumpscare go over everything else (decision 128)
		HudElementRegistry.addLast(AvatarBending.id("koh"), KohClient::hud);
		ClientPlayNetworking.registerGlobalReceiver(KohCue.TYPE, (p, ctx) -> KohClient.cue(p));
		SpiritClientFx.register();
		LibraryClientFx.register();
		KohClientFx.register();
		EntranceClientFx.register();
		// the owl low and slow, Koh low and uneven
		TalkClient.speaker("wan_shi_tong", 0.62f, 0f);
		TalkClient.speaker("koh", 0.55f, 0.25f);
	}

	@Override
	public void tick(Minecraft mc) {
		InsanityClient.tick(mc);
		KohClient.tick(mc);
	}

	/** Koh's lair is dark (decision 129). */
	@Override
	public void fog(FogData fog) {
		KohClient.fog(fog);
	}

	@Override
	public void fogColor(Vector4f color) {
		KohClient.fogColor(color);
	}
}
