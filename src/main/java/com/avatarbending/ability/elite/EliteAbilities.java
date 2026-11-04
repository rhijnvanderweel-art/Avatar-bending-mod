package com.avatarbending.ability.elite;

import java.util.function.Function;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.bender.Bender;

/** Registers the elite moves (decision 119): each may only start while its bender's elite hotbar is up. */
public final class EliteAbilities {
	private EliteAbilities() {
	}

	public static void register() {
		add(Abilities.ELITE_TIDE_BUBBLE, TideBubble::new, null);
		add(Abilities.ELITE_RING_TIDE, RingTide::new, null);
		add(Abilities.ELITE_GLACIER_PATH, GlacierPath::new, null);
		add(Abilities.ELITE_HAILSTORM, Hailstorm::new, null);
		add(Abilities.ELITE_SKY_LANCE, SkyLance::new, null);
		add(Abilities.ELITE_HAND_CANNON, HandCannon::new, HandCannon::check);
		add(Abilities.ELITE_TEMPEST_WALL, TempestWall::new, null);
		add(Abilities.ELITE_UNDERTOW_STRIKE, UndertowStrike::new, UndertowStrike::check);
		add(Abilities.ELITE_FIRE_GEYSER, FireGeyser::new, null);
		add(Abilities.ELITE_BOULDER_STORM, BoulderStorm::new, null);
		add(Abilities.ELITE_SPIKE_FIELD, SpikeField::new, null);
		add(Abilities.ELITE_FAIR_DUEL, FairDuel::new, FairDuel::check);
		add(Abilities.ELITE_CRUSHING_WALLS, CrushingWalls::new, null);
		TideBubble.init();
	}

	private static void add(AbilityDef def, Function<Bender, ActiveAbility> factory, Function<Bender, String> own) {
		AbilityRegistry.register(new AbilityImpl(def, b -> {
			String why = EliteMode.check(b, def);
			return why != null ? why : own == null ? null : own.apply(b);
		}, factory));
	}

	/** Some ability started for {@code b}: a Tide Bubble they hold falls apart (any other ability makes it go). */
	public static void onStarted(Bender b, AbilityDef def) {
		TideBubble.onOtherAbility(b, def);
	}

	/** Non-bending damage to a Tide Bubble's holder (ALLOW_DAMAGE): false cancels it. */
	public static boolean allowDamage(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.damagesource.DamageSource source,
			float amount) {
		return TideBubble.allowDamage(e, source, amount);
	}
}
