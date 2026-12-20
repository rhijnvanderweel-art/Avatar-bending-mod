package com.avatarbending;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Which jar this is. The four editions are built from the same code (decision 138): each leaves out whole removable
 * extensions (their classes are not compiled, their files not packed, nothing of them registered), listed in
 * {@code tools/editions_modules.py} and written for the build by {@code tools/gen_editions.py}. The shared code never asks
 * which jar it is in; it reaches the extensions only through {@link com.avatarbending.extension.Extensions}. The one
 * thing left to know is the jar's name, which its {@code fabric.mod.json} carries.
 */
public final class Edition {
	private Edition() {
	}

	/** The jar's name, as players see it in the mod list ("Avatar Bending Classic Lite"). */
	public static String title() {
		return FabricLoader.getInstance().getModContainer(AvatarBending.MOD_ID).map(c -> c.getMetadata().getName()).orElse("Avatar Bending");
	}
}
