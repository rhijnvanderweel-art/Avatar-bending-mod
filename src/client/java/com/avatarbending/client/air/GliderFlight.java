package com.avatarbending.client.air;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import com.avatarbending.client.ClientState;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.net.Payloads;

/**
 * Flying the wind staff's glider, on the local client (decision 121). Right click is the glider's while you glide: a
 * quick click asks the server for a boost, holding it fills a meter (drawn under the crosshair) and letting go asks for
 * the charged boost; the server checks the glide and both cooldowns and moves you. A firework in either hand still
 * works the vanilla way. Then the feel: the view banks into turns and widens with speed, a charged boost kicks it wider
 * and shakes it. Opening the glider in first person switches to vanilla's third person behind you, and closing it
 * switches back, unless you picked another view in between (decision 122, replacing round 13's chase camera).
 */
public final class GliderFlight {
	private static boolean down;
	private static long downSince = -1;
	private static boolean chargeCued;
	private static float roll, rollO, fovAdd, fovAddO, kick, kickO;
	/** Whether gliding switched the view to third person (and so switches it back when the glide ends). */
	private static boolean autoThirdPerson, wasGliding;

	private GliderFlight() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("items.windStaff");
	}

	public static boolean gliding(LocalPlayer p) {
		return p != null && WindStaffItem.gliding(p);
	}

	private static boolean rocketInHand(LocalPlayer p) {
		return p.getMainHandItem().is(Items.FIREWORK_ROCKET) || p.getOffhandItem().is(Items.FIREWORK_ROCKET);
	}

	/** True while right click belongs to the glider (vanilla's item use is held back). */
	public static boolean blocksUse(Minecraft mc) {
		return gliding(mc.player) && !rocketInHand(mc.player);
	}

	/** A charged boost of the local player went off (its burst came back from the server): kick the view. */
	public static void kick(float strength) {
		kick = Math.max(kick, Mth.clamp(strength, 0f, 1.6f));
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null) Cinema.localShake(p.position(), cfg().f("boostShake") * strength, 14);
	}

	/** Once per client tick: the right button, the meter, and the view's bank and width easing. */
	public static void tick(Minecraft mc) {
		rollO = roll;
		fovAddO = fovAdd;
		kickO = kick;
		LocalPlayer p = mc.player;
		boolean g = gliding(p);
		ConfigTree.Section c = cfg();
		camera(mc, g);
		long now = mc.level == null ? 0 : mc.level.getGameTime();
		boolean use = g && mc.gui.screen() == null && !rocketInHand(p) && mc.options.keyUse.isDown();
		if (use && !down) {
			down = true;
			downSince = now;
			chargeCued = false;
		} else if (!use && down) {
			down = false;
			if (g) {
				int held = (int) (now - downSince);
				int tap = c.i("tapMaxTicks");
				float charge = held <= tap ? -1f : Math.min(1f, (held - tap) / (float) Math.max(1, c.i("chargeTicks")));
				ClientPlayNetworking.send(new Payloads.GlideBoost(charge));
			}
			downSince = -1;
		}
		if (down && !chargeCued && meter(0f) >= 0f) {
			chargeCued = true;
			ClientSounds.ui("item.glider_charge");
		}
		float targetRoll = 0f, targetFov = 0f;
		if (g) {
			// bank into turns, harder the sharper; widen with speed
			float turn = Mth.wrapDegrees(p.getYRot() - p.yRotO);
			float bank = c.f("bankDegrees");
			targetRoll = Mth.clamp(turn * 1.8f, -bank, bank);
			targetFov = (float) Math.min(c.f("fovMax"), p.getDeltaMovement().length() * c.f("fovPerSpeed"));
		}
		roll += (targetRoll - roll) * 0.14f;
		fovAdd += (targetFov - fovAdd) * 0.1f;
		kick *= 0.9f;
	}

	/** Into vanilla third person when the glide starts in first person, and back when it ends. */
	private static void camera(Minecraft mc, boolean g) {
		if (g && !wasGliding && BendingConfig.local().b("client.gliderThirdPerson") && mc.options.getCameraType().isFirstPerson()) {
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			autoThirdPerson = true;
		} else if (g && autoThirdPerson && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			autoThirdPerson = false; // the player picked another view themselves: leave it be
		} else if (!g && wasGliding && autoThirdPerson) {
			if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON);
			autoThirdPerson = false;
		}
		wasGliding = g;
	}

	/** 0..1 while the charged boost's meter fills (right button held past a tap, the boost ready), else -1. */
	public static float meter(float pt) {
		Minecraft mc = Minecraft.getInstance();
		if (!down || mc.level == null || ClientState.cooldownFraction(WindStaffItem.CHARGED_BOOST, pt) > 0f) return -1f;
		ConfigTree.Section c = cfg();
		float held = (mc.level.getGameTime() - downSince) + pt - c.i("tapMaxTicks");
		return held <= 0 ? -1f : Math.min(1f, held / Math.max(1, c.i("chargeTicks")));
	}

	/** The field of view while gliding: wider with speed, kicked wider by a charged boost. */
	public static float fov(float fov, float pt) {
		float add = Mth.lerp(pt, fovAddO, fovAdd) + Mth.lerp(pt, kickO, kick) * cfg().f("boostFovKick");
		return add > 0.01f ? fov + add : fov;
	}

	/** The view's bank into turns (after vanilla's own hurt tilt). */
	public static void applyView(PoseStack pose, float pt) {
		float r = Mth.lerp(pt, rollO, roll);
		if (Math.abs(r) > 0.01f) pose.rotateDegrees(Axis.ZP, r);
	}

	/** Under the crosshair while gliding: the charged boost's meter while it fills, and both boosts' cooldowns. */
	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!gliding(mc.player)) return;
		float pt = delta.getGameTimeDeltaPartialTick(false);
		int cx = g.guiWidth() / 2, y = g.guiHeight() / 2 + 14;
		float m = meter(pt);
		if (m >= 0f) {
			int w = 52;
			g.fill(cx - w / 2 - 1, y - 1, cx + w / 2 + 1, y + 4, 0xA0101820);
			int color = m >= 1f ? Ui.lerp(0xFFBFF4FF, Ui.WHITE, Ui.pulse(260)) : Ui.lerp(0xFF6FB8E8, 0xFFE8FBFF, m);
			g.fill(cx - w / 2, y, cx - w / 2 + Math.round(w * m), y + 3, color);
			y += 7;
		}
		// the two boosts recovering: a short bar each (tap left, charged right)
		float tap = ClientState.cooldownFraction(WindStaffItem.TAP_BOOST, pt);
		float charged = ClientState.cooldownFraction(WindStaffItem.CHARGED_BOOST, pt);
		if (tap > 0f) bar(g, cx - 24, y, 20, 1f - tap, 0xFFD8E8F0);
		if (charged > 0f) bar(g, cx + 4, y, 20, 1f - charged, 0xFF8FD0FF);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int w, float f, int color) {
		g.fill(x - 1, y - 1, x + w + 1, y + 2, 0x90101820);
		g.fill(x, y, x + Math.round(w * f), y + 1, color);
	}
}
