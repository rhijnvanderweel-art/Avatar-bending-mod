package com.avatarbending.client.extension;

import java.util.List;

import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.entity.BendingEffectEntity;

/**
 * The client half of a feature that only some jars hold (decision 138), the partner of
 * {@link com.avatarbending.extension.Extension}: a jar names its classes under the {@code avatarbending:client_extension}
 * entrypoint, and a jar without the feature holds neither the class nor anything it draws. {@link #init()} registers the
 * feature's renderers, effects, keys, HUD elements and packets; the other methods are the questions the shared client
 * code asks while it draws and reads input, and each answers the shared way by default.
 */
public interface ClientExtension {
	/** Registers what the feature adds to the client (once, while the client starts). */
	void init();

	/** Every client tick, after the shared systems. */
	default void tick(Minecraft mc) {
	}

	/**
	 * The local player's other form (decision 126): 0 none, 1 while it is taken or left, 2 while they are in it. In any
	 * form the mouse always bends and the item hotbar is gone.
	 */
	default int form() {
		return 0;
	}

	/** The moves a form puts on the ability bar while the player is in it (slots 1 and on), or an empty list. */
	default List<AbilityDef> formMoves() {
		return List.of();
	}

	/** True while one of the form's running moves takes the mouse wheel (sent to the server as scroll input). */
	default boolean wheelTaken() {
		return false;
	}

	/** Draws behind the ability bar while {@link #form()} is not 0 ({@code bottom}: the screen's lower edge). */
	default void formHud(GuiGraphicsExtractor g, int barX, int barY, int bottom) {
	}

	/** Draws the form's own bar where the stamina bar is otherwise; true when it did (the stamina bar is then left out). */
	default boolean staminaBar(GuiGraphicsExtractor g) {
		return false;
	}

	/** Where the third-person camera stands instead of vanilla's place, or null. */
	default Vec3 camera(float partialTick, Vec3 look) {
		return null;
	}

	/** Where the camera stands while the form changes, or null ({@code vanilla}: where it would be). */
	default Vec3 transitionCamera(float partialTick, Vec3 look, Vec3 vanilla) {
		return null;
	}

	/** Changes the fog's distances (called after vanilla set them). */
	default void fog(FogData fog) {
	}

	/** Changes the fog's colour. */
	default void fogColor(Vector4f color) {
	}

	/** Forgets the world-space effects of a level the player left. */
	default void clearVisuals() {
	}

	/** Draws the feature's world-space effects (with the shared transient effects, every frame). */
	default void renderVisuals(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
	}

	/** The client tick of one of the feature's effect entities; true when the entity was the feature's. */
	default boolean effectTick(BendingEffectEntity entity) {
		return false;
	}
}
