package com.avatarbending.ability.avatar;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.TsunamiEntity;
import com.avatarbending.registry.ModEntities;

/**
 * Ocean's Wrath (Avatar State, water; decision 109). First the sky turns: a thunderstorm breaks over the world
 * ({@code stormTicks} of rain and thunder) and lightning flashes around the avatar while they raise the sea
 * ({@code callTicks}). Then {@code spawnAhead} blocks in front of them a tsunami {@code height} high and {@code width}
 * wide rises out of the ground and rolls away from them for {@code durationTicks} ({@link TsunamiEntity}; decision
 * 115). The avatar is never hit by their own wave.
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
		if (!harmless()) storm(level(), c.i("stormTicks"));
		cue("water.oceans_wrath_call");
	}

	/** Rain and thunder over the whole world for a while. */
	private static void storm(ServerLevel level, int ticks) {
		WeatherData weather = level.getWeatherData();
		weather.setClearWeatherTime(0);
		weather.setRaining(true);
		weather.setThundering(true);
		weather.setRainTime(Math.max(weather.getRainTime(), ticks));
		weather.setThunderTime(Math.max(weather.getThunderTime(), ticks));
		weather.setDirty();
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		int call = c.i("callTicks");
		if (age < call) {
			// lightning flashes around while the sea gathers
			if (!harmless() && age % c.i("flashInterval") == 5) flash(level(), entity().position(), c.d("flashRadius"));
			return;
		}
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
		Cinematics.shake(level, at, c.d("shakeRadius"), 0.7f, c.i("durationTicks"));
		farFx(level, "water.tsunami_rise", at, dir, c.f("width"), 0, c.d("shakeRadius"));
		fired(true);
		startCooldown();
	}

	private static void flash(ServerLevel level, Vec3 around, double radius) {
		var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("lightning_bolt"));
		if (!(type.create(level, EntitySpawnReason.TRIGGERED) instanceof LightningBolt bolt)) return;
		double a = level.getRandom().nextDouble() * Math.PI * 2;
		double d = radius * (0.4 + level.getRandom().nextDouble() * 0.6);
		double x = around.x + Math.cos(a) * d, z = around.z + Math.sin(a) * d;
		bolt.snapTo(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)), z);
		bolt.setVisualOnly(true);
		level.addFreshEntity(bolt);
	}

	@Override
	protected void end(EndReason reason) {
		if (wave != null && !wave.isRemoved() && reason != EndReason.FINISHED) wave.discard();
	}
}
