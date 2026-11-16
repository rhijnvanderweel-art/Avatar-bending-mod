package com.avatarbending.client.sound;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

import com.avatarbending.sound.ModSounds;

/** Client-only sounds: UI, status and failure sounds, and looping sounds that follow an entity. */
public final class ClientSounds {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Map<String, Loop> LOOPS = new HashMap<>();

	private ClientSounds() {
	}

	/** Plays a UI/status sound for the local player only. */
	public static void ui(String id) {
		ui(id, 1f);
	}

	public static void ui(String id, float pitch) {
		Holder<SoundEvent> h = ModSounds.get(id);
		if (h == null) return;
		float p = pitch * (1f + (RANDOM.nextFloat() * 2f - 1f) * 0.04f);
		// the mod volume is applied to every avatarbending sound by AbstractSoundInstanceMixin
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(h.value(), p, 1f));
	}

	/** Plays a sound at a place, heard only by the local player (decision 129: the noises of Koh's lair round them). */
	public static void at(String id, double x, double y, double z, float volume, float pitch) {
		Holder<SoundEvent> h = ModSounds.get(id);
		Minecraft mc = Minecraft.getInstance();
		if (h == null || mc.level == null) return;
		mc.level.playLocalSound(x, y, z, h.value(), net.minecraft.sounds.SoundSource.HOSTILE, volume, pitch, false);
	}

	/**
	 * Starts (or keeps) a loop that follows an entity; key identifies it so it can be stopped. Callers call this every
	 * tick while the loop is wanted, so a loop the sound engine dropped (sound reload, new audio device) starts again.
	 */
	public static void loop(String key, Entity entity, String soundId, float volume, float pitch) {
		Loop existing = LOOPS.get(key);
		if (alive(existing)) return;
		if (existing != null) existing.end();
		Holder<SoundEvent> h = ModSounds.get(soundId);
		if (h == null) return;
		Loop loop = new Loop(h.value(), entity, volume, pitch);
		LOOPS.put(key, loop);
		Minecraft.getInstance().getSoundManager().play(loop);
	}

	public static void stopLoop(String key) {
		Loop loop = LOOPS.remove(key);
		if (loop != null) loop.end();
	}

	public static boolean hasLoop(String key) {
		return alive(LOOPS.get(key));
	}

	/** Playing for real: not stopped, its entity still there, and the sound engine still has it. */
	private static boolean alive(Loop l) {
		return l != null && !l.isStopped() && !l.ending && !l.entity.isRemoved() && Minecraft.getInstance().getSoundManager().isActive(l);
	}

	/** Once per client tick: forgets loops that ended (effect entities that are gone never call {@link #stopLoop}). */
	public static void tick() {
		LOOPS.values().removeIf(l -> {
			if (alive(l)) return false;
			l.end();
			return true;
		});
	}

	public static void stopAllLoops() {
		for (Loop l : LOOPS.values()) l.end();
		LOOPS.clear();
	}

	public static Iterable<String> loopKeys() {
		return Map.copyOf(LOOPS).keySet();
	}

	/** A looping sound positioned on an entity; stops by itself when the entity is gone. */
	static final class Loop extends AbstractTickableSoundInstance {
		private final Entity entity;
		private boolean ending;

		Loop(SoundEvent event, Entity entity, float volume, float pitch) {
			super(event, SoundSource.PLAYERS, RandomSource.create());
			this.entity = entity;
			this.looping = true;
			this.delay = 0;
			this.volume = volume;
			this.pitch = pitch;
			this.x = entity.getX();
			this.y = entity.getY();
			this.z = entity.getZ();
		}

		void end() {
			ending = true;
		}

		/** Keeps running (and so keeps its place) while the mod volume is at 0, and is heard as soon as it goes up. */
		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			if (ending || entity.isRemoved()) {
				stop();
				return;
			}
			x = entity.getX();
			y = entity.getY() + entity.getBbHeight() * 0.5;
			z = entity.getZ();
		}
	}
}
