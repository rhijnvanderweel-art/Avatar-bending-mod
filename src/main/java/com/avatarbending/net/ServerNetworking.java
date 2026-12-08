package com.avatarbending.net;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.InputAction;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.RuntimeState;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.spirit.Minigame;
import com.avatarbending.npc.IrohDialogue;
import com.avatarbending.spirit.SpiritTrade;

/** Payload registration and the server-side handlers for client intents. */
public final class ServerNetworking {
	private ServerNetworking() {
	}

	/** Pseudo cooldown id carrying the Avatar State's start and end to its owner. */
	public static final String AVATAR_STATE_TIMER = "avatar.state_timer";

	public static void register() {
		var c2s = PayloadTypeRegistry.serverboundPlay();
		c2s.register(Payloads.ChooseElement.TYPE, Payloads.ChooseElement.CODEC);
		c2s.register(Payloads.FightingMode.TYPE, Payloads.FightingMode.CODEC);
		c2s.register(Payloads.SelectSlot.TYPE, Payloads.SelectSlot.CODEC);
		c2s.register(Payloads.AbilityInput.TYPE, Payloads.AbilityInput.CODEC);
		c2s.register(Payloads.SetLayout.TYPE, Payloads.SetLayout.CODEC);
		c2s.register(Payloads.AvatarChoose.TYPE, Payloads.AvatarChoose.CODEC);
		c2s.register(Payloads.MinigameResult.TYPE, Payloads.MinigameResult.CODEC);
		c2s.register(Payloads.SpiritChoice.TYPE, Payloads.SpiritChoice.CODEC);
		c2s.register(Payloads.TalkChoice.TYPE, Payloads.TalkChoice.CODEC);
		c2s.register(Payloads.KohAnswer.TYPE, Payloads.KohAnswer.CODEC);
		c2s.register(Payloads.IrohChoice.TYPE, Payloads.IrohChoice.CODEC);
		c2s.register(Payloads.PlayerSetting.TYPE, Payloads.PlayerSetting.CODEC);
		c2s.register(Payloads.ClashPush.TYPE, Payloads.ClashPush.CODEC);
		c2s.register(Payloads.GlideBoost.TYPE, Payloads.GlideBoost.CODEC);

		var s2c = PayloadTypeRegistry.clientboundPlay();
		s2c.register(Payloads.Stamina.TYPE, Payloads.Stamina.CODEC);
		s2c.register(Payloads.KohCue.TYPE, Payloads.KohCue.CODEC);
		s2c.register(Payloads.Cooldowns.TYPE, Payloads.Cooldowns.CODEC);
		s2c.register(Payloads.Mode.TYPE, Payloads.Mode.CODEC);
		s2c.register(Payloads.Fail.TYPE, Payloads.Fail.CODEC);
		s2c.register(Payloads.Unlock.TYPE, Payloads.Unlock.CODEC);
		s2c.register(Payloads.AnimPlay.TYPE, Payloads.AnimPlay.CODEC);
		s2c.register(Payloads.AnimStop.TYPE, Payloads.AnimStop.CODEC);
		s2c.registerLarge(Payloads.AnimDefs.TYPE, Payloads.AnimDefs.CODEC, 1 << 23);
		s2c.registerLarge(Payloads.Config.TYPE, Payloads.Config.CODEC, 1 << 23);
		s2c.register(Payloads.OpenScreen.TYPE, Payloads.OpenScreen.CODEC);
		s2c.register(Payloads.Fx.TYPE, Payloads.Fx.CODEC);
		s2c.register(Payloads.SeismicTargets.TYPE, Payloads.SeismicTargets.CODEC);
		s2c.register(Payloads.Puppet.TYPE, Payloads.Puppet.CODEC);
		s2c.register(Payloads.MeditationProgress.TYPE, Payloads.MeditationProgress.CODEC);
		s2c.register(Payloads.Clash.TYPE, Payloads.Clash.CODEC);
		s2c.register(Payloads.Tsunami.TYPE, Payloads.Tsunami.CODEC);
		s2c.register(Payloads.KoiDomain.TYPE, Payloads.KoiDomain.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(Payloads.ChooseElement.TYPE, (p, ctx) -> {
			Element e;
			try {
				e = Element.byName(p.element());
			} catch (IllegalArgumentException ex) {
				return;
			}
			ElementService.chooseFromScreen(ctx.player(), e);
		});

		ServerPlayNetworking.registerGlobalReceiver(Payloads.FightingMode.TYPE, (p, ctx) -> setFighting(ctx.player(), p.on()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.MinigameResult.TYPE, (p, ctx) -> Minigame.result(ctx.player(), p.success()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.SpiritChoice.TYPE, (p, ctx) -> SpiritTrade.choose(ctx.player(), p.choice()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.KohAnswer.TYPE,
				(p, ctx) -> com.avatarbending.spirit.koh.KohTalk.answer(ctx.player(), p.id(), p.hit()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.TalkChoice.TYPE,
				(p, ctx) -> com.avatarbending.spirit.Talk.choose(ctx.player(), p.speaker(), p.choice()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.IrohChoice.TYPE, (p, ctx) -> IrohDialogue.choose(ctx.player(), p.choice()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.ClashPush.TYPE, (p, ctx) -> com.avatarbending.combat.BeamClash.press(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.GlideBoost.TYPE,
				(p, ctx) -> com.avatarbending.item.WindStaffItem.boost(ctx.player(), Float.isFinite(p.charge()) ? p.charge() : -1f));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.PlayerSetting.TYPE,
				(p, ctx) -> com.avatarbending.bender.PlayerSettings.apply(ctx.player(), p.key(), p.value()));

		ServerPlayNetworking.registerGlobalReceiver(Payloads.SelectSlot.TYPE, (p, ctx) -> {
			RuntimeState r = Benders.runtime(ctx.player());
			if (p.sub()) {
				if (AbilityRunner.subElementOf(new com.avatarbending.bender.PlayerBender(ctx.player())) == null) return;
				r.setSubActive(true);
				r.setSubSlot(Math.clamp(p.slot(), 0, 1));
			} else {
				r.setSubActive(false);
				r.setSelectedSlot(Math.clamp(p.slot(), 0, BenderData.SLOTS - 1));
			}
		});

		ServerPlayNetworking.registerGlobalReceiver(Payloads.AbilityInput.TYPE, (p, ctx) -> {
			InputAction action = InputAction.byId(p.action());
			if (action == null) return;
			RuntimeState r = Benders.runtime(ctx.player());
			int slot = p.sub() ? Math.clamp(p.slot(), 0, 1) : Math.clamp(p.slot(), 0, BenderData.SLOTS - 1);
			if (p.sub() && AbilityRunner.subElementOf(new com.avatarbending.bender.PlayerBender(ctx.player())) == null) return;
			if (p.sub()) {
				r.setSubActive(true);
				r.setSubSlot(slot);
			} else if (action == InputAction.RIGHT_PRESS) {
				r.setSubActive(false);
				r.setSelectedSlot(slot);
			}
			AbilityRunner.handleInput(ctx.player(), action, p.sub(), slot, p.sneaking());
		});

		ServerPlayNetworking.registerGlobalReceiver(Payloads.SetLayout.TYPE, (p, ctx) -> {
			ServerPlayer player = ctx.player();
			BenderData d = Benders.data(player);
			// a refused edit is answered with the real layout, so the client does not keep showing its own guess
			if (p.slot() < 1 || p.slot() >= BenderData.SLOTS) {
				Benders.syncData(player);
				return;
			}
			if (!p.abilityId().isEmpty()) {
				var def = com.avatarbending.ability.Abilities.byId(p.abilityId());
				if (def == null || !com.avatarbending.ability.Abilities.slottableFor(d).contains(def)) {
					Benders.syncData(player);
					return;
				}
				for (int k = 1; k < BenderData.SLOTS; k++) {
					if (d.layout().get(k).equals(def.id())) d.setSlot(k, "");
				}
			}
			d.setSlot(p.slot(), p.abilityId());
			Benders.syncData(player);
		});


		ServerPlayNetworking.registerGlobalReceiver(Payloads.AvatarChoose.TYPE, (p, ctx) -> {
			String error = Progression.chooseAvatarSlot(ctx.player(), p.slot(), p.choice());
			if (error != null) ServerNet.send(ctx.player(), new Payloads.Fail("avatar." + error, ""));
		});
	}

	public static void setFighting(ServerPlayer player, boolean on) {
		BenderData d = Benders.data(player);
		if (on && !d.hasElement()) {
			ServerNet.send(player, new Payloads.Fail("no_element", ""));
			return;
		}
		if (!on && com.avatarbending.ability.koizilla.Koizilla.involved(player)) return; // a Koizilla is always fighting (decision 126)
		if (on && com.avatarbending.trials.Trials.active(player)) {
			ServerNet.send(player, new Payloads.Fail("trials", "")); // bending sleeps in the Avatar trials (decision 135)
			return;
		}
		RuntimeState r = Benders.runtime(player);
		r.setFighting(on);
		Benders.setPublic(player, Benders.publicState(player).withFighting(on));
		AnimationSync.play(player, on ? "common/stance_enter" : "common/stance_exit");
		if (on) Achievements.fire(player, Achievements.FIGHTING_MODE);
	}

	/** Everything a client needs right after joining (or after /reload): config, animations, its data and state. */
	public static void sendInitialState(ServerPlayer player) {
		ServerNet.send(player, new Payloads.Config(BendingConfig.serverJson()));
		ServerNet.send(player, new Payloads.AnimDefs(AnimationRegistry.rawJson()));
		Benders.syncData(player);
		Benders.refreshPublic(player);
		syncRuntime(player, true);
	}

	/** Sends whatever changed in the runtime state (stamina, cooldowns, mode). */
	public static void syncRuntime(ServerPlayer player, boolean force) {
		RuntimeState r = Benders.runtime(player);
		long now = player.level().getGameTime();
		if (force || (r.dirtyStamina && now % 2 == 0)) {
			r.dirtyStamina = false;
			ServerNet.send(player, new Payloads.Stamina(Math.max(0, r.stamina()), com.avatarbending.bender.Stamina.max()));
		}
		if (force || r.dirtyCooldowns) {
			r.dirtyCooldowns = false;
			Map<String, long[]> map = new HashMap<>();
			r.cooldownEnds().forEach((id, end) -> map.put(id, new long[] {r.cooldownStart(id), end}));
			// the Avatar State's time left, drawn under the HUD medallion
			if (r.avatarStateUntil() > now) {
				map.put(AVATAR_STATE_TIMER, new long[] {r.avatarStateUntil() - BendingConfig.get().i("avatar.stateDurationTicks"), r.avatarStateUntil()});
			}
			ServerNet.send(player, new Payloads.Cooldowns(now, map));
		}
		if (force || r.dirtyMode) {
			r.dirtyMode = false;
			ServerNet.send(player, new Payloads.Mode(r.fighting(), r.selectedSlot(), r.subActive(), r.subSlot()));
		}
	}
}
