package com.avatarbending.client.earth;

import java.util.HashSet;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.render.WindModels;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;

/**
 * Seismic sense on the client (decision 115): spots the gesture (sneak tapped and then held again within
 * {@code passives.seismicSense.tapTicks}, held {@code holdTicks}) and tells the server while it is held; draws the
 * green ring sweeping out over the ground every {@code ringTicks} for this player only, and outlines the creatures the
 * server says can be felt in green, with their names. Crouch and the seismic menu key (the up arrow) open the choice
 * of whom to show.
 */
public final class SeismicClient {
	private static final Identifier RING = AvatarBending.id("textures/entity/sky/moon_halo.png");
	private static final Set<Integer> FELT = new HashSet<>();
	private static boolean wasDown, armed, active;
	private static long pressAt, releaseAt = -1000, lastPressLength = 1000, armedAt, activeSince;

	private SeismicClient() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("passives.seismicSense");
	}

	private static boolean canSense() {
		BenderData d = ClientState.data();
		return d != null && (d.element() == Element.EARTH || d.element() == Element.AVATAR);
	}

	/** The server's list of who can be felt. */
	public static void targets(int[] ids) {
		FELT.clear();
		for (int id : ids) FELT.add(id);
	}

	/** True if this entity is felt through the ground right now (outlined green, name shown). */
	public static boolean felt(Entity e) {
		return active && FELT.contains(e.getId());
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			FELT.clear();
			active = armed = wasDown = false;
			return;
		}
		while (Keys.SEISMIC_MENU.consumeClick()) {
			if (mc.player.isShiftKeyDown() && canSense() && mc.gui.screen() == null) mc.gui.setScreen(new SeismicScreen());
		}
		ConfigTree.Section c = cfg();
		long t = mc.level.getGameTime();
		boolean down = mc.options.keyShift.isDown() && mc.gui.screen() == null && canSense();
		if (down && !wasDown) {
			// the second tap: quick after a quick first one
			armed = t - releaseAt <= c.i("tapTicks") && lastPressLength <= c.i("tapTicks");
			armedAt = t;
			pressAt = t;
		}
		if (!down && wasDown) {
			releaseAt = t;
			lastPressLength = t - pressAt;
			armed = false;
			if (active) setActive(false);
		}
		if (down && armed && !active && t - armedAt >= c.i("holdTicks")) setActive(true);
		wasDown = down;
	}

	private static void setActive(boolean on) {
		active = on;
		if (on) {
			activeSince = Minecraft.getInstance().level.getGameTime();
			ClientSounds.ui("earth.seismic_sense");
		} else {
			FELT.clear();
		}
		ClientPlayNetworking.send(new Payloads.PlayerSetting("seismic", on ? "on" : "off"));
	}

	/** The green ring sweeping out from the player's feet, seen only by them (camera-relative pose). */
	public static void render(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		Minecraft mc = Minecraft.getInstance();
		if (!active || mc.player == null) return;
		ConfigTree.Section c = cfg();
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 feet = new Vec3(Mth.lerp(pt, mc.player.xo, mc.player.getX()), Mth.lerp(pt, mc.player.yo, mc.player.getY()) + 0.08,
				Mth.lerp(pt, mc.player.zo, mc.player.getZ())).subtract(cam);
		double period = Math.max(4, c.i("ringTicks"));
		double phase = ((now - activeSince) % period) / period;
		float radius = (float) (c.d("radius") * phase);
		float width = (float) c.d("ringWidth");
		float fade = (float) (1.0 - phase);
		int g = Math.round(255 * fade * 0.9f), r = Math.round(60 * fade), b = Math.round(90 * fade);
		int color = 0xFF000000 | r << 16 | g << 8 | b;
		collector.submitCustomGeometry(pose, RenderTypes.eyes(RING), (p, buffer) -> ring(p, buffer, feet, Math.max(0.2f, radius), width, color));
	}

	private static void ring(PoseStack.Pose p, VertexConsumer buffer, Vec3 c, float radius, float width, int color) {
		int segments = 96;
		float in = Math.max(0f, radius - width * 0.5f), out = radius + width * 0.5f;
		for (int k = 0; k < segments; k++) {
			double a0 = k * Math.PI * 2 / segments, a1 = (k + 1) * Math.PI * 2 / segments;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			// u runs across the band (dark edges, bright middle of the halo texture), v stays in its middle
			vertex(p, buffer, c.x + c0 * in, c.y, c.z + s0 * in, 0f, color);
			vertex(p, buffer, c.x + c1 * in, c.y, c.z + s1 * in, 0f, color);
			vertex(p, buffer, c.x + c1 * out, c.y, c.z + s1 * out, 1f, color);
			vertex(p, buffer, c.x + c0 * out, c.y, c.z + s0 * out, 1f, color);
		}
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, double x, double y, double z, float u, int color) {
		buffer.addVertex(p, (float) x, (float) y, (float) z).setColor(color).setUv(u, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
	}
}
