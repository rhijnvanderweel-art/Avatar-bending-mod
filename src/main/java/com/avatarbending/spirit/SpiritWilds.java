package com.avatarbending.spirit;

import java.util.ArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.sound.BendingSounds;

/**
 * The spirit wilds (decision 128): a second spirit world, open to everyone, that lies under the overworld's bedrock.
 *
 * <p>Someone who breaks through the bedrock and falls does not die in the void: past {@code transferY} (three hundred
 * blocks under the bedrock's top, near enough) they are in the spirit wilds instead ({@code avatarbending:spirit_wilds},
 * the same x and z), still falling, and land unhurt on its wide plains of turf. The overworld's void does not hurt them on
 * the way down. Its chunks only load once someone is there: the overworld's are never loaded twice for it.
 *
 * <p>Blocks can be placed and broken only between {@code buildMin} and {@code buildMax}: the sky above is like the void
 * over a world, the floor below like bedrock ({@link #mayBuild}). The way back is up: someone who flies above
 * {@code exitY} comes out under the overworld's bedrock, where they fell in (or the library's owl takes them, decision
 * 128). The terrain (noise settings, biomes, surface rules, plants) is data: {@code data/avatarbending/dimension},
 * {@code worldgen/noise_settings/spirit_wilds.json} and the three biomes.
 */
public final class SpiritWilds {
	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, AvatarBending.id("spirit_wilds"));
	private static final String CFG = "spiritWilds";

	private SpiritWilds() {
	}

	public static boolean isWilds(Level level) {
		return level != null && level.dimension() == LEVEL;
	}

	/** True if blocks may be placed or broken at {@code pos} in {@code level} (always, outside the spirit wilds). */
	public static boolean mayBuild(Level level, BlockPos pos) {
		if (!isWilds(level)) return true;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		return pos.getY() >= c.i("buildMin") && pos.getY() <= c.i("buildMax");
	}

	/** Every server tick: those falling out of the overworld land here, those flying out of here come out up there. */
	public static void tick(MinecraftServer server) {
		ServerLevel over = server.overworld();
		ServerLevel wilds = server.getLevel(LEVEL);
		if (wilds == null) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		for (ServerPlayer p : new ArrayList<>(over.players())) {
			if (p.isSpectator() || p.isPassenger() || p.getY() >= c.d("transferY")) continue;
			fallIn(p, wilds, c);
		}
		for (ServerPlayer p : new ArrayList<>(wilds.players())) {
			if (p.isSpectator() || p.isPassenger() || p.getY() <= c.d("exitY")) continue;
			climbOut(p, over, c);
		}
		SpiritSpawner.tick(wilds);
	}

	/** Into the spirit wilds, at the same place and still falling, and unhurt when they land. */
	private static void fallIn(ServerPlayer p, ServerLevel wilds, ConfigTree.Section c) {
		Vec3 v = p.getDeltaMovement();
		p.teleport(new TeleportTransition(wilds, p.position(), v, p.getYRot(), p.getXRot(), TeleportTransition.DO_NOTHING));
		p.resetFallDistance();
		FallGuard.grant(p, c.i("arrivalGuardTicks"));
		p.sendOverlayMessage(Component.translatable("message.avatarbending.spirit_wilds.fall_in"));
		BendingSounds.play(p, "spirit.wilds_arrive", 1f);
		com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.advancement.Achievements.SPIRIT_WILDS);
	}

	/** Out of the top of the spirit wilds: under the overworld's bedrock again, still rising. */
	private static void climbOut(ServerPlayer p, ServerLevel over, ConfigTree.Section c) {
		p.teleport(new TeleportTransition(over, p.position(), p.getDeltaMovement(), p.getYRot(), p.getXRot(), TeleportTransition.DO_NOTHING));
		p.resetFallDistance();
		FallGuard.grant(p, c.i("arrivalGuardTicks"));
	}

	/**
	 * The overworld's void does not hurt someone falling through it towards the spirit wilds (they will be there before it
	 * could matter). Returns false to cancel the damage.
	 */
	public static boolean allowDamage(LivingEntity e, DamageSource source) {
		if (!(e instanceof Player) || !source.is(DamageTypes.FELL_OUT_OF_WORLD)) return true;
		if (e.level().dimension() != Level.OVERWORLD) return true;
		return e.getY() < BendingConfig.get().d(CFG + ".voidSafeAbove");
	}
}
