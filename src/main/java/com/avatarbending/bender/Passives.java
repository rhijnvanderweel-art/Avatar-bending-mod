package com.avatarbending.bender;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.world.TimeConditions;

/**
 * Passives of the main element, re-checked once a second so element changes, avatar choices and respawns are picked up
 * without extra hooks.
 * <ul>
 * <li>Light Step (air): fall damage times {@code passives.lightStepFallDamageMultiplier} through the vanilla
 * fall-damage-multiplier attribute.</li>
 * <li>Ember Skin (fire): fire immune (see {@code EntityMixin}); flagged in the public state so client and server agree.
 * A soft sizzle plays when fire or lava touches the bender.</li>
 * <li>Moon (water benders, water-main avatars, avatars who learned it): flagged in the public state while it is full
 * moon, so the client shows the full-moon (dark blue) ability icons.</li>
 * <li>Sun (fire benders and avatars who know Inferno Blast and have the sun's advantage): flagged while it is high noon.</li>
 * </ul>
 * When either power comes on, the player gets a toast and a sound (decision 115: "make the user know"), and the HUD
 * makes the empowered slots glow while it lasts.
 */
public final class Passives {
	public static final Identifier LIGHT_STEP = AvatarBending.id("light_step");
	public static final String EMBER_SKIN = "fire.ember_skin";
	public static final String MOONLIT = "water.moonlit";
	public static final String SUNLIT = "fire.sunlit";
	private static final Map<UUID, Long> LAST_SIZZLE = new HashMap<>();

	private Passives() {
	}

	public static void tick(ServerPlayer player, Bender bender) {
		if (player.tickCount % 20 == 0) apply(player, bender);
		if (hasEmberSkin(player)) emberSkinTick(player);
	}

	public static void apply(LivingEntity entity, Bender bender) {
		if (bender != null && bender.hasPassive(Element.AIR)) {
			double mult = BendingConfig.get().d("passives.lightStepFallDamageMultiplier");
			Attr.set(entity, Attributes.FALL_DAMAGE_MULTIPLIER, LIGHT_STEP, mult - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(entity, Attributes.FALL_DAMAGE_MULTIPLIER, LIGHT_STEP);
		}
		boolean ember = bender != null && bender.hasPassive(Element.FIRE);
		PublicBenderState pub = Benders.publicState(entity);
		if ((pub.visual(EMBER_SKIN) != 0) != ember) Benders.setPublic(entity, pub.withVisual(EMBER_SKIN, ember ? 1 : 0));
		if (ember && entity.isOnFire()) entity.clearFire();
		// full-moon versions active for this bender: their water icons turn dark blue (read by the client)
		boolean moonlit = bender != null && bender.hasAdvantage(Advantage.MOON) && TimeConditions.isFullMoon(entity.level());
		pub = Benders.publicState(entity);
		if ((pub.visual(MOONLIT) != 0) != moonlit) {
			Benders.setPublic(entity, pub.withVisual(MOONLIT, moonlit ? 1 : 0));
			if (moonlit && entity instanceof ServerPlayer p) ServerNet.send(p, new Payloads.Unlock("power", "full_moon"));
		}
		// high noon: Inferno Blast in its noon version (only someone who knows it gets the alert)
		boolean sunlit = bender != null && entity instanceof ServerPlayer sp && knowsInfernoBlast(Benders.data(sp))
				&& bender.hasAdvantage(Advantage.SUN) && TimeConditions.isNoon(entity.level());
		pub = Benders.publicState(entity);
		if ((pub.visual(SUNLIT) != 0) != sunlit) {
			Benders.setPublic(entity, pub.withVisual(SUNLIT, sunlit ? 1 : 0));
			if (sunlit && entity instanceof ServerPlayer p) ServerNet.send(p, new Payloads.Unlock("power", "high_noon"));
		}
	}

	private static boolean knowsInfernoBlast(BenderData d) {
		String id = Abilities.INFERNO_BLAST.id();
		if (d.element() == Element.FIRE) return d.isUnlocked(id);
		return d.element() == Element.AVATAR && id.equals(d.avatarChoice(Abilities.avatarSlotOf(Abilities.INFERNO_BLAST)));
	}

	/** True while the bender's Inferno Blast is in its noon version (synced, readable on the client). */
	public static boolean sunlit(LivingEntity entity) {
		return Benders.publicState(entity).visual(SUNLIT) != 0;
	}

	/** True while the bender's water abilities are in their full-moon versions (synced, readable on the client). */
	public static boolean moonlit(LivingEntity entity) {
		return Benders.publicState(entity).visual(MOONLIT) != 0;
	}

	/** Fire benders and fire-main avatars: never burn (read on both sides from the synced public state). */
	public static boolean hasEmberSkin(LivingEntity entity) {
		return Benders.publicState(entity).visual(EMBER_SKIN) != 0;
	}

	private static void emberSkinTick(LivingEntity e) {
		boolean touching = e.isInLava() || e.level().getBlockState(e.blockPosition()).is(BlockTags.FIRE);
		if (!touching || !(e.level() instanceof ServerLevel level)) return;
		long now = level.getGameTime();
		Long last = LAST_SIZZLE.get(e.getUUID());
		if (last != null && now - last < BendingConfig.get().i("fire.emberSkinSoundIntervalTicks")) return;
		LAST_SIZZLE.put(e.getUUID(), now);
		BendingSounds.play(level, e.position(), "fire.ember_skin", 1f);
	}

	public static void forget(UUID id) {
		LAST_SIZZLE.remove(id);
	}
}
