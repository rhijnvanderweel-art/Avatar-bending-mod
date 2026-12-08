package com.avatarbending;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;

import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.Restraints;
import com.avatarbending.ability.avatar.AvatarState;
import com.avatarbending.ability.blood.Possession;
import com.avatarbending.ability.air.WindSpheres;
import com.avatarbending.ability.earth.EarthGuards;
import com.avatarbending.ability.water.Freezes;
import com.avatarbending.ability.water.WaterAbilities;
import com.avatarbending.ability.fire.FlameGuards;
import com.avatarbending.ability.lightning.Redirects;
import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Passives;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.Stamina;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.combat.Hover;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.npc.Npcs;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.sound.SoundCueLoader;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.spirit.Meditation;
import com.avatarbending.spirit.Minigame;
import com.avatarbending.npc.IrohDialogue;
import com.avatarbending.spirit.SpiritTrade;
import com.avatarbending.spirit.SpiritWorld;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;
import com.avatarbending.world.TempLights;

/** Server-side event wiring: ticking, joins and leaves, death, reloads, passives that Fabric events can express. */
public final class ServerEvents {
	private ServerEvents() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			loadData(server);
			TempLights.removeLeftovers(server);
			TempBlocks.removeLeftovers(server);
		});
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, manager, success) -> {
			if (!success) return;
			loadData(server);
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				ServerNet.send(p, new Payloads.AnimDefs(AnimationRegistry.rawJson()));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			Possession.endAll(); // first: everyone gets their own things back before they are saved
			com.avatarbending.ability.koizilla.Koizilla.clear(); // nobody is saved as a giant
			AbilityRunner.shutdown();
			com.avatarbending.ability.avatar.AvatarAbilities.clear();
			com.avatarbending.world.CelestialEvents.clear();
			com.avatarbending.world.sanctuary.Sanctuary.clear();
			com.avatarbending.spirit.AvatarSpirits.clear();
			com.avatarbending.world.raid.FireNationRaid.clear();
			com.avatarbending.ability.earth.SeismicSense.clear();
			com.avatarbending.world.entrance.Entrances.clear();
			com.avatarbending.trials.Trials.clear(server); // before the temporary blocks go: the air course's platform is one
			WindSpheres.clear();
			Scheduler.clear();
			Restraints.clear();
			FallGuard.clear();
			FlameGuards.clear();
			Redirects.clear();
			BlockJobs.clear();
			TempLights.clearAll(server);
			TempBlocks.clearAll(server);
			EarthGuards.clear();
			WaterAbilities.clear();
			Npcs.clear();
			Meditation.clear();
			Minigame.clear();
			SpiritTrade.clear();
			IrohDialogue.clear();
			com.avatarbending.combat.Beams.clear();
			com.avatarbending.combat.ClashSimulator.clear();
			com.avatarbending.combat.CutsceneGuard.clear();
			com.avatarbending.world.sanctuary.DoorCutscene.clear();
		});

		ServerTickEvents.END_SERVER_TICK.register(ServerEvents::tick);
		com.avatarbending.spirit.library.Library.register();
		com.avatarbending.world.entrance.Entrances.register();
		com.avatarbending.trials.Trials.register(); // decision 135
		// decision 128: no eating or drinking without a face
		UseItemCallback.EVENT.register((player, level, hand) -> com.avatarbending.spirit.koh.FaceTheft.mayUse(player, player.getItemInHand(hand)));
		// temporary earth (walls, pillars) cannot be mined (PLAN decision 40): it goes away by itself
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
				!(level instanceof ServerLevel sl && TempBlocks.isTemp(sl, pos)));
		// nothing is built or broken in the Spirit World (creative excepted)
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> SpiritWorld.mayEdit(player));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			// decision 121: a right click on a spirit pond speaks with Tui and La (the fish themselves are small and moving)
			if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && level.getBlockState(hit.getBlockPos()).is(ModBlocks.SPIRIT_WATER)
					&& SpiritTrade.fishAt(level, hit.getBlockPos()) != null) {
				if (player instanceof net.minecraft.server.level.ServerPlayer sp) SpiritTrade.atPond(sp, hit.getBlockPos());
				return net.minecraft.world.InteractionResult.SUCCESS;
			}
			return SpiritWorld.guardUseOnBlock(player);
		});
		UseItemCallback.EVENT.register((player, level, hand) -> SpiritWorld.guardUse(player, player.getItemInHand(hand)));

		ServerPlayerEvents.JOIN.register(player -> {
			Hover.repair(player);
			Progression.migrate(player); // decision 135: saves from before the water swap
			ServerNetworking.sendInitialState(player);
			if (!Benders.data(player).hasElement()) {
				player.sendSystemMessage(Component.translatable("message.avatarbending.choose_hint"));
			}
			SpiritWorld.onJoin(player);
			Possession.onJoin(player);
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			Possession.onLeave(player);
			com.avatarbending.ability.koizilla.Koizilla.forget(player);
			com.avatarbending.spirit.Insanity.forget(player);
			com.avatarbending.spirit.library.Library.forget(player);
			com.avatarbending.spirit.koh.KohTalk.forget(player);
			com.avatarbending.ability.avatar.AvatarAbilities.forget(player.getUUID());
			AbilityRunner.endAll(player, EndReason.LOGOUT);
			leaveRide(player);
			Freezes.thaw(player, false); // before the player is saved, so a mid-air freeze's flight is not kept
			AnimationSync.forget(player);
			Progression.forget(player.getUUID());
			FallGuard.forget(player.getUUID());
			Passives.forget(player.getUUID());
			Npcs.forget(player.getUUID());
			WindStaffItem.forget(player.getUUID());
			Meditation.forget(player.getUUID());
			Minigame.forget(player.getUUID());
			SpiritTrade.forget(player.getUUID());
			IrohDialogue.forget(player.getUUID());
			com.avatarbending.world.sanctuary.Sanctuary.forget(player.getUUID());
			com.avatarbending.spirit.AvatarSpirits.forget(player.getUUID());
			com.avatarbending.ability.earth.SeismicSense.forget(player.getUUID());
			Restraints.forget(player.getUUID());
			com.avatarbending.ability.fire.FireAbilities.forget(player.getUUID());
			com.avatarbending.world.sanctuary.DoorCutscene.forget(player);
			com.avatarbending.combat.CutsceneGuard.forget(player.getUUID());
		});
		// creatures that despawn or unload never die or log out: drop what was kept about them (a long-running server
		// would otherwise collect an entry for every hostile bender that ever fought)
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			// (their running abilities end on the runner's next tick, which ends sessions of removed entities)
			if (entity instanceof ServerPlayer || !(entity instanceof LivingEntity)) return;
			AnimationSync.forget(entity);
			FallGuard.forget(entity.getUUID());
			Restraints.forget(entity.getUUID());
			com.avatarbending.ability.fire.FireAbilities.forget(entity.getUUID());
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			// alive: leaving the End through the exit portal (a respawn, not a death); the Avatar State goes on
			AbilityRunner.endAll(oldPlayer, alive ? EndReason.INTERRUPTED : EndReason.DEATH);
			if (!alive) AvatarState.reset(newPlayer);
			else Benders.refreshPublic(newPlayer);
			Meditation.forget(newPlayer.getUUID());
			Hover.repair(newPlayer);
			ServerNetworking.sendInitialState(newPlayer);
			// the client builds its new player from the respawn packet: send the bender's data (blue fire and all) again
			// once it surely has, so nothing falls back to the defaults after a death (decision 128)
			for (int delay : new int[] {5, 40}) {
				com.avatarbending.world.Scheduler.later(delay, () -> {
					if (newPlayer.isRemoved() || newPlayer.connection == null) return;
					Benders.syncData(newPlayer);
					Benders.refreshPublic(newPlayer);
				});
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer p) com.avatarbending.ability.koizilla.Koizilla.forget(p);
			AbilityRunner.endAll(entity, EndReason.DEATH);
			AnimationSync.stopAll(entity);
			if (entity instanceof ServerPlayer p) AvatarState.reset(p);
		});

		EntityTrackingEvents.START_TRACKING.register(AnimationSync::onStartTracking);

		// frozen (Deep Freeze) and bloodbent (Puppet Master) players cannot attack, use or break anything
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> restrained(player));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> restrained(player));
		UseItemCallback.EVENT.register((player, level, hand) -> restrained(player));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> restrained(player));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> restrained(player));

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			// nobody is hurt while they watch a cutscene (decision 118); the void and /kill still count
			if (com.avatarbending.combat.CutsceneGuard.isProtected(entity) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
			// falling through the void under the bedrock leads into the spirit wilds (decision 128): it does not hurt
			if (!com.avatarbending.spirit.SpiritWilds.allowDamage(entity, source)) return false;
			if (com.avatarbending.combat.ClashSimulator.shielded(entity)) return false;
			// Grounded (earth passive): no suffocation damage for earth benders and earth-main avatars.
			if (source.is(DamageTypes.IN_WALL)) {
				Bender b = Benders.of(entity);
				if (b != null && b.hasPassive(Element.EARTH)) return false;
			}
			if (source.is(DamageTypeTags.IS_FALL)) {
				// Air Scooter, own Twister launch, end of Sky Tempest
				if (FallGuard.consume(entity)) return false;
				Bender b = Benders.of(entity);
				if (b != null && b.hasPassive(Element.AIR) && entity.level() instanceof ServerLevel level) {
					BendingSounds.play(level, entity.position(), "air.light_step", 1f); // Light Step softened it
				}
			}
			if (!FlameGuards.allowDamage(entity, source, amount)) return false;
			return WindSpheres.allowDamage(entity, source, amount);
		});
		// hits that really landed (not a shield block, not absorbed by the hurt cooldown) break concentration
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (!blocked && damageTaken > 0) AbilityRunner.onHurt(entity, source, damageTaken);
		});
	}

	/**
	 * Off a wave or spout before the player is saved: the ride is not saved with them (it has no owner when loaded
	 * again and vanishes), so they would join again in mid-air. They are set down on the ground below instead.
	 */
	private static void leaveRide(ServerPlayer player) {
		if (!(player.getVehicle() instanceof com.avatarbending.entity.StandingRide)) return;
		player.stopRiding();
		net.minecraft.core.BlockPos.MutableBlockPos p = player.blockPosition().mutable();
		for (int dy = 0; dy < 12 && p.getY() > player.level().getMinY(); dy++) {
			if (!player.level().getBlockState(p.below()).getCollisionShape(player.level(), p.below()).isEmpty()) {
				player.teleportTo(player.getX(), p.getY(), player.getZ());
				break;
			}
			p.move(0, -1, 0);
		}
		player.resetFallDistance();
	}

	private static InteractionResult restrained(Player player) {
		// a Koizilla has no hands for items: nothing is used, eaten, attacked or broken the ordinary way (decision 126)
		if (com.avatarbending.ability.koizilla.Koizilla.involved(player)) return InteractionResult.FAIL;
		if (!player.level().isClientSide()) {
			Restraints.Kind kind = Restraints.kind(player);
			if (kind != null) return InteractionResult.FAIL; // frozen, puppeted or stunned (decision 121)
		}
		return InteractionResult.PASS;
	}

	private static void loadData(MinecraftServer server) {
		AnimationRegistry.load(server.getResourceManager());
		SoundCueLoader.load(server.getResourceManager());
		com.avatarbending.trials.TrialLayout.load(server.getResourceManager());
	}

	private static void tick(MinecraftServer server) {
		Scheduler.tick(server);
		AbilityRunner.tick(server);
		Possession.tickAll();
		com.avatarbending.ability.avatar.AvatarAbilities.tick(server);
		com.avatarbending.ability.koizilla.KoizillaAbilities.tick(server);
		com.avatarbending.spirit.SpiritWilds.tick(server);
		com.avatarbending.world.entrance.Entrances.tick(server);
		com.avatarbending.trials.Trials.tick(server);
		com.avatarbending.spirit.library.Library.tick(server);
		com.avatarbending.spirit.koh.FaceTheft.tick(server);
		com.avatarbending.advancement.Achievements.checkAll(server);
		com.avatarbending.spirit.Insanity.tick(server);
		com.avatarbending.world.CelestialEvents.tick(server);
		com.avatarbending.spirit.AvatarSpirits.tick(server);
		com.avatarbending.world.raid.FireNationRaid.tick(server);
		com.avatarbending.ability.earth.SeismicSense.tick(server);
		Freezes.tick(server);
		com.avatarbending.combat.Beams.tick(server);
		BlockJobs.tick(server);
		TempLights.tick(server);
		Minigame.tick(server);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			PlayerBender b = new PlayerBender(p);
			Stamina.tick(b);
			Passives.tick(p, b);
			AvatarState.tick(p);
			WindStaffItem.tick(p);
			Meditation.tick(p);
			SpiritWorld.tick(p);
			b.runtime().expireCooldowns(p.level().getGameTime());
			ServerNetworking.syncRuntime(p, false);
		}
	}
}
