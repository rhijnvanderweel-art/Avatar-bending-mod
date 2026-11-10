package com.avatarbending.ability.avatar;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.TsunamiEntity;
import com.avatarbending.registry.ModEntities;

/**
 * Ocean's Wrath (Avatar State, water; decisions 109, 115, 121). The avatar calls the sea ({@code callTicks}); then
 * {@code spawnAhead} blocks in front of them a tsunami {@code height} high and {@code width} wide rises out of the ground
 * and rolls away from them for {@code durationTicks}, at the level it rose at ({@link TsunamiEntity}). No storm any
 * more (decision 121): the sky stays as it was. The avatar is never hit by their own wave.
 */
final class OceansWrath extends AvatarMove {
	private TsunamiEntity wave;

	OceansWrath(Bender bender) {
		super(bender, Abilities.OCEANS_WRATH);
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		holdStill(true);
		playAnim("avatar/oceans_wrath_call");
		cue("water.oceans_wrath_call");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		int call = c.i("callTicks");
		if (age < call) return;
		if (wave == null) {
			raise(c);
			return;
		}
		// on its own clock too: a wave that rolled into ground nobody keeps loaded stops ticking and would never end
		if (wave.isRemoved() || age > call + c.i("durationTicks") + 5) {
			if (!wave.isRemoved()) wave.discard();
			finish(EndReason.FINISHED);
		}
	}

	private void raise(ConfigTree.Section c) {
		ServerLevel level = level();
		Vec3 dir = lookFlat();
		// its back edge lands spawnAhead in front of the avatar: the whole wave rises in front of them
		Vec3 at = entity().position().add(dir.scale(c.d("spawnAhead") + c.d("backReach") * c.d("height")));
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
		wave = ModEntities.TSUNAMI.create(level, EntitySpawnReason.TRIGGERED);
		if (wave == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		wave.init(bender, def, harmless());
		wave.setPos(at.x, ground, at.z);
		wave.setup(dir, c.f("width"), c.f("height"), c.i("durationTicks"), c.i("riseTicks"));
		level.addFreshEntity(wave);
		holdStill(false);
		playAnim("avatar/oceans_wrath_release");
		cue("water.oceans_wrath_rise");
		// the crest stands far ahead (its long back reaches to just in front of the avatar): felt and seen from there too
		double reach = c.d("shakeRadius") + c.d("backReach") * c.d("height");
		Cinematics.shake(level, at, reach, 0.7f, c.i("durationTicks"));
		farFx(level, "water.tsunami_rise", at, dir, c.f("width"), 0, reach);
		fired(true);
		startCooldown();
	}

	@Override
	protected void end(EndReason reason) {
		if (wave != null && !wave.isRemoved() && reason != EndReason.FINISHED) wave.discard();
	}
}
