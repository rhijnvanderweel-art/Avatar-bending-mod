package com.avatarbending.ability.avatar;

import java.util.UUID;

import net.minecraft.server.MinecraftServer;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers the Avatar State moves (decision 109) and their shared rules. */
public final class AvatarAbilities {
	private AvatarAbilities() {
	}

	public static void register() {
		AbilityRegistry.register(AbilityImpl.of(Abilities.SKY_MAELSTROM, SkyMaelstrom::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.GALE_CANNON, GaleCannon::new));
		// no tsunami rises inside a Koizilla's domain (decision 126)
		AbilityRegistry.register(new AbilityImpl(Abilities.OCEANS_WRATH,
				b -> com.avatarbending.ability.koizilla.Domains.inside(b.level(), b.entity().position()) ? "koizilla_domain" : null, OceansWrath::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.BLOOD_FRENZY, b -> BloodFrenzy.victim(b) == null ? "no_target" : null,
				BloodFrenzy::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.MOON_CALL, MoonCall::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.PHOENIX_DIVE, PhoenixDive::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.COMET_FALL, CometFall::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.SKY_SPLITTER, SkySplitter::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.TITAN_WALL, TitanWall::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.EARTHEN_MOON, EarthenMoon::new));
		PhoenixDive.init();
		TitanWall.init();
	}

	/** Every server tick (ongoing effects that outlive their ability). */
	public static void tick(MinecraftServer server) {
		BloodFrenzy.tickAll(server);
	}

	public static void forget(UUID player) {
		BloodFrenzy.forget(player);
	}

	public static void clear() {
		BloodFrenzy.clear();
	}
}
