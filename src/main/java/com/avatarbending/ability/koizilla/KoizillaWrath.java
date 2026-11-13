package com.avatarbending.ability.koizilla;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.entity.TsunamiEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;

/**
 * The Koizilla's second move (decision 126): Ocean's Wrath, the tsunami of the Avatar State's water move, raised by
 * the giant. It lifts both arms ({@code callTicks}), then throws them forward and the wave rises in front of it and
 * rolls away: the same {@link TsunamiEntity} with the same numbers ({@code abilities.water.oceans_wrath}); only the
 * calling time and the cooldown are the giant's own. It cannot be raised inside a Koizilla's domain.
 */
final class KoizillaWrath extends ActiveAbility {
	private KoizillaEntity body;
	private boolean raised;

	KoizillaWrath(Bender bender) {
		super(bender, Abilities.KOI_WRATH);
	}

	@Override
	protected void onStart() {
		body = Koizilla.body(entity());
		if (body == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		body.act(KoizillaEntity.RAISE, KoizillaEntity.BOTH, body.position());
		BendingSounds.play(entity(), "water.oceans_wrath_call", 2f);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (body == null || body.isRemoved()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (!raised && age >= c.i("callTicks")) {
			raised = true;
			raise();
		}
		if (age >= c.i("callTicks") + c.i("releaseTicks")) finish(EndReason.FINISHED);
	}

	private void raise() {
		ServerLevel level = level();
		ConfigTree.Section w = BendingConfig.get().section(Abilities.OCEANS_WRATH.configSection());
		Vec3 dir = lookFlat();
		// its back edge lands spawnAhead in front of the giant: the whole wave rises before it
		Vec3 at = body.position().add(dir.scale(w.d("spawnAhead") + w.d("backReach") * w.d("height")));
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
		TsunamiEntity wave = ModEntities.TSUNAMI.create(level, EntitySpawnReason.TRIGGERED);
		if (wave == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		wave.init(bender, Abilities.OCEANS_WRATH, harmless());
		wave.setPos(at.x, ground, at.z);
		wave.setup(dir, w.f("width"), w.f("height"), w.i("durationTicks"), w.i("riseTicks"));
		level.addFreshEntity(wave);
		wave.keepTicking(level);
		body.act(KoizillaEntity.PUSH, KoizillaEntity.BOTH, at);
		BendingSounds.play(entity(), "water.oceans_wrath_rise", 2f);
		double reach = w.d("shakeRadius") + w.d("backReach") * w.d("height");
		Cinematics.shake(level, at, reach, 0.7f, w.i("durationTicks"));
		Koizilla.far(level, "water.tsunami_rise", at, dir, w.f("width"), 0);
		fired(true);
		startCooldown();
	}
}
