package com.avatarbending.ability.koizilla;

import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.avatarbending.AvatarBending;
import com.avatarbending.ability.blood.Possession;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.debug.WorldTest;

/** The Koizilla's part of the CI's world test (decision 138: run by its extension). */
public final class KoizillaTest {
	private KoizillaTest() {
	}

	public static void run(MinecraftServer server, List<String> problems) {
		koizilla(server, server.overworld(), problems);
	}

	/**
	 * The Koizilla (decision 126), with a fake player: the form begins, its body carries the player and can be found by a
	 * search that only touches it, its hits are cut to the configured share, its fists, its ice spikes and its domain run,
	 * no tsunami rises inside the domain, and when the form ends nothing of it is left.
	 */
	private static void koizilla(MinecraftServer server, ServerLevel level, List<String> problems) {
		int x = WorldTest.FAR + 400, z = WorldTest.FAR - 300;
		// the ground the giant looks at and plants its ice in
		for (int cx = -4; cx <= 4; cx++) {
			for (int cz = -4; cz <= 4; cz++) level.getChunk((x >> 4) + cx, (z >> 4) + cz);
		}
		int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
		FakePlayer p = WorldTest.player(level, "BendingTestKoizilla");
		p.snapTo(x + 0.5, ground, z + 0.5, 0f, 0f);
		ElementService.assign(p, Element.WATER);
		com.avatarbending.ability.koizilla.Koizilla.grant(p, true);
		// a player's stamina is only filled on their first tick, and a fake player never ticks
		com.avatarbending.bender.Stamina.refill(new com.avatarbending.bender.PlayerBender(p));
		float healthBefore = p.getMaxHealth();
		int tempBefore = com.avatarbending.world.TempBlocks.count();
		float plain = com.avatarbending.combat.DamageReducers.apply(p, level.damageSources().generic(), 10f);
		if (!com.avatarbending.ability.koizilla.Koizilla.becomeNow(p)) {
			problems.add("koizilla: the form could not begin");
			return;
		}
		com.avatarbending.entity.KoizillaEntity body = com.avatarbending.ability.koizilla.Koizilla.body(p);
		com.avatarbending.bender.PlayerBender b = new com.avatarbending.bender.PlayerBender(p);
		try {
			if (body == null || !com.avatarbending.ability.koizilla.Koizilla.inForm(p)) {
				problems.add("koizilla: the player is not in the form after transforming");
				return;
			}
			// (a fake player refuses to ride anything, so the seat in the chest cannot be checked here)
			if (p.getMaxHealth() <= healthBefore) problems.add("koizilla: the giant has no more health than the player had");
			float cut = com.avatarbending.combat.DamageReducers.apply(p, level.damageSources().generic(), 10f);
			if (Math.abs(cut - plain * com.avatarbending.config.BendingConfig.get().f("koizilla.damageTaken")) > 0.01f) {
				problems.add("koizilla: a hit of " + plain + " is cut to " + cut + ", not to the configured share");
			}
			if (!com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_FISTS.id())) {
				problems.add("koizilla: the fists are not out");
			}
			body.tick();
			body.tick();
			// a small search that only touches the foot of the body, eight blocks from its middle, finds a piece of it
			Vec3 side = new Vec3(body.getX() + 8, body.baseY(1f) + 5, body.getZ());
			List<com.avatarbending.entity.KoiBody> touched = level.getEntitiesOfClass(com.avatarbending.entity.KoiBody.class, new AABB(side, side).inflate(0.5));
			if (touched.isEmpty()) problems.add("koizilla: a search that touches the body finds no piece of it");
			else if (!touched.get(0).belongsTo(p)) problems.add("koizilla: the piece found does not belong to its player");

			// a click punches
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_PRESS, false, 0, false);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_RELEASE, false, 0, false);
			if (body.action() != com.avatarbending.entity.KoizillaEntity.PUNCH) problems.add("koizilla: a click did not start a punch");
			for (int k = 0; k < 20; k++) com.avatarbending.ability.AbilityRunner.tick(server);

			// looking down, a click smashes the ground where the fists reach it: between smashNear and smashFar body heights out
			p.setXRot(70f);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_PRESS, false, 0, false);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_RELEASE, false, 0, false);
			if (body.action() != com.avatarbending.entity.KoizillaEntity.SMASH) {
				problems.add("koizilla: a click looking down did not start a smash");
			} else {
				org.joml.Vector3fc aim = body.target();
				double out = Math.sqrt(aim.x() * aim.x() + aim.z() * aim.z()), h = body.fullHeight();
				com.avatarbending.config.ConfigTree.Section f = com.avatarbending.config.BendingConfig.get().section("abilities.koizilla.fists");
				if (out < f.d("smashNear") * h - 1 || out > f.d("smashFar") * h + 1) {
					problems.add("koizilla: the smash was aimed " + Math.round(out) + " blocks out, not where its fists reach the ground");
				}
			}
			for (int k = 0; k < 30; k++) com.avatarbending.ability.AbilityRunner.tick(server);

			// slot 4: spikes of ice, made of temporary blocks
			p.setXRot(60f);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.RIGHT_PRESS, false, 3, false);
			if (!com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_SPIKES.id())) {
				problems.add("koizilla: the ice spikes did not start (" + koiState(p, b, com.avatarbending.ability.Abilities.KOI_SPIKES) + ")");
			}
			for (int k = 0; k < 40; k++) {
				com.avatarbending.ability.AbilityRunner.tick(server);
				com.avatarbending.ability.koizilla.IceSpikes.tick(server);
			}
			if (com.avatarbending.world.TempBlocks.count() <= tempBefore) {
				problems.add("koizilla: the ice spikes placed no blocks (" + koiState(p, b, com.avatarbending.ability.Abilities.KOI_SPIKES) + ")");
			}

			// slot 3: the domain, and no tsunami inside it
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.RIGHT_PRESS, false, 2, false);
			if (!com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_DOMAIN.id())) {
				problems.add("koizilla: the domain did not start (" + koiState(p, b, com.avatarbending.ability.Abilities.KOI_DOMAIN) + ")");
			}
			for (int k = 0; k < 50; k++) com.avatarbending.ability.AbilityRunner.tick(server);
			if (!com.avatarbending.ability.koizilla.Domains.inside(level, p.position())) problems.add("koizilla: no domain stands round the giant after the cast");
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.RIGHT_PRESS, false, 1, false);
			if (com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_WRATH.id())) {
				problems.add("koizilla: Ocean's Wrath started inside a domain");
			}
		} finally {
			com.avatarbending.ability.koizilla.Koizilla.end(p, true);
			// nothing ticks the world during this test: what would melt away over the next second is removed here
			if (body != null) {
				for (com.avatarbending.entity.KoiBody part : level.getEntitiesOfClass(com.avatarbending.entity.KoiBody.class, body.getBoundingBox().inflate(160))) part.discard();
				body.discard();
			}
			com.avatarbending.ability.koizilla.Domains.clear();
		}
		if (com.avatarbending.ability.koizilla.Koizilla.involved(p)) problems.add("koizilla: the form did not end");
		if (Math.abs(p.getMaxHealth() - healthBefore) > 0.01f) problems.add("koizilla: the player's health did not go back to what it was");
		if (com.avatarbending.world.TempBlocks.count() != tempBefore) problems.add("koizilla: ice was left standing after the form ended");
		if (com.avatarbending.ability.koizilla.Domains.inside(level, p.position())) problems.add("koizilla: the domain still stands after the form ended");
		com.avatarbending.ability.koizilla.Koizilla.grant(p, false);
		AvatarBending.LOGGER.info("World test: the Koizilla form checked");
	}

	/** Everything that decides whether a Koizilla move may start, for the report of a failed check. */
	private static String koiState(FakePlayer p, com.avatarbending.bender.PlayerBender b, com.avatarbending.ability.AbilityDef def) {
		com.avatarbending.entity.KoizillaEntity body = com.avatarbending.ability.koizilla.Koizilla.body(p);
		return "fighting=" + b.fighting() + " form=" + com.avatarbending.ability.koizilla.Koizilla.inForm(p) + " body=" + (body != null)
				+ " alive=" + p.isAlive() + " removed=" + p.isRemoved() + " spectator=" + p.isSpectator() + " element=" + b.element()
				+ " restrained=" + com.avatarbending.ability.Restraints.isRestrained(p) + " possessing=" + Possession.isPossessing(p)
				+ " cooldown=" + b.runtime().onCooldown(def.id(), b.now()) + " check=" + com.avatarbending.ability.koizilla.Koizilla.check(b)
				+ " fists=" + com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_FISTS.id())
				+ " health=" + p.getHealth() + " stamina=" + b.runtime().stamina() + " at=" + p.blockPosition() + " loaded=" + ((ServerLevel) p.level()).isLoaded(p.blockPosition());
	}
}
