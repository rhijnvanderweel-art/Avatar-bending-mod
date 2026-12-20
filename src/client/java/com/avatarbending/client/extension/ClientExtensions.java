package com.avatarbending.client.extension;

import java.util.List;

import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.entity.BendingEffectEntity;

/**
 * The client extensions this jar holds (decision 138), loaded from its {@code avatarbending:client_extension}
 * entrypoints, and the questions the shared client code asks them, in the order the jar lists them. A jar without
 * extensions answers every question the shared way.
 */
public final class ClientExtensions {
	/** The custom entrypoint naming the client extensions' classes. */
	public static final String ENTRYPOINT = "avatarbending:client_extension";

	private static List<ClientExtension> all = List.of();

	private ClientExtensions() {
	}

	/** Loads the jar's client extensions and lets each register what it adds (once, while the client starts). */
	public static void init() {
		all = List.copyOf(FabricLoader.getInstance().getEntrypoints(ENTRYPOINT, ClientExtension.class));
		for (ClientExtension e : all) e.init();
		AvatarBending.LOGGER.info("{} client extension(s) loaded", all.size());
	}

	public static void tick(Minecraft mc) {
		for (ClientExtension e : all) e.tick(mc);
	}

	/** The local player's other form, 0 when they have none (see {@link ClientExtension#form()}). */
	public static int form() {
		int form = 0;
		for (ClientExtension e : all) form = Math.max(form, e.form());
		return form;
	}

	/** The moves of the form the player is in, or an empty list. */
	public static List<AbilityDef> formMoves() {
		for (ClientExtension e : all) {
			if (e.form() != 0) {
				List<AbilityDef> moves = e.formMoves();
				if (!moves.isEmpty()) return moves;
			}
		}
		return List.of();
	}

	public static boolean wheelTaken() {
		for (ClientExtension e : all) {
			if (e.wheelTaken()) return true;
		}
		return false;
	}

	public static void formHud(GuiGraphicsExtractor g, int barX, int barY, int bottom) {
		for (ClientExtension e : all) {
			if (e.form() != 0) e.formHud(g, barX, barY, bottom);
		}
	}

	public static boolean staminaBar(GuiGraphicsExtractor g) {
		for (ClientExtension e : all) {
			if (e.staminaBar(g)) return true;
		}
		return false;
	}

	public static Vec3 camera(float partialTick, Vec3 look) {
		for (ClientExtension e : all) {
			Vec3 at = e.camera(partialTick, look);
			if (at != null) return at;
		}
		return null;
	}

	public static Vec3 transitionCamera(float partialTick, Vec3 look, Vec3 vanilla) {
		for (ClientExtension e : all) {
			Vec3 at = e.transitionCamera(partialTick, look, vanilla);
			if (at != null) return at;
		}
		return null;
	}

	public static void fog(FogData fog) {
		for (ClientExtension e : all) e.fog(fog);
	}

	public static void fogColor(Vector4f color) {
		for (ClientExtension e : all) e.fogColor(color);
	}

	public static void clearVisuals() {
		for (ClientExtension e : all) e.clearVisuals();
	}

	public static void renderVisuals(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		for (ClientExtension e : all) e.renderVisuals(pose, collector, now, cam, level);
	}

	public static boolean effectTick(BendingEffectEntity entity) {
		for (ClientExtension e : all) {
			if (e.effectTick(entity)) return true;
		}
		return false;
	}
}
