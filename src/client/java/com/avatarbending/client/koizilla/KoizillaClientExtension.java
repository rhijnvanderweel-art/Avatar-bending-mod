package com.avatarbending.client.koizilla;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.koizilla.KoiDomain;
import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.ability.koizilla.KoizillaEntities;
import com.avatarbending.ability.koizilla.KoizillaMoves;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.extension.ClientExtension;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.fx.KoizillaClientFx;
import com.avatarbending.client.render.KoiChunkRenderer;
import com.avatarbending.client.render.KoiWaterRenderer;
import com.avatarbending.client.render.KoizillaRegenVisuals;
import com.avatarbending.client.render.KoizillaRenderer;
import com.avatarbending.client.render.KoizillaVisuals;
import com.avatarbending.client.render.WhirlpoolRenderer;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.KoiChunk;
import com.avatarbending.entity.KoiWaterEntity;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.entity.WhirlpoolEntity;

/**
 * The Koizilla's client half (decisions 126 to 129; an extension since decision 138): its key, its renderers (the pieces
 * that take its hits are never drawn), its effects and cutscenes, the domain packet, the waves round the ability bar and
 * the spirit bar, its far camera, the mouse wheel of its water form and its own moves on the bar.
 */
public final class KoizillaClientExtension implements ClientExtension {
	@Override
	public void init() {
		KoizillaClient.registerKey();
		EntityRendererRegistry.register(KoizillaEntities.KOIZILLA, KoizillaRenderer::new);
		EntityRendererRegistry.register(KoizillaEntities.KOI_CHUNK, KoiChunkRenderer::new);
		EntityRendererRegistry.register(KoizillaEntities.KOI_BODY, NoopRenderer::new);
		EntityRendererRegistry.register(KoizillaEntities.KOI_WATER, KoiWaterRenderer::new);
		EntityRendererRegistry.register(KoizillaEntities.WHIRLPOOL, WhirlpoolRenderer::new);
		ClientPlayNetworking.registerGlobalReceiver(KoiDomain.TYPE, (p, ctx) -> KoizillaVisuals.onDomain(p));
		KoizillaClientFx.register();
		// a giant's effects are meant to be seen from far off, and its own player's camera stands far from it
		FxPlayer.far("koizilla.");
		Cinema.scene("koizilla_transform");
		Cinema.scene("koizilla_domain");
	}

	@Override
	public void tick(Minecraft mc) {
		KoizillaClient.tick(mc);
	}

	@Override
	public int form() {
		return KoizillaClient.form();
	}

	@Override
	public List<AbilityDef> formMoves() {
		return KoizillaMoves.ALL;
	}

	/** The water form (decision 128): the wheel makes the water bigger (away from you) or smaller. */
	@Override
	public boolean wheelTaken() {
		return KoizillaClient.form() != 0 && ClientState.publicState().visual(Koizilla.WATER) == 1;
	}

	@Override
	public void formHud(GuiGraphicsExtractor g, int barX, int barY, int bottom) {
		KoizillaHud.waves(g, barX, barY, KoizillaClient.inForm(), bottom);
	}

	@Override
	public boolean staminaBar(GuiGraphicsExtractor g) {
		if (!KoizillaClient.inForm()) return false;
		KoizillaHud.spiritBar(g);
		return true;
	}

	@Override
	public Vec3 camera(float partialTick, Vec3 look) {
		return KoizillaClient.camera(partialTick, look);
	}

	@Override
	public Vec3 transitionCamera(float partialTick, Vec3 look, Vec3 vanilla) {
		return KoizillaClient.transitionCamera(partialTick, look, vanilla);
	}

	@Override
	public void clearVisuals() {
		KoizillaVisuals.clear();
		KoizillaRenderer.clear();
		KoiWaterRenderer.clear();
		KoizillaRegenVisuals.clear();
	}

	@Override
	public void renderVisuals(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		KoizillaVisuals.render(pose, collector, now, cam, level);
	}

	@Override
	public boolean effectTick(BendingEffectEntity entity) {
		if (!(entity instanceof KoizillaEntity || entity instanceof KoiChunk || entity instanceof KoiWaterEntity
				|| entity instanceof WhirlpoolEntity)) {
			return false;
		}
		KoizillaClientFx.effectTick(entity);
		return true;
	}
}
