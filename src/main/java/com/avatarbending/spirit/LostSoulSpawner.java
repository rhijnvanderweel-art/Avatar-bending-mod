package com.avatarbending.spirit;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.config.ConfigTree;
import com.avatarbending.npc.LostSoul;

/**
 * Brings lost souls round anyone in the Fog of Lost Souls (decision 128): every {@code soulSpawnEveryTicks}, for each
 * player in the fog with fewer than {@code soulsPerPlayer} lost souls round them, one more appears out of the fog,
 * {@code soulMinDistance} to {@code soulMaxDistance} blocks away on the valley floor.
 */
final class LostSoulSpawner {
	private LostSoulSpawner() {
	}

	static void tick(ServerLevel wilds, ConfigTree.Section c) {
		for (ServerPlayer p : wilds.players()) {
			if (p.isSpectator() || !Insanity.inFog(wilds, p.blockPosition())) continue;
			int near = wilds.getEntitiesOfClass(LostSoul.class, p.getBoundingBox().inflate(c.d("soulMaxDistance") + 16.0)).size();
			if (near < c.i("soulsPerPlayer")) Insanity.spawnSoulNear(wilds, p.position(), c);
		}
	}
}
