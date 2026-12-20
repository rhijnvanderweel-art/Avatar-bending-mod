package com.avatarbending.world;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;

import com.avatarbending.AvatarBending;
import com.avatarbending.registry.ModAttachments;

/**
 * Decision 138: a player saved in a level this jar does not have is sent to their respawn point when they join. Another
 * edition's jar, or a data pack since taken out, may have made that level. Without this they would stay where the game
 * puts them: at the same coordinates in the overworld, inside the rock, in the air or under the world. The level a player
 * is in is kept in {@link ModAttachments#LAST_LEVEL}: set when they join, leave or respawn, and checked every second.
 */
public final class LostLevel {
	private LostLevel() {
	}

	public static void onJoin(ServerPlayer player) {
		Identifier last = player.getAttached(ModAttachments.LAST_LEVEL);
		Identifier now = player.level().dimension().identifier();
		if (last != null && !last.equals(now)
				&& player.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, last)) == null) {
			AvatarBending.LOGGER.info("{} was saved in a level this world does not have; sent to their respawn point", player.getName().getString());
			player.teleport(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
			player.resetFallDistance();
			player.sendSystemMessage(Component.translatable("message.avatarbending.lost_level"));
		}
		remember(player);
	}

	/** Notes the level the player is in now (only written when it changed). */
	public static void remember(ServerPlayer player) {
		Identifier now = player.level().dimension().identifier();
		if (!now.equals(player.getAttached(ModAttachments.LAST_LEVEL))) player.setAttached(ModAttachments.LAST_LEVEL, now);
	}
}
