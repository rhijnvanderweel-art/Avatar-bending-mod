package com.avatarbending.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.hud.FightingHud;
import com.avatarbending.client.hud.StaminaHud;
import com.avatarbending.client.input.FightingInput;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.net.ClientNetworking;

public class AvatarBendingClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Keys.register();
		ClientNetworking.register();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			FightingInput.tick(mc);
			PoseLayer.tick();
			BendingConfig.saveIfDirty();
		});
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, delta) -> {
			if (FightingHud.active()) FightingHud.extract(graphics, delta);
			else original.extractRenderState(graphics, delta);
		});
		// the stamina bar takes the experience bar's place while fighting (also in creative, where there is no XP bar)
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, AvatarBending.id("stamina"), StaminaHud::extract);
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, original -> (graphics, delta) -> {
			if (!FightingHud.active()) original.extractRenderState(graphics, delta);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, original -> (graphics, delta) -> {
			if (!FightingHud.active()) original.extractRenderState(graphics, delta);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> BendingConfig.saveNow());
		AvatarBending.LOGGER.info("Avatar Bending client initialized");
	}
}
