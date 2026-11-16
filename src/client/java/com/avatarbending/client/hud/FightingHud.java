package com.avatarbending.client.hud;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.KeyBindings;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.input.FightingInput;
import com.avatarbending.client.input.Keys;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Fighting-mode HUD (layout idea from reference img. 1, original art): 7 ability slots where the hotbar normally is,
 * the element medallion to their left, the 2-slot sub-element hotbar to their right, and the normal hotbar drawn
 * vertically on the left edge of the screen. The stamina bar is {@link StaminaHud}.
 */
public final class FightingHud {
	public static final int BAR_W = 142;
	public static final int BAR_H = 22;
	public static final int CELL = 20;
	private static final Map<String, String> KEY_LABELS = new HashMap<>();

	private static final Identifier VANILLA_HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
	private static final Identifier VANILLA_SELECTION = Identifier.withDefaultNamespace("hud/hotbar_selection");
	private static final Identifier VANILLA_OFFHAND = Identifier.withDefaultNamespace("hud/hotbar_offhand_left");

	private FightingHud() {
	}

	public static boolean active() {
		Minecraft mc = Minecraft.getInstance();
		return ClientState.fighting && mc.player != null && !mc.player.isSpectator() && ClientState.data() != null;
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		BenderData data = ClientState.data();
		if (player == null || data == null) return;
		float pt = delta.getGameTimeDeltaPartialTick(false);
		Font font = mc.font;
		int w = g.guiWidth();
		int h = g.guiHeight();
		int accent = Ui.accent(data);
		ConfigTree cfg = BendingConfig.local();
		PublicBenderState pub = ClientState.publicState();
		boolean keys = FightingInput.keysScheme();

		int x0 = w / 2 - BAR_W / 2;
		int y0 = h - BAR_H;
		int koi = com.avatarbending.client.koizilla.KoizillaClient.form();
		if (koi != 0) {
			// decisions 126, 128, 129: water laps round the bar while the player is the Koizilla (and while they become it);
			// round 21: no longer for everyone who merely could become it (the owner saw them stay after the form ended)
			koiWaves(g, x0, y0, koi == 2, h);
		}
		Ui.sprite(g, Sprites.ABILITY_BAR, x0, y0, BAR_W, BAR_H);
		for (int i = 0; i < BenderData.SLOTS; i++) {
			int cx = x0 + 1 + i * CELL;
			AbilityDef[] defs = slotDefs(data, i);
			boolean selected = !ClientState.subActive && ClientState.slot == i;
			drawSlot(g, font, data, pub, defs, cx, y0, accent, selected, pt, cfg);
			if (i == 0 && defs[0] == null && data.element() == Element.AVATAR) {
				// avatar before choosing a main element in the skill tree
				Ui.sprite(g, Sprites.elementSmall(Element.AVATAR), cx + 2, y0 + 3, 16, 16, 0x80FFFFFF);
			}
			if (cfg.b("client.hud.showSlotNumbers")) {
				String label = keyLabel(Keys.keyName(KeyBindings.SLOT_BINDINGS.get(i)));
				g.text(font, label, cx + 2, y0 + 12, 0xFFD8D2C4, true);
			}
		}
		if (!ClientState.subActive) {
			Ui.sprite(g, Sprites.SELECTION, x0 - 1 + ClientState.slot * CELL, y0 - 1, 24, 24, Ui.opaque(accent));
		}

		// element medallion
		int bx = x0 - 24;
		Ui.sprite(g, Sprites.ELEMENT_BADGE, bx, y0, 22, 22);
		Element shown = data.element() == Element.AVATAR && data.mainElement() != null && data.mainElement() != Element.AVATAR
				? data.mainElement() : data.element();
		if (shown != null) Ui.sprite(g, Sprites.elementSmall(shown), bx + 3, y0 + 3, 16, 16);
		if (koi == 2) {
			// the Koizilla: the medallion glows, nothing counts down
			Ui.sprite(g, Sprites.ACTIVE_GLOW, bx + 2, y0 + 2, 18, 18, Ui.alpha(0x9FE7FF, 0.5f + 0.5f * Ui.pulse(700)));
		} else if (pub.avatarState()) {
			Ui.sprite(g, Sprites.ACTIVE_GLOW, bx + 2, y0 + 2, 18, 18, Ui.alpha(0x9FE7FF, 0.5f + 0.5f * Ui.pulse(700)));
			// time left in the Avatar State, just above the medallion
			float left = ClientState.cooldownFraction(com.avatarbending.net.ServerNetworking.AVATAR_STATE_TIMER, pt);
			g.fill(bx + 1, y0 - 4, bx + 21, y0 - 1, 0xA0000000);
			g.fill(bx + 2, y0 - 3, bx + 2 + Math.round(18 * left), y0 - 2, 0xFF7FD4FF);
			// the state's power still left for its giant moves: one pip each (decision 109)
			int budget = com.avatarbending.ability.avatar.AvatarMoves.budget();
			int left2 = Math.max(0, budget - com.avatarbending.ability.avatar.AvatarMoves.spent(data));
			for (int k = 0; k < budget; k++) {
				int px = bx + 2 + k * 5;
				g.fill(px, y0 - 9, px + 4, y0 - 5, 0xA0000000);
				if (k < left2) g.fill(px + 1, y0 - 8, px + 3, y0 - 6, Ui.alpha(0x9FE7FF, 0.7f + 0.3f * Ui.pulse(900)));
			}
		} else if (data.element() == Element.AVATAR && ClientState.serverTime() >= data.avatarStateReadyAt()) {
			// the Avatar State is ready: a small light-blue gem in the medallion's corner
			g.fill(bx + 17, y0 + 2, bx + 20, y0 + 5, Ui.alpha(0x7FD4FF, 0.6f + 0.4f * Ui.pulse(1400)));
		}

		// sub-element hotbar
		List<AbilityDef> subs = koi == 2 ? List.of() : Abilities.subAbilitiesFor(data);
		if (!subs.isEmpty()) {
			int sx = x0 + BAR_W + 4;
			int subAccent = subs.getFirst().sub() == com.avatarbending.bender.SubElement.LIGHTNING ? 0x9FD8FF : 0xD4344F;
			Ui.sprite(g, Sprites.SUB_BAR, sx, y0, 42, BAR_H, ClientState.subActive ? Ui.WHITE : 0xFFA0A0A0);
			for (int k = 0; k < 2; k++) {
				AbilityDef def = com.avatarbending.ability.avatar.AvatarMoves.resolve(data, pub, k < subs.size() ? subs.get(k) : null);
				drawSlot(g, font, data, pub, new AbilityDef[] {def, null}, sx + 1 + k * CELL, y0, subAccent,
						ClientState.subActive && ClientState.subSlot == k, pt, cfg);
				// keys scheme (decision 115): the sub slots have their own keys and are never dimmed
				if (!ClientState.subActive && !keys) g.fill(sx + 2 + k * CELL, y0 + 2, sx + 20 + k * CELL, y0 + 20, 0x70000000);
				if (keys && cfg.b("client.hud.showSlotNumbers")) {
					g.text(font, keyLabel(Keys.keyName(KeyBindings.SUB_BINDINGS.get(k))), sx + 3 + k * CELL, y0 + 12, 0xFFD8D2C4, true);
				}
			}
			if (ClientState.subActive) {
				Ui.sprite(g, Sprites.SELECTION, sx - 1 + ClientState.subSlot * CELL, y0 - 1, 24, 24, Ui.opaque(subAccent));
			} else if (!keys && cfg.b("client.hud.showSlotNumbers")) {
				g.text(font, keyLabel(Keys.keyName(KeyBindings.SUB_UP)), sx + 44, y0 + 12, 0xFFD8D2C4, true);
			}
		}

		// a Koizilla has no item hotbar (decision 126)
		if (koi != 2) drawVerticalHotbar(g, font, player, h);
	}

	private static final Identifier WAVES_BACK = com.avatarbending.AvatarBending.id("textures/gui/koizilla/waves_back.png");
	private static final Identifier WAVES_MID = com.avatarbending.AvatarBending.id("textures/gui/koizilla/waves_mid.png");
	private static final Identifier WAVES_FRONT = com.avatarbending.AvatarBending.id("textures/gui/koizilla/waves_front.png");
	private static final Identifier WAVES_GLOW = com.avatarbending.AvatarBending.id("textures/gui/koizilla/waves_glow.png");
	private static final Identifier CURL_LEFT = com.avatarbending.AvatarBending.id("textures/gui/koizilla/waves_curl_left.png");
	private static final Identifier CURL_RIGHT = com.avatarbending.AvatarBending.id("textures/gui/koizilla/waves_curl_right.png");
	/** The wave textures (tools/koizilla_water_textures.py): three periods of 512 texels, four texels to a GUI pixel. */
	private static final int WAVE_W = 1536, WAVE_H = 128, WAVE_PERIOD = 512, WAVE_REGION_H = 120;

	/**
	 * The waves round the ability bar (decisions 126, 128): smooth water in three layers behind and above the bar, the far
	 * swell, the breaking waves and the near waves with their spray, each sliding its own way at its own pace (in steps
	 * finer than a pixel) and rising and falling, closed at both ends by a crest curling over. La's light glows under them,
	 * pulsing slowly while the form is ready and brightly in the form, where the water stands higher.
	 */
	private static void koiWaves(GuiGraphicsExtractor g, int x0, int y0, boolean form, int bottom) {
		float speed = BendingConfig.get().f("koizilla.hudWaveSpeed");
		float t = (System.currentTimeMillis() % 3_600_000L) / 1000f * speed;
		int left = x0 - 30, right = x0 + BAR_W + 30, width = right - left;
		int height = form ? 40 : 30;
		int top = y0 - (form ? 30 : 18);
		int regionW = width * 4;
		g.enableScissor(left, top - 2, right, bottom);
		wave(g, WAVES_BACK, left, top, width, height, regionW, -t * 22f, t * 0.9f, 0f, form ? 0xF0FFFFFF : 0xC8E0E8FF, bottom);
		wave(g, WAVES_MID, left, top, width, height, regionW, t * 38f, t * 1.3f, 1.7f, form ? 0xFFFFFFFF : 0xE8F0F4FF, bottom);
		float pulse = 0.5f + 0.5f * (float) Math.sin(t * 1.6f);
		int glow = Math.round(255 * (form ? 0.55f + 0.3f * pulse : 0.18f + 0.22f * pulse));
		wave(g, WAVES_GLOW, left, top, width, height, regionW, t * 9f, t * 0.6f, 3.1f, glow << 24 | 0xFFFFFF, -1);
		wave(g, WAVES_FRONT, left, top, width, height, regionW, t * 60f, t * 1.7f, 4.4f, form ? 0xFFFFFFFF : 0xF0F4F8FF, bottom);
		// the curling crests at both ends, rising and falling with the breaking waves, their water down to the screen's edge
		float bob = 4f + 3.5f * (float) Math.sin(t * 1.3f + 1.7f);
		int curlW = 64;
		int curl = form ? 0xFFFFFFFF : 0xE8F0F4FF;
		for (int side = 0; side < 2; side++) {
			Identifier tex = side == 0 ? CURL_LEFT : CURL_RIGHT;
			int cx = side == 0 ? left : right - curlW;
			g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, cx, top, 0f, bob, curlW, height, 256, WAVE_REGION_H, 256, WAVE_H, curl);
			if (bottom > top + height) {
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, cx, top + height, 0f, bob + WAVE_REGION_H - 6f, curlW,
						bottom - top - height, 256, 6, 256, WAVE_H, curl);
			}
		}
		g.disableScissor();
	}

	/**
	 * One layer of the waves: a window {@code regionW} texels wide, slid {@code shift} texels along and bobbing up and down.
	 * Decision 129: below the window the layer's own deep water goes on down to {@code bottom} (the screen's edge; -1:
	 * not), so the waves no longer end in a straight line halfway down the bar.
	 */
	private static void wave(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int regionW, float shift, float phase, float offset,
			int argb, int bottom) {
		float u = shift % WAVE_PERIOD;
		if (u < 0) u += WAVE_PERIOD;
		float v = 4f + 3.5f * (float) Math.sin(phase + offset);
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, regionW, WAVE_REGION_H, WAVE_W, WAVE_H, argb);
		if (bottom > y + h) {
			g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y + h, u, v + WAVE_REGION_H - 6f, w, bottom - y - h, regionW, 6,
					WAVE_W, WAVE_H, argb);
		}
	}

	/**
	 * The Koizilla's spirit (decision 128), where the stamina bar is otherwise: a bar of glowing water that empties while
	 * the form lasts. A light runs along it; when it is low it pulses red; the tab shows how much is left.
	 */
	public static void spiritBar(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		float frac = Math.clamp(com.avatarbending.ability.koizilla.Koizilla.staminaOf(mc.player), 0f, 1f);
		int w = g.guiWidth(), h = g.guiHeight();
		int x = w / 2 - BAR_W / 2, y = h - BAR_H - 8;
		Ui.sprite(g, Sprites.STAMINA_BACKGROUND, x, y, 142, 7);
		int inner = 140;
		int end = x + 1 + Math.round(inner * frac);
		boolean low = frac < BendingConfig.get().f("koizilla.staminaLow");
		int topColor = low ? Ui.lerp(0xFF7FD8FF, 0xFFFF8A8A, 0.5f + 0.5f * Ui.pulse(500)) : 0xFF9FE6FF;
		int bottomColor = low ? 0xFF8A2A3A : 0xFF1D5FB8;
		if (end > x + 1) {
			g.fillGradient(x + 1, y + 1, end, y + 6, topColor, bottomColor);
			// a light running along the water
			long now = System.currentTimeMillis();
			int span = Math.max(1, end - x - 1);
			int sweep = x + 1 + (int) ((now / 12) % (span + 24)) - 12;
			int s0 = Math.max(x + 1, sweep), s1 = Math.min(end, sweep + 10);
			if (s1 > s0) g.fill(s0, y + 1, s1, y + 3, 0x70FFFFFF);
			g.fill(Math.max(x + 1, end - 1), y + 1, end, y + 6, 0xFFE8FAFF);
		}
		Ui.sprite(g, Sprites.STAMINA_OVERLAY, x, y, 142, 7);
		int tx = w / 2 - 10, ty = y - 9;
		Ui.sprite(g, Sprites.STAMINA_TAB, tx, ty, 20, 9);
		String n = Math.round(frac * 100) + "%";
		g.centeredText(mc.font, n, w / 2, ty + 1, low ? 0xFFFF9A8A : 0xFF2A6FB0);
	}

	/** [primary, secondary] icons of a fighting slot: slot 1 shows the tap ability with the hold ability small. */
	public static AbilityDef[] slotDefs(BenderData data, int slot) {
		PublicBenderState pub = ClientState.publicState();
		if (pub.visual(com.avatarbending.ability.koizilla.Koizilla.VISUAL) == 2) {
			// the Koizilla: its own four moves in slots 1-4, whatever the layout holds (decision 126)
			List<AbilityDef> moves = Abilities.koizillaMoves();
			return new AbilityDef[] {slot < moves.size() ? moves.get(slot) : null, null};
		}
		if (data.element() == Element.AVATAR && pub.avatarState()) {
			// the Avatar State: every slot shows the giant move it has become (decision 109), where learned (decision 115)
			AbilityDef[] own = ownSlotDefs(data, slot);
			AbilityDef base = own[0] != null ? own[0] : own[1];
			AbilityDef move = com.avatarbending.ability.avatar.AvatarMoves.resolve(data, pub, base);
			if (Abilities.isAvatarMove(move)) return new AbilityDef[] {move, null};
			return own;
		}
		return ownSlotDefs(data, slot);
	}

	private static AbilityDef[] ownSlotDefs(BenderData data, int slot) {
		if (slot == 0) {
			AbilityDef[] base = Abilities.baseFor(data);
			return base[0] != null ? new AbilityDef[] {base[0], base[1]} : new AbilityDef[] {base[1], null};
		}
		String id = data.layout().get(slot);
		return new AbilityDef[] {id.isEmpty() ? null : Abilities.byId(id), null};
	}

	private static void drawSlot(GuiGraphicsExtractor g, Font font, BenderData data, PublicBenderState pub, AbilityDef[] defs,
			int cx, int y0, int accent, boolean selected, float pt, ConfigTree cfg) {
		int ix = cx + 2;
		int iy = y0 + 3;
		AbilityDef main = defs[0];
		if (main == null) return;
		Ui.sprite(g, Sprites.ability(main), ix, iy, 16, 16);
		if (defs[1] != null) {
			g.fill(ix + 8, iy + 8, ix + 17, iy + 17, 0xFF0F0E13);
			Ui.sprite(g, Sprites.ability(defs[1]), ix + 9, iy + 9, 8, 8);
		}
		// full power (decision 115): water slots glow moon-white at full moon, Inferno Blast glows gold at high noon
		boolean moon = pub.visual(com.avatarbending.bender.Passives.MOONLIT) != 0 && main.element() == Element.WATER && !main.isSub()
				&& !Abilities.isAvatarMove(main) && !Abilities.isKoizillaMove(main);
		boolean sun = pub.visual(com.avatarbending.bender.Passives.SUNLIT) != 0 && main == Abilities.INFERNO_BLAST;
		if (moon || sun) {
			Ui.sprite(g, Sprites.ACTIVE_GLOW, cx + 1, y0 + 2, 18, 18, Ui.alpha(moon ? 0xCFE4FF : 0xFFC23A, 0.35f + 0.4f * Ui.pulse(1600)));
		}
		// active toggle / running hold
		boolean running = pub.visual(main.id()) != 0 || (defs[1] != null && pub.visual(defs[1].id()) != 0);
		if (running) {
			Ui.sprite(g, Sprites.ACTIVE_GLOW, cx + 1, y0 + 2, 18, 18, Ui.alpha(accent, 0.55f + 0.45f * Ui.pulse(900)));
		}
		// cooldown: dark curtain from the top, seconds left in the middle
		float cd = ClientState.cooldownFraction(main.id(), pt);
		float secs = ClientState.cooldownSecondsLeft(main.id());
		if (defs[1] != null) {
			float cd2 = ClientState.cooldownFraction(defs[1].id(), pt);
			if (cd2 > cd) {
				cd = cd2;
				secs = ClientState.cooldownSecondsLeft(defs[1].id());
			}
		}
		if (cd > 0) {
			int top = iy + Math.round(16 * (1 - cd));
			g.fill(ix, iy, ix + 16, iy + 16, 0x60000000);
			g.fill(ix, top, ix + 16, iy + 16, 0x80000000);
			if (cfg.b("client.hud.showCooldownSeconds") && secs >= 0.05f) {
				g.centeredText(font, Integer.toString((int) Math.ceil(secs)), ix + 8, iy + 4, 0xFFFFFFFF);
			}
		}
		// charge meter while the right button is held on a charge ability
		if (selected && main.activation() == AbilityDef.ActivationType.CHARGE) {
			int held = FightingInput.rightHeldTicks();
			if (held >= 0) {
				ConfigTree shared = BendingConfig.get();
				String path = main.configSection() + ".maxChargeTicks";
				int max = Math.max(1, shared.has(path) ? shared.i(path) : shared.i("input.defaultMaxChargeTicks"));
				float f = Math.min(1f, held / (float) max);
				Ui.sprite(g, Sprites.CHARGE_FRAME, cx + 1, y0 + 16, 18, 4);
				int color = f >= 1f ? Ui.lerp(Ui.opaque(accent), Ui.WHITE, Ui.pulse(300)) : Ui.opaque(Ui.shade(accent, 0.25f));
				g.fill(cx + 2, y0 + 17, cx + 2 + Math.round(16 * f), y0 + 19, color);
			}
		}
		// Fire Bow (decision 121): the draw's charge while drawing, the next arrow forming while reloading
		if (main == Abilities.FIRE_BOW && pub.visual(main.id()) != 0 && Minecraft.getInstance().player != null) {
			var bow = com.avatarbending.client.render.FireBowVisuals.sample(Minecraft.getInstance().player, pub, pt);
			boolean drawing = bow != null && bow.phase() == com.avatarbending.ability.fire.FireBow.DRAWING;
			boolean reloading = bow != null && bow.phase() == com.avatarbending.ability.fire.FireBow.RELOADING;
			if (drawing || reloading) {
				float f = drawing ? com.avatarbending.client.render.FireBowVisuals.charge(bow) : com.avatarbending.client.render.FireBowVisuals.reload(bow);
				Ui.sprite(g, Sprites.CHARGE_FRAME, cx + 1, y0 + 16, 18, 4);
				int color = drawing ? (f >= 1f ? Ui.lerp(Ui.opaque(accent), Ui.WHITE, Ui.pulse(300)) : Ui.opaque(Ui.shade(accent, 0.25f)))
						: Ui.opaque(Ui.shade(accent, -0.35f));
				g.fill(cx + 2, y0 + 17, cx + 2 + Math.round(16 * f), y0 + 19, color);
			}
		}
	}

	/**
	 * The item hotbar while fighting: down the left edge, drawn with vanilla's own hotbar, selection and off-hand sprites
	 * turned a quarter turn (decision 115), so it looks like the normal hotbar standing on its end.
	 */
	private static void drawVerticalHotbar(GuiGraphicsExtractor g, Font font, LocalPlayer player, int h) {
		int x = 2;
		int y = h / 2 - 91;
		Inventory inv = player.getInventory();
		// a quarter turn clockwise about (x + 22, y): local (lx, ly) lands on screen (x + 22 - ly, y + lx)
		g.pose().pushMatrix();
		g.pose().translate(x + 22, y);
		g.pose().rotate((float) (Math.PI / 2));
		Ui.sprite(g, VANILLA_HOTBAR, 0, 0, 182, 22);
		Ui.sprite(g, VANILLA_SELECTION, -1 + inv.getSelectedSlot() * CELL, -1, 24, 23);
		ItemStack off = player.getOffhandItem();
		int oy = 182 + 4;
		if (!off.isEmpty()) Ui.sprite(g, VANILLA_OFFHAND, oy, -1, 29, 24);
		g.pose().popMatrix();
		for (int i = 0; i < 9; i++) {
			ItemStack stack = inv.getItem(i);
			if (!stack.isEmpty()) {
				g.item(player, stack, x + 3, y + 3 + i * CELL, i + 1);
				g.itemDecorations(font, stack, x + 3, y + 3 + i * CELL);
			}
		}
		if (!off.isEmpty()) {
			// the off-hand sprite's slot is its left-hand part (the gap faces the hotbar), which the turn puts on top
			g.item(player, off, x + 2, y + oy + 3, 10);
			g.itemDecorations(font, off, x + 2, y + oy + 3);
		}
	}

	/** Short label for a key name: "1", "Z", "↑" ... (cached). */
	public static String keyLabel(String keyName) {
		return KEY_LABELS.computeIfAbsent(keyName, n -> {
			InputConstants.Key key = InputConstants.getKey(n);
			if (key == InputConstants.UNKNOWN) return "";
			String name = switch (n) {
				case "key.keyboard.up" -> "↑";
				case "key.keyboard.down" -> "↓";
				case "key.keyboard.left" -> "←";
				case "key.keyboard.right" -> "→";
				default -> key.getDisplayName().getString();
			};
			return name.length() <= 2 ? name : name.substring(0, 2);
		});
	}
}
