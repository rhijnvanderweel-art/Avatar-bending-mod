package com.avatarbending.sound;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.world.Scheduler;

/**
 * Server-side sound playback. Every layer is a normal positional vanilla sound packet, so every player near the
 * bender hears it (players, NPC benders, any entity). Cues come from data/avatarbending/sound_cue.
 */
public final class BendingSounds {
	private static final Map<String, SoundCue> CUES = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private BendingSounds() {
	}

	public static void setCues(Map<String, SoundCue> cues) {
		CUES.clear();
		CUES.putAll(cues);
	}

	public static Map<String, SoundCue> cues() {
		return CUES;
	}

	/** Plays a cue (or, if there is no cue with that id, the sound event of that id) at an entity. */
	public static void play(Entity at, String id) {
		play(at, id, 1f);
	}

	public static void play(Entity at, String id, float volumeScale) {
		if (!(at.level() instanceof ServerLevel level)) return;
		SoundSource source = at instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE;
		playAt(level, at.position().add(0, at.getBbHeight() * 0.6, 0), id, source, volumeScale);
	}

	/** Plays a cue at a position (effect entities, impacts), in the players category. */
	public static void play(ServerLevel level, Vec3 pos, String id, float volumeScale) {
		playAt(level, pos, id, SoundSource.PLAYERS, volumeScale);
	}

	public static void playAt(ServerLevel level, Vec3 pos, String id, SoundSource source, float volumeScale) {
		SoundCue cue = CUES.get(id);
		if (cue == null) {
			Holder<SoundEvent> event = ModSounds.get(id);
			if (event != null) emit(level, pos, event, source, volumeScale, 1f, 0.05f);
			return;
		}
		for (SoundCue.Layer layer : cue.layers()) {
			Holder<SoundEvent> event = ModSounds.get(layer.sound());
			if (event == null) continue;
			Runnable r = () -> emit(level, pos, event, source, layer.volume() * volumeScale, layer.pitch(), layer.pitchJitter());
			Scheduler.later(layer.delay(), r);
		}
	}

	private static void emit(ServerLevel level, Vec3 pos, Holder<SoundEvent> event, SoundSource source, float volume,
			float pitch, float jitter) {
		float p = pitch * (1f + (RANDOM.nextFloat() * 2f - 1f) * jitter);
		level.playSound(null, pos.x, pos.y, pos.z, event, source, volume, p);
	}

	public static void burnOutStart(Entity entity) {
		play(entity, "status.burnout_start");
	}

	public static void burnOutEnd(Entity entity) {
		play(entity, "status.burnout_end");
	}
}
