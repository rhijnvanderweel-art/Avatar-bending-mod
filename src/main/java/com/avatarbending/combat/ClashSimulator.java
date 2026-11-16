package com.avatarbending.combat;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;
import com.avatarbending.world.Scheduler;

/**
 * {@code /bending creative clash} (decision 115): practise a beam clash. A dummy bender of the chosen element appears
 * sixteen blocks ahead, facing the player, and the player's own element's beam starts (air: Gale Cannon, fire: Inferno
 * Blast, water: Water Cannon), at full power (noon or full moon) if asked. As soon as the player's beam is in the air,
 * the dummy fires its beam back, at full power if asked, and the clash begins. The dummy cannot be hurt until it is in
 * the clash, so it really is the clash that decides; whatever is left of it goes away a few seconds after.
 */
public final class ClashSimulator {
	/** Dummies that cannot be hurt yet (until they are in their clash). */
	private static final Set<UUID> SHIELDED = new HashSet<>();

	private ClashSimulator() {
	}

	/** Damage guard (ServerEvents): a dummy waiting for its clash takes no damage. */
	public static boolean shielded(LivingEntity e) {
		return SHIELDED.contains(e.getUUID());
	}

	public static void clear() {
		SHIELDED.clear();
	}

	/** The beam an element fires, or null (earth has none). */
	public static AbilityDef beamOf(Element element) {
		if (element == null) return null;
		return switch (element) {
			case AIR -> Abilities.GALE_CANNON;
			case FIRE -> Abilities.INFERNO_BLAST;
			case WATER -> Abilities.WATER_CANNON;
			default -> null;
		};
	}

	/** Starts a practice clash; returns a translation key for why it cannot start, or null. */
	public static String start(ServerPlayer player, Element opponent, boolean yoursFull, boolean theirsFull) {
		BenderData d = Benders.data(player);
		Element own = d.element() == Element.AVATAR ? d.mainElement() : d.element();
		AbilityDef mine = beamOf(own);
		AbilityDef theirs = beamOf(opponent);
		if (mine == null) return "creative.clash.no_beam";
		if (theirs == null) return "creative.clash.no_opponent_beam";
		NpcVariant variant = switch (opponent) {
			case AIR -> NpcVariant.AIR;
			case FIRE -> NpcVariant.FIRE;
			default -> NpcVariant.WATER;
		};
		ServerLevel level = (ServerLevel) player.level();
		BenderNpc dummy = Npcs.TYPES.get(variant).create(level, EntitySpawnReason.COMMAND);
		if (dummy == null) return "creative.clash.no_opponent_beam";
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : new Vec3(look.x, 0, look.z).normalize();
		Vec3 at = player.position().add(flat.scale(BendingConfig.get().d("combat.beamClash.simulatorDistance")));
		BlockPos pos = BlockPos.containing(at);
		for (int i = 0; i < 8 && !level.getBlockState(pos).isAir(); i++) pos = pos.above();
		Vec3 toPlayer = player.getEyePosition().subtract(Vec3.atBottomCenterOf(pos).add(0, dummy.getEyeHeight(), 0));
		float yaw = (float) Math.toDegrees(Math.atan2(-toPlayer.x, toPlayer.z));
		float pitch = (float) Math.toDegrees(-Math.asin(toPlayer.y / Math.max(1e-4, toPlayer.length())));
		dummy.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, pitch);
		dummy.setYHeadRot(yaw);
		dummy.setNoAi(true);
		SHIELDED.add(dummy.getUUID());
		dummy.setCustomName(Component.translatable("command.avatarbending.creative.clash.dummy"));
		level.addFreshEntity(dummy);
		// outside fighting mode the runner ends a player's abilities at once: the practice beam would die unseen
		PlayerBender you = new PlayerBender(player);
		if (!you.fighting()) com.avatarbending.net.ServerNetworking.setFighting(player, true);
		AbilityRunner.forceStart(you, mine, false, yoursFull && own == Element.WATER, yoursFull && own == Element.FIRE);
		watch(player, dummy, theirs, theirsFull && opponent == Element.WATER, theirsFull && opponent == Element.FIRE, 0, false);
		return null;
	}

	/**
	 * Every tick: once the player's beam is out, the dummy fires; once the dummy is in the clash it can be hurt; after the
	 * clash (or if nothing happens for half a minute) it is removed.
	 */
	private static void watch(ServerPlayer player, BenderNpc dummy, AbilityDef beam, boolean fullMoon, boolean noon, int age, boolean fired) {
		if (!dummy.isAlive() || player.hasDisconnected()) {
			SHIELDED.remove(dummy.getUUID());
			if (dummy.isAlive()) dummy.discard();
			return;
		}
		boolean nowFired = fired;
		if (!fired && Beams.hasBeam(player)) {
			nowFired = true;
			var bender = dummy.bender();
			AbilityRunner.forceStart(bender, beam, false, fullMoon, noon);
			if (beam == Abilities.WATER_CANNON) Scheduler.later(2, () -> AbilityRunner.npcInput(bender, beam, InputAction.RIGHT_RELEASE));
			// Gale Cannon fires by itself after its aim time (decision 121)
		}
		boolean clashing = BeamClash.inClash(dummy);
		if (clashing) SHIELDED.remove(dummy.getUUID());
		if (age > 600 || (nowFired && !clashing && age > 40 && !Beams.hasBeam(player) && !Beams.hasBeam(dummy))) {
			Scheduler.later(60, () -> {
				SHIELDED.remove(dummy.getUUID());
				if (dummy.isAlive()) dummy.discard();
			});
			return;
		}
		boolean f = nowFired;
		Scheduler.later(1, () -> watch(player, dummy, beam, fullMoon, noon, age + 1, f));
	}
}
