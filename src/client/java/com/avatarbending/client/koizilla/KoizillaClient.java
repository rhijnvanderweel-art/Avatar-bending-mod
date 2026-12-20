package com.avatarbending.client.koizilla;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
import com.avatarbending.entity.KoiWaterEntity;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.net.Payloads;

/**
 * The player's own side of the Koizilla form (decision 126): the Koizilla key asks the server to transform; when the
 * form begins the view switches to third person by itself (and back to what it was when the form ends; the player can
 * still switch to first person in between); and while the view is third person the camera stands far behind the
 * giant instead of four blocks behind the small figure in its chest.
 */
public final class KoizillaClient {
	/** The Koizilla key (B; decision 126), registered by {@link KoizillaClientExtension}. */
	private static KeyMapping key;
	private static int lastForm;
	private static CameraType before;
	/** The giant this player last rode (it melts after the form ends) and their water form, by entity id, or -1. */
	private static int lastBody = -1, waterId = -1;

	private KoizillaClient() {
	}

	/** Adds the Koizilla key to the controls (category "Avatar Bending"). */
	static void registerKey() {
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.koizilla", InputConstants.KEY_B, Keys.CATEGORY));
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
		while (key != null && key.consumeClick()) {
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
		// which giant and which water are this player's, for the camera of their transformations
		KoizillaEntity riding = KoizillaEntity.of(player);
		if (riding != null) {
			lastBody = riding.getId();
		} else if (lastBody >= 0 && (mc.level == null || !(mc.level.getEntity(lastBody) instanceof KoizillaEntity k) || k.isRemoved())) {
			lastBody = -1;
		}
		waterId = -1;
		if (form == 2 && riding == null && mc.level != null) {
			for (Entity e : mc.level.entitiesForRendering()) {
				if (e instanceof KoiWaterEntity w && w.player() == player && !w.isRemoved()) {
					waterId = w.getId();
					break;
				}
			}
		}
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

	/**
	 * Where the camera stands while this player's giant turns into water or back, or melts as the form ends (decision
	 * 129), or null. From the water form's own camera a body of water a hundred blocks tall is only water seen from inside
	 * (the CI's first pictures), and from the giant's own camera (aimed over its crest) the melting body and the swelling
	 * tower are below the view (the second): the camera frames what is changing, its middle in the view and far enough
	 * back for its height. It holds while the giant slumps into its pool and eases in to the water form's camera as the
	 * pool draws in ({@code cameraHoldTicks}, {@code formTicks}); turning back it eases out while the water swells and the
	 * giant forms in it, and in the last moments goes over to the giant's own camera, so nothing jumps when the giant
	 * stands. When the form ends it stays out there while the giant melts. {@code vanilla}: where the game put the camera.
	 */
	public static Vec3 transitionCamera(float pt, Vec3 look, Vec3 vanilla) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || Cinema.inCutscene()) return null;
		ConfigTree.Section c = BendingConfig.get().section("koizilla");
		ConfigTree.Section w = BendingConfig.get().section("abilities.koizilla.water_form");
		float full = c.f("height");
		// k: how far the camera stands out (0 the game's own); h: how tall what changes is; e: how far over to the giant's
		// own camera it has gone (the end of a regrow)
		float k, h, e = 0f;
		Vec3 foot;
		double yaw;
		Entity found = waterId >= 0 && form() == 2 ? mc.level.getEntity(waterId) : null;
		if (found instanceof KoiWaterEntity water && !water.isRemoved()) {
			float age = water.phaseAge(pt);
			if (water.phase() == KoiWaterEntity.FORMING) {
				float hold = w.f("cameraHoldTicks");
				k = 1f - smooth(Mth.clamp((age - hold) / Math.max(1f, w.f("formTicks") - hold), 0f, 1f));
				// the giant slumping (its old body melts over revertTicks) into the pool
				float m = smooth(Mth.clamp(age / Math.max(1f, c.f("revertTicks")), 0f, 1f));
				h = Math.max(w.f("poolHeight"), full * (1f - 0.93f * m));
			} else if (water.phase() == KoiWaterEntity.REGROW) {
				float t = Mth.clamp(age / Math.max(1f, w.f("regrowTicks")), 0f, 1f);
				k = smooth(Mth.clamp(t / 0.4f, 0f, 1f));
				// the same stages as KoiWaterRenderer: the tower swells, then the giant forms in it
				float a = smooth(Mth.clamp(t / 0.35f, 0f, 1f)), b = smooth(Mth.clamp((t - 0.35f) / 0.55f, 0f, 1f));
				h = Mth.lerp(b, Mth.lerp(a, 6f, w.f("poolHeight") * 1.6f), full);
				e = smooth(Mth.clamp((t - 0.85f) / 0.15f, 0f, 1f));
			} else {
				return null;
			}
			foot = water.feet(pt);
			yaw = Math.toRadians(Mth.rotLerp(pt, player.yRotO, player.getYRot()));
		} else {
			Entity old = lastBody >= 0 && KoizillaEntity.of(player) == null ? mc.level.getEntity(lastBody) : null;
			if (!(old instanceof KoizillaEntity body) || body.isRemoved() || !body.ending()) return null;
			float m = body.melt(pt);
			k = 1f - smooth(Mth.clamp((m - 0.55f) / 0.45f, 0f, 1f));
			h = Math.max(8f, full * (1f - 0.93f * smooth(m)));
			// the body stands on its seat: its foot is a full seat below it
			foot = new Vec3(Mth.lerp(pt, body.xo, body.getX()), Mth.lerp(pt, body.yo, body.getY()) - seat(c), Mth.lerp(pt, body.zo, body.getZ()));
			yaw = Math.toRadians(Mth.rotLerp(pt, body.yRotO, body.getYRot()));
		}
		if (k <= 0.001f) return null;
		// framing what changes: its middle, from far enough back for its height (never beyond the fog of a short view)
		double far = Math.min(c.d("cameraDistance"), Math.max(30.0, mc.options.getEffectiveRenderDistance() * 16 * 0.65));
		double distance = Mth.lerp(e, Mth.clamp(h * 1.1 + 20.0, 30.0, far), far);
		double height = Mth.lerp(e, h * 0.5 + 4.0, seat(c) + 0.72 + c.d("cameraHeight"));
		double off = KoizillaEntity.RIDER_Z * full / KoizillaEntity.MODEL_HEIGHT * e;
		Vec3 focus = new Vec3(foot.x - Math.sin(yaw) * off, foot.y + height, foot.z + Math.cos(yaw) * off);
		Vec3 want = focus.subtract(look.scale(distance));
		HitResult hit = mc.level.clip(new ClipContext(focus, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.MISS) want = focus.subtract(look.scale(Math.max(4.0, hit.getLocation().distanceTo(focus) - 1.0)));
		return vanilla.add(want.subtract(vanilla).scale(k));
	}

	/** How high the giant's seat is over its foot at its full height. */
	private static double seat(ConfigTree.Section c) {
		return Math.max(0.9, KoizillaEntity.CHEST * c.d("height") / KoizillaEntity.MODEL_HEIGHT);
	}

	private static float smooth(float t) {
		return t * t * (3f - 2f * t);
	}
}
