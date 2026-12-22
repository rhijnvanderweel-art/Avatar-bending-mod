package com.avatarbending.client.look.game;

import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.look.Rand;

/**
 * One look a bender wears as long as a visual flag of theirs is on (decision 139): a stream from the fists, a shield, a
 * ball of wind. It grows in when the flag comes, and shrinks away after it goes. Before it is drawn, {@link #frame} works
 * out where the bender is this frame; everything is relative to the camera.
 */
public final class Worn {
	public final LivingEntity entity;
	final Looks.Kind kind;
	public final int seed;
	/** The flag's value (the last one, while it goes out), ticks worn, and whether the bender's fire is blue. */
	public int value, age;
	public boolean blue;
	/** Whatever the look keeps from tick to tick. */
	public Object memory;
	/** The flag is on right now. */
	public boolean on;
	private float grown, before;

	/** Seen through its bender's own eyes. */
	public boolean self;
	/** 0 not there .. 1 fully there; its age in ticks with the part of a tick. */
	public float grow, t;
	/** The eye, the unit look, the feet, the two fists and the two shoulders. */
	public final Vector3f eye = new Vector3f(), dir = new Vector3f(), feet = new Vector3f(), right = new Vector3f(), left = new Vector3f(), rightShoulder = new Vector3f(),
			leftShoulder = new Vector3f();
	/** The body's yaw in degrees (in first person the view's), and the bender's height. */
	public float yaw, height;
	/** The part of a tick this frame is at, and where the camera is. */
	public float partial;
	public Vec3 cam = Vec3.ZERO;

	Worn(LivingEntity entity, Looks.Kind kind) {
		this.entity = entity;
		this.kind = kind;
		this.seed = Rand.i(entity.getId(), kind.id().hashCode()) & 0x7FFF;
	}

	/** It is the look of this flag. */
	boolean is(String visual) {
		return kind.id().equals(visual);
	}

	void set(int value, boolean blue) {
		on = true;
		this.value = value;
		this.blue = blue;
	}

	/** A tick on; false once it is gone. */
	boolean step() {
		age++;
		before = grown;
		grown = Rand.clamp01(grown + (on ? 1f / kind.in() : -1f / kind.out()));
		return !entity.isRemoved() && (on || grown > 0f);
	}

	/** Works out this frame's places. */
	void frame(float partial, Vec3 cam, boolean self) {
		this.self = self;
		this.partial = partial;
		this.cam = cam;
		grow = Mth.lerp(partial, before, grown);
		t = age + partial;
		Vec3 e = entity.getEyePosition(partial), d = entity.getViewVector(partial), f = entity.getPosition(partial);
		eye.set((float) (e.x - cam.x), (float) (e.y - cam.y), (float) (e.z - cam.z));
		dir.set((float) d.x, (float) d.y, (float) d.z);
		feet.set((float) (f.x - cam.x), (float) (f.y - cam.y), (float) (f.z - cam.z));
		yaw = self ? entity.getViewYRot(partial) : Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
		height = entity.getBbHeight();
		Hands.fist(entity, true, self, cam, eye, dir, partial, right);
		Hands.fist(entity, false, self, cam, eye, dir, partial, left);
		Hands.shoulder(entity, true, self, cam, eye, dir, partial, rightShoulder);
		Hands.shoulder(entity, false, self, cam, eye, dir, partial, leftShoulder);
	}

	/** A place in the world as the looks want it: relative to the camera. */
	public Vector3f at(Vec3 world, Vector3f out) {
		return out.set((float) (world.x - cam.x), (float) (world.y - cam.y), (float) (world.z - cam.z));
	}

	/** Ticks since a moment of the level's clock, this frame. */
	public float since(long gameTime) {
		return entity.level().getGameTime() - gameTime + partial;
	}
}
