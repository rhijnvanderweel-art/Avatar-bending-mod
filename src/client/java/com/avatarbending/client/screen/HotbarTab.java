package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.KeyBindings;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Symbols;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.hud.FightingHud;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * The "toggle" tab: which abilities sit in fighting slots 2-7. Click an ability to add or remove it, drag it onto a
 * slot to place or swap, right click a slot to empty it. Slot 1 (the element's tap/hold abilities) is fixed.
 */
final class HotbarTab implements SkillTreeScreen.Tab {
	private static final int NODE = 22;
	private static final int GAP = 8;
	private static final int ENTRY_H = 26;

	private record Entry(AbilityDef def, boolean usable, int avatarSlot) {
	}

	private SkillTreeScreen s;
	private int x, y, w, h;
	private int slotsX, slotsY, poolY;
	private String dragId;
	private int dragFrom = -1;
	private double pressX, pressY;
	private boolean dragging;
	private Component message;
	private long messageUntil;

	@Override
	public void layout(SkillTreeScreen screen, int x, int y, int w, int h) {
		this.s = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		int rowW = BenderData.SLOTS * NODE + (BenderData.SLOTS - 1) * GAP;
		BenderData d = screen.data();
		if (d != null && !Abilities.subAbilitiesFor(d).isEmpty()) rowW += GAP + 6 + 2 * NODE + 4;
		slotsX = x + Math.max(0, (w - rowW) / 2);
		slotsY = y + 6;
		poolY = slotsY + NODE + 34;
	}

	private int slotX(int i) {
		return slotsX + i * (NODE + GAP);
	}

	private List<Entry> entries(BenderData d) {
		List<Entry> out = new ArrayList<>();
		if (d.element() == Element.AVATAR) {
			for (int slot = 2; slot <= BenderData.SLOTS; slot++) {
				String id = d.avatarChoice(slot);
				AbilityDef def = id == null ? null : Abilities.byId(id);
				out.add(new Entry(def, def != null, slot));
			}
			return out;
		}
		List<AbilityDef> slottable = Abilities.slottableFor(d);
		for (AbilityDef def : Abilities.slotAbilities(d.element())) out.add(new Entry(def, slottable.contains(def), 0));
		return out;
	}

	private int entryX(int k) {
		int colW = (w - 12) / 2;
		return x + 6 + (k % 2) * colW;
	}

	private int entryY(int k) {
		return poolY + 14 + (k / 2) * ENTRY_H;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
		BenderData d = s.data();
		Font font = s.getFont();
		int accent = Ui.accent(d);

		// the seven slots
		for (int i = 0; i < BenderData.SLOTS; i++) {
			int sx = slotX(i);
			boolean dropTarget = dragging && i > 0 && Ui.inside(mx, my, sx, slotsY, NODE, NODE);
			Ui.sprite(g, Sprites.NODE, sx, slotsY, NODE, NODE);
			AbilityDef[] defs = FightingHud.slotDefs(d, i);
			boolean beingDragged = dragging && dragFrom == i;
			if (defs[0] != null && !beingDragged) {
				Symbols.draw(g, Sprites.ability(defs[0]), sx + 3, slotsY + 3, 16, 16);
				if (defs[1] != null) {
					g.fill(sx + 11, slotsY + 11, sx + 20, slotsY + 20, 0xFF0F0E13);
					Symbols.draw(g, Sprites.ability(defs[1]), sx + 12, slotsY + 12, 8, 8);
				}
			}
			if (i == 0) Ui.sprite(g, Sprites.LOCK, sx - 3, slotsY - 3, 7, 8);
			if (dropTarget) Ui.sprite(g, Sprites.NODE_RING, sx - 2, slotsY - 2, 26, 26, Ui.opaque(accent));
			String key = FightingHud.keyLabel(com.avatarbending.client.input.Keys.keyName(KeyBindings.SLOT_BINDINGS.get(i)));
			g.centeredText(font, key, sx + NODE / 2, slotsY + NODE + 3, Ui.TEXT_DIM);
			if (!dragging && Ui.inside(mx, my, sx, slotsY, NODE, NODE)) {
				s.hover("slot" + i);
				if (i == 0) s.showTooltip(Component.translatable("screen.avatarbending.hotbar.base"));
				else if (defs[0] != null) s.showTooltip(AbilityInfo.name(defs[0]));
			}
		}

		// sub-element hotbar (fixed)
		List<AbilityDef> subs = Abilities.subAbilitiesFor(d);
		if (!subs.isEmpty()) {
			int bx = slotX(BenderData.SLOTS) + 6;
			if (bx + 2 * NODE + 4 <= x + w) {
				for (int k = 0; k < subs.size() && k < 2; k++) {
					int sx = bx + k * (NODE + 4);
					Ui.sprite(g, Sprites.NODE, sx, slotsY, NODE, NODE, 0xFFC3B8E6);
					Symbols.draw(g, Sprites.ability(subs.get(k)), sx + 3, slotsY + 3, 16, 16);
					if (Ui.inside(mx, my, sx, slotsY, NODE, NODE)) {
						s.hover("sub" + k);
						s.showTooltip(Component.translatable("screen.avatarbending.hotbar.sub").append(": ")
								.append(AbilityInfo.name(subs.get(k))));
					}
				}
			}
		}

		g.textWithWordWrap(font, Component.translatable("screen.avatarbending.hotbar.help"), x + 6, slotsY + NODE + 14,
				w - 12, Ui.TEXT_DIM);

		// pool of abilities
		Ui.sprite(g, Sprites.INSET, x, poolY, w, y + h - poolY);
		g.text(font, Component.translatable("screen.avatarbending.hotbar.available"), x + 6, poolY + 4, Ui.TEXT_GOLD, false);
		List<Entry> list = entries(d);
		g.enableScissor(x + 2, poolY + 2, x + w - 2, y + h - 2);
		for (int k = 0; k < list.size(); k++) {
			Entry e = list.get(k);
			int ex = entryX(k);
			int ey = entryY(k);
			boolean inBar = e.def != null && d.layout().contains(e.def.id());
			boolean hover = !dragging && Ui.inside(mx, my, ex, ey, (w - 12) / 2 - 4, NODE);
			if (hover && e.usable) g.fill(ex - 2, ey - 2, ex + (w - 12) / 2 - 2, ey + NODE + 2, 0x30FFFFFF);
			Ui.sprite(g, e.usable ? Sprites.NODE : Sprites.NODE_LOCKED, ex, ey, NODE, NODE);
			if (e.def != null && !(dragging && dragFrom < 0 && e.def.id().equals(dragId))) {
				Symbols.draw(g, Sprites.ability(e.def), ex + 3, ey + 3, 16, 16, e.usable ? Ui.WHITE : 0xFF5A5A5A);
			}
			if (!e.usable) Ui.sprite(g, Sprites.LOCK, ex + 14, ey + 13, 7, 8);
			if (inBar) Ui.sprite(g, Sprites.CHECK, ex + 14, ey + 14, 8, 7);
			Component label = e.def != null ? AbilityInfo.name(e.def)
					: Component.translatable("screen.avatarbending.hotbar.avatar_unchosen", e.avatarSlot);
			int color = !e.usable ? Ui.TEXT_DIM : inBar ? Ui.TEXT_GOOD : Ui.TEXT;
			String text = label.getString();
			int maxW = (w - 12) / 2 - NODE - 10;
			if (font.width(text) > maxW) text = font.plainSubstrByWidth(text, maxW - 6) + "..";
			g.text(font, text, ex + NODE + 4, ey + 7, color, false);
			if (hover) {
				s.hover("entry" + k);
				if (e.def != null) {
					s.showTooltip(e.usable ? AbilityInfo.tags(e.def)
							: AbilityInfo.status(d, e.def).text());
				}
			}
		}
		g.disableScissor();

		if (message != null && System.currentTimeMillis() < messageUntil) {
			g.centeredText(font, message, x + w / 2, y + h - 12, Ui.TEXT_BAD);
		}

		// the dragged icon follows the mouse
		if (dragging && dragId != null) {
			AbilityDef def = Abilities.byId(dragId);
			if (def != null) {
				g.nextStratum();
				Symbols.draw(g, Sprites.ability(def), mx - 8, my - 8, 16, 16);
			}
		}
	}

	private int slotAt(double mx, double my) {
		for (int i = 1; i < BenderData.SLOTS; i++) {
			if (Ui.inside(mx, my, slotX(i), slotsY, NODE, NODE)) return i;
		}
		return -1;
	}

	private int entryAt(BenderData d, double mx, double my) {
		List<Entry> list = entries(d);
		for (int k = 0; k < list.size(); k++) {
			if (Ui.inside(mx, my, entryX(k), entryY(k), (w - 12) / 2 - 4, NODE) && entryY(k) + NODE < y + h) return k;
		}
		return -1;
	}

	@Override
	public boolean click(double mx, double my, int button) {
		BenderData d = s.data();
		if (d == null) return false;
		int slot = slotAt(mx, my);
		if (button == 1) {
			if (slot > 0 && !d.layout().get(slot).isEmpty()) {
				clear(d, slot);
				return true;
			}
			return false;
		}
		if (button != 0) return false;
		pressX = mx;
		pressY = my;
		dragging = false;
		if (slot > 0 && !d.layout().get(slot).isEmpty()) {
			dragId = d.layout().get(slot);
			dragFrom = slot;
			return true;
		}
		int k = entryAt(d, mx, my);
		if (k >= 0) {
			Entry e = entries(d).get(k);
			if (!e.usable) {
				ClientSounds.ui("fail.locked");
				return true;
			}
			dragId = e.def.id();
			dragFrom = -1;
			return true;
		}
		dragId = null;
		return false;
	}

	@Override
	public boolean drag(double mx, double my, int button) {
		if (dragId == null || button != 0) return false;
		if (!dragging && Math.abs(mx - pressX) + Math.abs(my - pressY) > 3) dragging = true;
		return true;
	}

	@Override
	public boolean release(double mx, double my, int button) {
		if (dragId == null || button != 0) return false;
		BenderData d = s.data();
		String id = dragId;
		int from = dragFrom;
		boolean wasDragging = dragging;
		dragId = null;
		dragFrom = -1;
		dragging = false;
		if (wasDragging) {
			int target = slotAt(mx, my);
			if (target > 0) {
				if (target == from) return true;
				String occupant = d.layout().get(target);
				place(d, target, id);
				if (from > 0 && !occupant.isEmpty()) place(d, from, occupant);
			} else if (from > 0) {
				clear(d, from);
			}
			return true;
		}
		// a plain click: toggle in or out of the hotbar
		if (from > 0) return true;
		int current = d.layout().indexOf(id);
		if (current > 0) {
			clear(d, current);
			return true;
		}
		for (int i = 1; i < BenderData.SLOTS; i++) {
			if (d.layout().get(i).isEmpty()) {
				place(d, i, id);
				return true;
			}
		}
		message = Component.translatable("screen.avatarbending.hotbar.full");
		messageUntil = System.currentTimeMillis() + 3000;
		ClientSounds.ui("fail.generic");
		return true;
	}

	private static void place(BenderData d, int slot, String id) {
		for (int i = 1; i < BenderData.SLOTS; i++) {
			if (d.layout().get(i).equals(id)) d.setSlot(i, "");
		}
		d.setSlot(slot, id);
		ClientPlayNetworking.send(new Payloads.SetLayout(slot, id));
		ClientSounds.ui("ui.slot");
	}

	private static void clear(BenderData d, int slot) {
		d.setSlot(slot, "");
		ClientPlayNetworking.send(new Payloads.SetLayout(slot, ""));
		ClientSounds.ui("ui.click");
	}
}
