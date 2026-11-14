package com.avatarbending.client.koizilla;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.bender.BenderData;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.hud.Feedback;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.net.Payloads;

/**
 * The player's own side of the Koizilla form (decision 126): the Koizilla key asks the server to transform; when the
 * form begins the view switches to third person by itself (and back to what it was when the form ends; the player can
 * still switch to first person in between); and while the view is third person the camera stands far behind the
 * giant instead of four blocks behind the small figure in its chest.
 */
public final class KoizillaClient {
	private static int lastForm;
	private static CameraType before;

	private KoizillaClient() {
	}

	/** True if this player was granted the form. */
	public static boolean granted() {
		BenderData data = ClientState.data();
		return data != null && data.stat(Koizilla.GRANTED) > 0;
	}

	/** 0: an ordinary bender; 1: La is circling them; 2: they are the Koizilla. */
	public static int form() {
		return ClientState.publicState().visual(Koizilla.VISUAL);
	}

	public static boolean inForm() {
		return form() == 2;
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			lastForm = 0;
			before = null;
			return;
		}
		while (Keys.KOIZILLA.consumeClick()) {
			if (mc.gui.screen() != null || form() != 0) continue;
			if (!granted()) {
				Feedback.overlay(Component.translatable("message.avatarbending.koizilla.not_granted"));
				ClientSounds.ui("fail.generic");
				continue;
			}
			ClientPlayNetworking.send(new Payloads.PlayerSetting("koizilla", "transform"));
		}
		if (mc.level != null) com.avatarbending.client.render.KoizillaVisuals.tick(mc.level, mc.gameRenderer.mainCamera().position());
		int form = form();
		if (form == 2 && lastForm != 2) {
			// a giant is best seen from outside
			before = mc.options.getCameraType();
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		} else if (form != 2 && lastForm == 2 && before != null) {
			mc.options.setCameraType(before);
			before = null;
		}
		lastForm = form;
	}

	/**
	 * Where the third-person camera stands while this player is a Koizilla, or null (not a Koizilla, first person, a
	 * cutscene). {@code look}: the way the camera looks. It stands {@code cameraDistance} behind the giant's chest along
	 * that line and {@code cameraHeight} above it (less while the giant is still rising), in front of any ground in the way.
	 */
	public static Vec3 camera(float pt, Vec3 look) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.options.getCameraType().isFirstPerson() || Cinema.inCutscene()) return null;
		KoizillaEntity body = KoizillaEntity.of(player);
		if (body == null) return null;
		ConfigTree.Section c = BendingConfig.get().section("koizilla");
		float grow = body.grow(pt);
		// never beyond the fog of a short view distance (the giant would fade into it)
		double far = Math.min(c.d("cameraDistance"), Math.max(30.0, mc.options.getEffectiveRenderDistance() * 16 * 0.65));
		double distance = Mth.lerp(grow, 6.0, far), height = Mth.lerp(grow, 1.0, c.d("cameraHeight"));
		// round the body's resting seat, not the rider: the rider follows the pose (decision 127), and the view should not
		// lurch twenty blocks with every bow
		double yaw = Math.toRadians(Mth.rotLerp(pt, body.yRotO, body.getYRot())), off = KoizillaEntity.RIDER_Z * body.scale(pt);
		Vec3 focus = new Vec3(Mth.lerp(pt, body.xo, body.getX()) - Math.sin(yaw) * off, Mth.lerp(pt, body.yo, body.getY()) - 0.9 + player.getEyeHeight() + height,
				Mth.lerp(pt, body.zo, body.getZ()) + Math.cos(yaw) * off);
		Vec3 want = focus.subtract(look.scale(distance));
		HitResult hit = mc.level.clip(new ClipContext(focus, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS) return want;
		Vec3 at = hit.getLocation();
		double d = Math.max(4.0, at.distanceTo(focus) - 1.0);
		return focus.subtract(look.scale(d));
	}
}
