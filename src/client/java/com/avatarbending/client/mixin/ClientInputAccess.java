package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;

/** Lets Deep Freeze and Puppet Master replace the movement the keyboard produced. */
@Mixin(ClientInput.class)
public interface ClientInputAccess {
	@Accessor("moveVector")
	void avatarbending$setMoveVector(Vec2 moveVector);
}
