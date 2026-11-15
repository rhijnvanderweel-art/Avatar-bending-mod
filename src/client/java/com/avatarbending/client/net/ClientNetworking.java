package com.avatarbending.client.net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;

import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.hud.Feedback;
import com.avatarbending.client.screen.ScreenOpener;
import com.avatarbending.client.water.LocalRestraint;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/** Client-side handlers for the server's packets. */
public final class ClientNetworking {
	private ClientNetworking() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Stamina.TYPE, (p, ctx) -> {
			float before = ClientState.stamina;
			ClientState.stamina = p.stamina();
			ClientState.maxStamina = p.max();
			Feedback.onStaminaChanged(before, p.stamina(), p.max());
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Cooldowns.TYPE, (p, ctx) -> {
			Feedback.onCooldownsChanged(p.cooldowns().keySet());
			ClientState.setCooldowns(p.now(), p.cooldowns());
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Mode.TYPE, (p, ctx) -> {
			ClientState.fighting = p.fighting();
			ClientState.slot = p.slot();
			ClientState.subActive = p.subActive();
			ClientState.subSlot = p.subSlot();
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Fail.TYPE, (p, ctx) -> Feedback.onFail(p.reason(), p.abilityId()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Unlock.TYPE, (p, ctx) -> Feedback.onUnlock(p.kind(), p.id()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.AnimPlay.TYPE, (p, ctx) ->
				PoseLayer.play(p.entityId(), p.animId(), p.startTick(), p.seed(), p.targetId()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.AnimStop.TYPE, (p, ctx) -> PoseLayer.stop(p.entityId(), p.channel()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.AnimDefs.TYPE, (p, ctx) -> AnimationRegistry.setFromServer(p.defs()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Config.TYPE, (p, ctx) -> {
			if (!ctx.client().isLocalServer()) BendingConfig.applyServer(p.json());
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.OpenScreen.TYPE, (p, ctx) -> ScreenOpener.open(p.screen(), p.args()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Puppet.TYPE, (p, ctx) -> LocalRestraint.onPuppet(p));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Clash.TYPE, (p, ctx) -> com.avatarbending.client.render.ClashRenderer.onPacket(p));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Tsunami.TYPE, (p, ctx) -> com.avatarbending.client.water.TsunamiClient.onPacket(p));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.KoiDomain.TYPE, (p, ctx) -> com.avatarbending.client.render.KoizillaVisuals.onDomain(p));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Fx.TYPE, (p, ctx) -> com.avatarbending.client.fx.FxPlayer.play(p));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.KohCue.TYPE, (p, ctx) -> com.avatarbending.client.koh.KohClient.cue(p));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.SeismicTargets.TYPE, (p, ctx) -> com.avatarbending.client.earth.SeismicClient.targets(p.ids()));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.MeditationProgress.TYPE, (p, ctx) ->
				com.avatarbending.client.hud.SpiritHud.progress(p.kind(), p.progress()));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientState.reset();
			com.avatarbending.client.hud.SpiritHud.reset();
			PoseLayer.clear();
			com.avatarbending.client.render.FrozenPoses.clear();
			com.avatarbending.client.input.FightingInput.reset();
			ClientSounds.stopAllLoops();
			BendingConfig.resetToLocal();
		});
	}
}
