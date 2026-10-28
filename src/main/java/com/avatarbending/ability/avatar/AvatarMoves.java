package com.avatarbending.ability.avatar;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.bender.SubElement;
import com.avatarbending.bender.TestModes;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.sound.BendingSounds;

/**
 * The Avatar State's own moves (decision 109). While an avatar is in the state, every fighting slot (the base slot,
 * slots 2-7 and the sub-element slots) becomes the state move its ability's number decides: air 1-6 Sky Maelstrom,
 * air 7-9 Gale Cannon; water Ocean's Wrath; fire 1-4 Phoenix Dive, fire 5-8 Comet Fall; earth 1-3 Titan Wall, earth
 * 4-8 Earthen Moon; bloodbending 1 Blood Frenzy, 2 Moon Call; lightning Sky Splitter. Two slots can become the same move.
 * <p>
 * Each move costs power ({@code power} in the move's config section) out of {@code avatar.statePowerBudget} per
 * Avatar State: every element move costs 1 of 3, the sub-bending moves cost none but have long cooldowns (decision
 * 115). Once it is spent, the avatar is burned out for {@code avatar.statePowerBurnOutTicks} when the last move ends;
 * leaving the Avatar State ends that burn-out.
 * <p>
 * A slot only becomes its state move once the avatar has learned that element's full potential (decision 115): air
 * from the air statues in an air temple's sanctuary, fire from Roku's spirit in a fire temple, earth from Kyoshi's spirit
 * on Kyoshi Island, water from Tui and La in the Spirit World. Lightning moves follow fire, bloodbending moves water.
 * Until then the slot keeps its ordinary ability, with the Avatar State's usual boost.
 */
public final class AvatarMoves {
	/** Bender stat: power spent in the current Avatar State. */
	public static final String POWER_STAT = "avatar_state_power";

	private AvatarMoves() {
	}

	/** The state move a slot's ability becomes (null: the slot has none, e.g. an item ability). */
	public static AbilityDef replacement(AbilityDef def) {
		if (def == null || def.isPassive()) return null;
		if (Abilities.isAvatarMove(def)) return def;
		ConfigTree c = BendingConfig.get();
		if (def.isSub()) {
			if (def.sub() == SubElement.LIGHTNING) return Abilities.SKY_SPLITTER;
			return def.number() <= 1 ? Abilities.BLOOD_FRENZY : Abilities.MOON_CALL;
		}
		int n = def.number();
		if (n <= 0) return null;
		return switch (def.element()) {
			case AIR -> n <= c.i("avatar.stateMoves.airMaelstromUpTo") ? Abilities.SKY_MAELSTROM : Abilities.GALE_CANNON;
			case WATER -> Abilities.OCEANS_WRATH;
			case FIRE -> n <= c.i("avatar.stateMoves.firePhoenixUpTo") ? Abilities.PHOENIX_DIVE : Abilities.COMET_FALL;
			case EARTH -> n <= c.i("avatar.stateMoves.earthWallUpTo") ? Abilities.TITAN_WALL : Abilities.EARTHEN_MOON;
			default -> null;
		};
	}

	/** True if this bender's slots are state moves right now: a player avatar in the Avatar State. */
	public static boolean active(Bender b) {
		return b.player() != null && b.isAvatar() && b.inAvatarState();
	}

	/** The element whose full potential a slot's ability needs (sub-bending follows its parent), or null. */
	public static Element potentialElement(AbilityDef def) {
		if (def == null) return null;
		if (def.isSub()) return def.sub().parent();
		return def.element() == Element.AVATAR ? null : def.element();
	}

	/** True if {@code data} has learned the full potential that {@code def}'s state move needs. */
	public static boolean learned(BenderData data, AbilityDef def) {
		if (Abilities.isAvatarMove(def)) return true;
		Element e = potentialElement(def);
		return e != null && data.hasFullPotential(e);
	}

	/** Server: what a pressed slot means for this bender. */
	public static AbilityDef resolve(Bender b, AbilityDef def) {
		if (def == null || !active(b) || !learned(Benders.data(b.player()), def)) return def;
		AbilityDef r = replacement(def);
		return r == null ? def : r;
	}

	/** Client (HUD): the same, from the synced data and public state. */
	public static AbilityDef resolve(BenderData data, PublicBenderState pub, AbilityDef def) {
		if (def == null || data.element() != Element.AVATAR || !pub.avatarState() || !learned(data, def)) return def;
		AbilityDef r = replacement(def);
		return r == null ? def : r;
	}

	/** Teaches an avatar an element's full potential (shrines, Tui and La), with its light, sound and message. */
	public static boolean teach(ServerPlayer p, Element element) {
		BenderData d = Benders.data(p);
		if (d.element() != Element.AVATAR || d.hasFullPotential(element)) return false;
		d.setFullPotential(element, true);
		Benders.syncData(p);
		p.sendOverlayMessage(Component.translatable("message.avatarbending.full_potential", Component.translatable(element.translationKey())));
		p.sendSystemMessage(Component.translatable("message.avatarbending.full_potential.detail", Component.translatable(element.translationKey())));
		BendingSounds.play(p, "avatar.full_potential");
		Fx.send(p.level(), "spirit.full_potential", p.position(), Vec3.ZERO, element.ordinal(), element.color());
		int learned = 0;
		for (Element e : Element.CLASSIC) {
			if (d.hasFullPotential(e)) learned++;
		}
		Achievements.fire(p, Achievements.FULL_POTENTIAL, learned);
		return true;
	}

	public static int cost(AbilityDef move) {
		return BendingConfig.get().i(move.configSection() + ".power");
	}

	public static int budget() {
		return BendingConfig.get().i("avatar.statePowerBudget");
	}

	public static int spent(BenderData data) {
		return (int) Math.round(data.stat(POWER_STAT));
	}

	/** Start check of a state move: is enough power left in this Avatar State? */
	public static String check(Bender b, AbilityDef move) {
		ServerPlayer p = b.player();
		if (p == null) return null; // NPCs (the CI test) have no budget
		if (!b.inAvatarState()) return "avatar_state_only";
		if (TestModes.endlessAvatarState(p)) return null; // testing: the power never runs out
		if (move == Abilities.MOON_CALL && MoonCall.dismissing(b)) return null;
		return spent(Benders.data(p)) + cost(move) > budget() ? "avatar_power_spent" : null;
	}

	/** A state move started: its power is used up. */
	public static void spend(Bender b, AbilityDef move) {
		ServerPlayer p = b.player();
		if (p == null || TestModes.endlessAvatarState(p)) return;
		BenderData d = Benders.data(p);
		d.setStat(POWER_STAT, spent(d) + cost(move));
		Benders.syncData(p);
	}

	/** A state move ended: with the power all spent, the avatar is burned out (the state itself goes on). */
	public static void afterMove(Bender b) {
		ServerPlayer p = b.player();
		if (p == null || spent(Benders.data(p)) < budget() || TestModes.endlessAvatarState(p)) return;
		if (com.avatarbending.ability.AbilityRunner.isBurnedOut(p)) return;
		int ticks = BendingConfig.get().i("avatar.statePowerBurnOutTicks");
		if (ticks > 0) p.addEffect(new MobEffectInstance(ModEffects.BURN_OUT, ticks, 0, false, true, true));
	}

	/** A new Avatar State: all power back. */
	public static void reset(ServerPlayer p) {
		BenderData d = Benders.data(p);
		if (d.stat(POWER_STAT) == 0) return;
		d.setStat(POWER_STAT, 0);
		Benders.syncData(p);
	}
}
