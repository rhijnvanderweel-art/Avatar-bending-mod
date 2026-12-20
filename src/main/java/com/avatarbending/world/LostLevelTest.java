package com.avatarbending.world;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.entity.FakePlayer;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.registry.ModAttachments;

/**
 * Smoke test of {@link LostLevel} (decision 138), in every jar: a player saved in a level this world has stays where they
 * are when they join; a player saved in a level it does not have (as when another edition's jar wrote the save) is put at
 * their respawn point; and either way the level they are in now is what is kept.
 */
public final class LostLevelTest {
	private LostLevelTest() {
	}

	public static void run(MinecraftServer server, List<String> problems) {
		ServerLevel level = server.overworld();
		FakePlayer p = FakePlayer.get(level, new GameProfile(UUID.nameUUIDFromBytes("avatarbending:lost_level_test".getBytes()), "lost_level_test"));
		Identifier here = level.dimension().identifier();
		Vec3 spawn = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING).position();
		Vec3 far = new Vec3(spawn.x + 1000.5, 300, spawn.z + 1000.5);

		p.snapTo(far.x, far.y, far.z, 0f, 0f);
		p.setAttached(ModAttachments.LAST_LEVEL, here);
		LostLevel.onJoin(p);
		if (p.position().distanceTo(far) > 0.01) problems.add("lost level: a player saved in the overworld was moved on joining, to " + p.blockPosition().toShortString());

		p.setAttached(ModAttachments.LAST_LEVEL, AvatarBending.id("lost_level_test"));
		LostLevel.onJoin(p);
		double fromSpawn = Math.hypot(p.getX() - spawn.x, p.getZ() - spawn.z);
		if (p.position().distanceTo(far) < 1 || fromSpawn > 48) {
			problems.add("lost level: a player saved in a level this world does not have was not put at their respawn point near "
					+ spawn + " but at " + p.blockPosition().toShortString());
		}
		if (!here.equals(p.getAttached(ModAttachments.LAST_LEVEL))) {
			problems.add("lost level: after joining, the level kept for the player is " + p.getAttached(ModAttachments.LAST_LEVEL) + ", not " + here);
		}
	}
}
