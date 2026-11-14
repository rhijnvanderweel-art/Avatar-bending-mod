package net.minecraft.world.entity;
/** A stand-in with the fields the poser reads from a rider (tools/koizilla_frames). */
public class LivingEntity {
	public float yRotO, xRotO, yRot, xRot;
	public int hurtTime, tickCount;
	public float getYRot() { return yRot; }
	public float getXRot() { return xRot; }
}
