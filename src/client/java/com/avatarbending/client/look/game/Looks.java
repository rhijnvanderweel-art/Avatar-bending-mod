package com.avatarbending.client.look.game;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ground;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.render.ClashRenderer;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModAttachments;

/**
 * The looks of the basic bending moves in the game (decision 139). It ties the drawing itself (the classes beside
 * {@link Paint}, which know nothing of Minecraft) to what every client knows of the fight: a bender's public visual flags
 * ({@link WornLook}: a stream, a shield) and the animation they move in ({@link #moving}: the wind behind a hand), bending's
 * own entities ({@link EntityLook}: a fireball, a wave), and the short bursts the server sends ({@link #play}). Everything
 * is ticked once a client tick and drawn from one place, in world space, so it looks the same in first person, in third
 * person and to everyone else.
 */
public final class Looks {
	/** A look a bender wears while a visual flag of theirs is on. */
	public interface WornLook {
		void draw(Paint p, Worn w);

		/** Once a tick while it is there: motes and the like. */
		default void tick(Stage s, Worn w) {
		}
	}

	/** The look of one kind of entity; {@code (x, y, z)} is its place relative to the camera, {@code t} its age. */
	public interface EntityLook<T extends Entity> {
		void draw(Paint p, T e, float x, float y, float z, float t, float partial);

		default void tick(Stage s, T e) {
		}

		/** It has just gone, wherever it was: struck something, ran out, or its bender let go. */
		default void gone(Stage s, T e) {
		}
	}

	/** A registered {@link WornLook}: its flag, ticks to come and to go, and how far off it is drawn. */
	record Kind(String id, WornLook look, int in, int out, double far) {
	}

	private static final Map<String, Kind> KINDS = new HashMap<>();
	/** The looks that go with an animation; a kind's id is what the animation's id starts with. */
	private static final List<Kind> MOVING = new ArrayList<>();
	private static final Map<EntityType<?>, EntityLook<?>> ENTITIES = new IdentityHashMap<>();
	private static final LevelGround GROUND = new LevelGround();
	private static final Stage STAGE = new Stage(GROUND);
	private static final Paint CLEAR = new Paint(), VEILED = new Paint(), HELD = new Paint();
	private static final List<Worn> WORN = new ArrayList<>();
	/** The entities with a look that were near on the last tick. */
	private static final List<Entity> SEEN = new ArrayList<>();
	private static WeakReference<ClientLevel> last = new WeakReference<>(null);

	private Looks() {
	}

	/** Every element's looks. */
	public static void register() {
		FireLooks.register();
		WaterLooks.register();
		AirLooks.register();
		EarthLooks.register();
	}

	/** Gives a visual flag its look: {@code in} and {@code out} are the ticks it takes to come and to go. */
	static void worn(String visual, int in, int out, WornLook look) {
		worn(visual, in, out, 0, look);
	}

	/** The same, drawn up to {@code far} blocks away (when that is further than the setting). */
	static void worn(String visual, int in, int out, double far, WornLook look) {
		KINDS.put(visual, new Kind(visual, look, Math.max(1, in), Math.max(1, out), far));
	}

	/** Gives a look to whoever plays an animation whose id starts with {@code animations}; its flag's value is always 1. */
	static void moving(String animations, int in, int out, WornLook look) {
		MOVING.add(new Kind(animations, look, Math.max(1, in), Math.max(1, out), 0));
	}

	/** Gives an entity type its look (its renderer then draws nothing itself). */
	static <T extends Entity> void entity(EntityType<T> type, EntityLook<T> look) {
		ENTITIES.put(type, look);
	}

	/** Whoever wears {@code visual} nearest to a place, within {@code within} blocks: a burst from the server names nobody. */
	static Worn near(String visual, double x, double y, double z, double within) {
		Worn best = null;
		double least = within * within;
		for (Worn w : WORN) {
			if (!w.on || !w.kind.id().equals(visual)) continue;
			double d = w.entity.distanceToSqr(x, y, z);
			if (d < least) {
				least = d;
				best = w;
			}
		}
		return best;
	}

	/** What an entity wears of a flag's look right now; null when nothing. */
	static Worn wearing(int entity, String visual) {
		for (Worn w : WORN) {
			if (w.on && w.entity.getId() == entity && w.kind.id().equals(visual)) return w;
		}
		return null;
	}

	/** Everyone wearing something right now. */
	static List<Worn> all() {
		return WORN;
	}

	/** Plays a look at a place in the world. */
	public static void play(Act act, double x, double y, double z) {
		act.at(x, y, z);
		STAGE.play(act);
	}

	public static Stage stage() {
		return STAGE;
	}

	public static Ground ground() {
		return GROUND;
	}

	static Ink fire(boolean blue) {
		return blue ? Ink.BLUE_FIRE : Ink.FIRE;
	}

	private static double far() {
		return BendingConfig.local().d("client.fxCullDistance");
	}

	private static void clear() {
		WORN.clear();
		SEEN.clear();
		STAGE.clear();
		Hands.clear();
	}

	// ------------------------------------------------------------------ once a tick

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (last.get() != level) {
			last = new WeakReference<>(level);
			clear();
		}
		if (level == null || mc.isPaused()) return;
		GROUND.tick(mc, level);
		STAGE.motes.share = STAGE.rubble.share = Math.min(1f, FxPlayer.quality());
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		double far = far();
		for (Entity e : SEEN) {
			if (e.isRemoved()) gone(ENTITIES.get(e.getType()), e);
		}
		SEEN.clear();
		for (Worn w : WORN) w.on = false;
		for (Entity e : level.entitiesForRendering()) {
			EntityLook<?> look = ENTITIES.get(e.getType());
			double d = e.distanceToSqr(cam);
			if (look != null) {
				if (d < far * far) {
					tick(look, e);
					SEEN.add(e);
				}
				continue;
			}
			if (!(e instanceof LivingEntity living) || e.isSpectator()) continue;
			if (d < far * far) {
				for (Kind kind : MOVING) {
					if (PoseLayer.playing(living, kind.id, 1f) != null) worn(living, kind).set(1, false);
				}
			}
			PublicBenderState pub = living.getAttached(ModAttachments.PUBLIC);
			if (pub == null || pub.visuals().isEmpty()) continue;
			for (Map.Entry<String, Integer> flag : pub.visuals().entrySet()) {
				Kind kind = KINDS.get(flag.getKey());
				if (kind == null || flag.getValue() == 0) continue;
				double reach = Math.max(far, kind.far);
				if (d < reach * reach) worn(living, kind).set(flag.getValue(), pub.blueFire());
			}
		}
		for (int i = WORN.size() - 1; i >= 0; i--) {
			Worn w = WORN.get(i);
			if (!w.step()) {
				WORN.remove(i);
				continue;
			}
			w.frame(1f, cam, first(mc, w.entity));
			w.kind.look().tick(STAGE, w);
		}
		STAGE.tick();
	}

	@SuppressWarnings("unchecked")
	private static <T extends Entity> void tick(EntityLook<T> look, Entity e) {
		look.tick(STAGE, (T) e);
	}

	@SuppressWarnings("unchecked")
	private static <T extends Entity> void gone(EntityLook<T> look, Entity e) {
		look.gone(STAGE, (T) e);
	}

	private static Worn worn(LivingEntity e, Kind kind) {
		for (Worn w : WORN) {
			if (w.entity == e && w.kind == kind) return w;
		}
		Worn w = new Worn(e, kind);
		WORN.add(w);
		return w;
	}

	/** True when {@code e} is seen through its own eyes. */
	private static boolean first(Minecraft mc, Entity e) {
		return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
	}

	static boolean eyes(Entity e) {
		return first(Minecraft.getInstance(), e);
	}

	// ------------------------------------------------------------------ every frame

	/** Draws everything; {@code pose} is the camera's. Called once a frame, after the bodies. */
	public static void draw(PoseStack pose, SubmitNodeCollector collector, ClientLevel level, float partial, Vec3 cam) {
		Minecraft mc = Minecraft.getInstance();
		LookRenderer.frame();
		if (last.get() != level) clear();
		float time = time(level, partial);
		CLEAR.begin(0f, 0f, 0f, time, 1f);
		VEILED.begin(0f, 0f, 0f, time, 1f);
		LookRenderer.warmUp(CLEAR);
		for (Worn w : WORN) {
			if (w.entity.isRemoved()) continue;
			w.frame(partial, cam, first(mc, w.entity));
			if (w.grow <= 0f) continue;
			double x = cam.x + w.eye.x, y = cam.y + w.eye.y, z = cam.z + w.eye.z;
			Paint p = !w.self && GROUND.veiled(x, y, z) ? VEILED : CLEAR;
			p.light = GROUND.light(x, y, z);
			w.kind.look().draw(p, w);
		}
		double far = Math.max(96, far());
		for (Entity e : level.entitiesForRendering()) {
			EntityLook<?> look = ENTITIES.get(e.getType());
			if (look != null && e.distanceToSqr(cam) < far * far) draw(look, e, partial, cam);
		}
		ClashRenderer.draw(CLEAR, level, partial, cam);
		STAGE.draw(CLEAR, VEILED, partial, cam.x, cam.y, cam.z);
		LookRenderer.submit(VEILED, pose, collector, true);
		LookRenderer.submit(CLEAR, pose, collector, false);
		Hands.frame();
	}

	@SuppressWarnings("unchecked")
	private static <T extends Entity> void draw(EntityLook<T> look, Entity e, float partial, Vec3 cam) {
		Vec3 at = e.getPosition(partial);
		double y = at.y + e.getBbHeight() * 0.5;
		Paint p = GROUND.veiled(at.x, y, at.z) ? VEILED : CLEAR;
		// what is still half in the ground is lit like the air over it
		p.light = Math.max(GROUND.light(at.x, y, at.z), GROUND.light(at.x, y + 1, at.z));
		look.draw(p, (T) e, (float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z), Math.max(0f, e.tickCount - 1 + partial), partial);
	}

	/** The clock of every look, in ticks; the shaders count the same way. */
	private static float time(ClientLevel level, float partial) {
		return level.getGameTime() % 24000L + partial;
	}

	/** Moves a body's picture to where the looks have it (the rider of a Rising Pillar); asked for every body, every frame. */
	public static void place(LivingEntity e, LivingEntityRenderState state, float partial) {
		EarthLooks.carry(e, state, partial);
	}

	// ------------------------------------------------------------------ what is held

	/** The drawing of something held or worn on a body, in that body part's own space. */
	public interface Held {
		void draw(Paint p);
	}

	/**
	 * Draws something in the space {@code pose} stands for right now: a dagger in a fist, armour on an arm. Works in the
	 * world, on the first-person arms and in the inventory's picture of the player alike.
	 */
	public static void held(PoseStack pose, SubmitNodeCollector collector, Held look) {
		Matrix4f at = pose.last().pose();
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		held(pose, collector, GROUND.light(cam.x + at.m30(), cam.y + at.m31(), cam.z + at.m32()), look);
	}

	/** The same for what is lit like the body it is on: {@code light} is the light the game drew that body with. */
	static void held(PoseStack pose, SubmitNodeCollector collector, int light, Held look) {
		held(pose, collector, GROUND.light(light), look);
	}

	private static void held(PoseStack pose, SubmitNodeCollector collector, float light, Held look) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) return;
		Matrix4f at = new Matrix4f(pose.last().pose());
		HELD.begin(0f, 0f, 0f, time(level, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)), light);
		HELD.held = true;
		Paint.Move move = HELD.move(at);
		look.draw(HELD);
		move.back();
		LookRenderer.submit(HELD, pose, collector, false);
	}
}
