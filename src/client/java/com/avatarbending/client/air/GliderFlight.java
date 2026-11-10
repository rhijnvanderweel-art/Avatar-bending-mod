package com.avatarbending.client.air;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
 * and shakes it, and in third person the camera is a chase camera, trailing behind on a soft spring that pulls back the
 * faster you fly and swings round after you when you turn.
 */
public final class GliderFlight {
	/** The cinematic third-person camera this frame: where it is and where it looks. */
	public record Chase(Vec3 pos, float yaw, float pitch) {
	}

	private static boolean down;
	private static long downSince = -1;
	private static boolean chargeCued;
	private static float roll, rollO, fovAdd, fovAddO, kick, kickO;
	private static boolean camActive;
	private static float camYaw, camPitch, camDist;
	private static long lastFrame;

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

	/** Third person behind the glider: the chase camera, or null to leave vanilla's. */
	public static Chase chase(float pt) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (!gliding(p) || mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK || mc.level == null) {
			camActive = false;
			return null;
		}
		ConfigTree.Section c = cfg();
		long t = System.nanoTime();
		float dt = camActive ? Math.min(0.1f, (t - lastFrame) / 1e9f) : 0f;
		lastFrame = t;
		float yaw = p.getViewYRot(pt), pitch = p.getViewXRot(pt);
		Vec3 eye = p.getEyePosition(pt);
		double speed = p.getDeltaMovement().length();
		float want = (float) Math.min(c.d("cameraMaxDistance"), c.d("cameraDistance") + speed * c.d("cameraDistancePerSpeed"))
				+ Mth.lerp(pt, kickO, kick) * 2f;
		if (!camActive) {
			camYaw = yaw;
			camPitch = pitch;
			camDist = want;
			camActive = true;
		}
		// the camera swings round after the flyer on a soft spring, and eases in and out with speed
		float lag = c.f("cameraLag");
		float a = lag <= 0 ? 1f : 1f - (float) Math.exp(-dt / lag);
		camYaw += Mth.wrapDegrees(yaw - camYaw) * a;
		camPitch += (pitch - camPitch) * a;
		camDist += (want - camDist) * (1f - (float) Math.exp(-dt * 2.5f));
		Vec3 back = look(camYaw, camPitch);
		Vec3 wanted = eye.subtract(back.scale(camDist)).add(0, 0.5 + camDist * 0.06, 0);
		// never through a wall: stop short of it
		HitResult hit = mc.level.clip(new ClipContext(eye, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		Vec3 pos = hit.getType() == HitResult.Type.MISS ? wanted : hit.getLocation().add(back.scale(0.35));
		// look at a point a little ahead of the flyer, so the flight fills the frame
		Vec3 aim = eye.add(look(yaw, pitch).scale(3.0)).subtract(pos);
		double len = Math.max(1e-4, aim.length());
		return new Chase(pos, (float) Math.toDegrees(Math.atan2(-aim.x, aim.z)), (float) Math.toDegrees(-Math.asin(aim.y / len)));
	}

	private static Vec3 look(float yaw, float pitch) {
		double y = Math.toRadians(yaw), x = Math.toRadians(pitch);
		return new Vec3(-Math.sin(y) * Math.cos(x), -Math.sin(x), Math.cos(y) * Math.cos(x));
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
