package com.avatarbending.entity;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import net.minecraft.world.entity.LivingEntity;
/**
 * A stand-in for the real entity with only what {@code KoizillaPoser} reads, for {@code tools/koizilla_frames}. The
 * constants are copied from the real class: keep them in step.
 */
public class KoizillaEntity extends LivingEntity {
	public static final float MODEL_HEIGHT = 3f, CHEST = 1.86f, PALM = 0.16f, RIDER_Z = 0.29f;
	public static final float HOLD_X = -0.24f, HOLD_Y = 1.72f, HOLD_Z = 0.95f;
	public static final float HOLD_HAND_X = 0.10f, HOLD_HAND_Y = 0.35f, HOLD_HAND_Z = 0.93f;
	public static final int IDLE = 0, PUNCH = 1, SMASH = 2, GRAB = 3, THROW = 4, RAISE = 5, PUSH = 6, DOMAIN = 7, SPIKES = 8;
	public static final int HOLD_NONE = 0, HOLD_LUMP = 1, HOLD_ENTITY = 2;
	public static final int RIGHT = 0, LEFT = 1, BOTH = 2;
	public double xo, zo, x, z;
	public float height = 100f;
	public int action = IDLE, arm = RIGHT, hold = HOLD_NONE, actionStart;
	public boolean swim;
	public final Vector3f target = new Vector3f();
	public LivingEntity rider = new LivingEntity();
	public int getId() { return 1; }
	public double getX() { return x; }
	public double getZ() { return z; }
	public boolean swimming() { return swim; }
	public float scale(float pt) { return height / MODEL_HEIGHT; }
	public double seat(float pt) { return Math.max(0.9, CHEST * scale(pt)); }
	public int action() { return action; }
	public int arm() { return arm; }
	public float actionAge(float pt) { return tickCount - actionStart + pt; }
	public Vector3fc target() { return target; }
	public int hold() { return hold; }
	public LivingEntity rider() { return rider; }
	/** Aims at a point in model space. */
	public void aimModel(float mx, float my, float mz) { float s = scale(1f); target.set(mx * s, (float) (my * s - seat(1f)), mz * s); }
}
