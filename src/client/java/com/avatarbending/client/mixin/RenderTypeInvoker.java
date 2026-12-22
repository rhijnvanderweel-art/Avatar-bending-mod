package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Lets the looks make render types of their own (decision 139): the game keeps the one way to make them to itself. */
@Mixin(RenderType.class)
public interface RenderTypeInvoker {
	@Invoker("create")
	static RenderType avatarbending$create(String name, RenderSetup setup) {
		throw new AssertionError("replaced by the mixin");
	}
}
