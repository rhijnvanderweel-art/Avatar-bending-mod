package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.SubElement;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Symbols;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/**
 * Skill tree tab. Single elements get a simple linear path (passive first, then the abilities in order), with their
 * sub-element below (fire: lightning, water: bloodbending), shown locked until learned; the avatar gets a branching
 * tree: a root (Avatar State) and seven columns, one per avatar slot, each branching into the element choices for that
 * slot, and a second page with what exp cannot buy (decision 115): each element's Avatar State full potential and the
 * sub-bending, learned in the world. Clicking a node opens the info panel over the bottom of the window.
 */
final class TreeTab implements SkillTreeScreen.Tab {
	private static final int NODE = 22;

	/** A clickable node. {@code def} is null for the avatar's main-element choices (slot 1), which use {@code element}. */
	private record Node(int x, int y, AbilityDef def, Element element, int avatarSlot, State state) {
		String key() {
			return def != null ? def.id() + "#" + avatarSlot : "main:" + element.id();
		}

		Identifier icon() {
			return def != null ? Sprites.ability(def) : Sprites.elementSmall(element);
		}

		int color() {
			return def != null ? def.element().color() : element.color();
		}
	}

	private enum State { UNLOCKED, NEXT, LOCKED, CHOSEN, AVAILABLE, NOT_CHOSEN }

	private SkillTreeScreen s;
	private int x, y, w, h;
	private final List<Node> nodes = new ArrayList<>();
	private String selectedKey;
	private Node selected;
	/** The avatar slot whose choice was just sent, and when. */
	private int pendingSlot = -1;
	private long pendingSince;
	private PixelButton learn;
	/** Avatar: switches between the slot tree and the full-potential page. */
	private PixelButton page;
	private static boolean potentialPage;
	private int ix, iy, iw, ih;

	@Override
	public void layout(SkillTreeScreen screen, int x, int y, int w, int h) {
		this.s = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		iw = s.pw - 12;
		ih = Math.min(104, (int) (s.ph * 0.48));
		ix = s.px + 6;
		iy = s.py + s.ph - ih - 6;
		learn = new PixelButton(ix + iw - 70, iy + ih - 25, 62, 19, Component.translatable("screen.avatarbending.learn"), this::learn);
		learn.clickSound = null;
		learn.visible = false;
		screen.addButton(learn);
		page = new PixelButton(x + w - 112, y + h - 14, 112, 14, () -> Component.translatable(potentialPage
				? "screen.avatarbending.page.slots" : "screen.avatarbending.page.potential"), this::togglePage);
		page.visible = false;
		screen.addButton(page);
	}

	private void togglePage() {
		potentialPage = !potentialPage;
		selectedKey = null;
	}

	private boolean infoOpen() {
		return selectedKey != null;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
		BenderData d = s.data();
		nodes.clear();
		boolean overInfo = infoOpen() && Ui.inside(mx, my, ix, iy, iw, ih);
		boolean avatar = d.element() == Element.AVATAR;
		if (avatar && potentialPage) buildPotential(g, d);
		else if (avatar) buildAvatar(g, d);
		else buildLinear(g, d);
		page.visible = avatar && !infoOpen();

		Node hover = null;
		for (Node n : nodes) {
			drawNode(g, n);
			if (!overInfo && Ui.inside(mx, my, n.x, n.y, NODE, NODE)) hover = n;
		}
		selected = null;
		for (Node n : nodes) {
			if (n.key().equals(selectedKey)) selected = n;
		}
		if (selected != null) Symbols.halo(g, selected.x, selected.y, Ui.WHITE);
		if (hover != null) {
			s.hover(hover.key());
			if (!infoOpen() || selected != hover) s.showTooltip(name(hover));
		}
		if (!infoOpen()) {
			Component hint = Component.translatable("screen.avatarbending.root_hint");
			if (avatar) g.text(s.getFont(), hint, x + 4, y + h - 10, Ui.TEXT_DIM, false);
			else g.centeredText(s.getFont(), hint, x + w / 2, y + h - 10, Ui.TEXT_DIM);
		}
		learn.visible = false;
		if (selected != null) drawInfo(g, d, mx, my);
		else selectedKey = null;
	}

	// ================================================================== linear path

	private void buildLinear(GuiGraphicsExtractor g, BenderData d) {
		Element e = d.element();
		List<AbilityDef> path = new ArrayList<>();
		AbilityDef passive = Abilities.passiveOf(e);
		if (passive != null) path.add(passive);
		path.addAll(Abilities.ofElement(e));
		int n = path.size();
		int gap = n > 1 ? (w - n * NODE) / (n - 1) : 0;
		int perRow = n;
		if (gap < 6) {
			gap = 8;
			perRow = Math.max(1, (w + gap) / (NODE + gap));
		}
		gap = Math.min(gap, 16);
		int rows = (n + perRow - 1) / perRow;
		int rowH = NODE + 16;
		int top = y + 10;
		boolean nextFound = false;
		int[] nx = new int[n];
		int[] ny = new int[n];
		for (int k = 0; k < n; k++) {
			int row = k / perRow;
			int rowW = perRow * NODE + (perRow - 1) * gap;
			int col = k % perRow;
			if (row % 2 == 1) col = perRow - 1 - col;
			int startX = x + (w - rowW) / 2;
			nx[k] = startX + col * (NODE + gap);
			ny[k] = top + row * rowH;
		}
		// connectors
		for (int k = 0; k + 1 < n; k++) {
			boolean lit = unlocked(d, path.get(k)) && unlocked(d, path.get(k + 1));
			int color = lit ? Ui.opaque(Ui.accent(d)) : 0xFF3A3840;
			if (ny[k] == ny[k + 1]) {
				int a = Math.min(nx[k], nx[k + 1]) + NODE;
				int b = Math.max(nx[k], nx[k + 1]);
				g.fill(a, ny[k] + 10, b, ny[k] + 12, color);
			} else {
				boolean right = (k / perRow) % 2 == 0;
				int ex = right ? nx[k] + NODE + 5 : nx[k] - 5;
				int a = right ? nx[k] + NODE : ex;
				int b = right ? ex : nx[k];
				g.fill(a, ny[k] + 10, b + 2, ny[k] + 12, color);
				g.fill(ex, ny[k] + 10, ex + 2, ny[k + 1] + 12, color);
				g.fill(a, ny[k + 1] + 10, b + 2, ny[k + 1] + 12, color);
			}
		}
		Font font = s.getFont();
		for (int k = 0; k < n; k++) {
			AbilityDef def = path.get(k);
			State st;
			if (unlocked(d, def)) {
				st = State.UNLOCKED;
			} else if (!nextFound) {
				st = State.NEXT;
				nextFound = true;
			} else {
				st = State.LOCKED;
			}
			nodes.add(new Node(nx[k], ny[k], def, null, 0, st));
			String label;
			int color;
			if (def.isPassive()) {
				label = Component.translatable("screen.avatarbending.passive").getString();
				color = Ui.TEXT_DIM;
			} else if (def.isFree()) {
				// decision 135: comes with the element, like the passive (Water Spout)
				label = Component.translatable("screen.avatarbending.free").getString();
				color = Ui.TEXT_DIM;
			} else if (st == State.UNLOCKED) {
				label = Integer.toString(def.number());
				color = Ui.TEXT_GOOD;
			} else {
				label = AbilityInfo.fmt(Progression.threshold(def));
				color = st == State.NEXT ? Ui.TEXT_GOLD : Ui.TEXT_DIM;
			}
			drawSmall(g, font, label, nx[k] + NODE / 2, ny[k] + NODE + 3, color);
		}

		// sub-element section: always shown (decision 115), locked until its scroll is read
		SubElement sub = subOf(e);
		List<AbilityDef> subs = sub == null ? List.of() : Abilities.ofSub(sub);
		if (!subs.isEmpty()) {
			int sy = top + rows * rowH + 4;
			boolean has = d.hasSub(sub);
			Component title = Component.translatable("screen.avatarbending.sub_section",
					Component.translatable("subelement.avatarbending." + sub.id()));
			g.text(font, title, x + 4, sy, has ? Ui.TEXT_GOLD : Ui.TEXT_DIM, true);
			for (int k = 0; k < subs.size(); k++) {
				nodes.add(new Node(x + 4 + k * (NODE + 10), sy + 11, subs.get(k), null, 0, has ? State.UNLOCKED : State.LOCKED));
			}
		}
	}

	/** The sub-element a single element can learn (fire: lightning, water: bloodbending). */
	private static SubElement subOf(Element e) {
		for (SubElement sub : SubElement.values()) {
			if (sub.parent() == e) return sub;
		}
		return null;
	}

	// ================================================================== avatar: full potential page

	/**
	 * One row per element: its Avatar State moves (locked until that element's full potential is learned), then for
	 * water and fire the sub-bending abilities and their state moves (locked until the sub-element is learned).
	 */
	private void buildPotential(GuiGraphicsExtractor g, BenderData d) {
		Font font = s.getFont();
		g.text(font, Component.translatable("screen.avatarbending.potential.title"), x + 4, y + 2, Ui.TEXT_GOLD, true);
		int top = y + 16;
		int rowGap = Math.clamp((h - 34 - 4 * NODE) / 3, 4, 14);
		int labelW = 78;
		for (int r = 0; r < Element.CLASSIC.length; r++) {
			Element e = Element.CLASSIC[r];
			int ry = top + r * (NODE + rowGap);
			boolean learned = d.hasFullPotential(e);
			Ui.sprite(g, Sprites.elementSmall(e), x + 4, ry + 3, 16, 16);
			g.text(font, Component.translatable(e.translationKey()), x + 24, ry + 2, Ui.opaque(Ui.shade(e.color(), 0.45f)), true);
			g.text(font, Component.translatable(learned ? "screen.avatarbending.potential.learned" : "screen.avatarbending.potential.locked"),
					x + 24, ry + 12, learned ? Ui.TEXT_GOOD : Ui.TEXT_DIM, false);
			int nx = x + 4 + labelW;
			for (AbilityDef move : Abilities.avatarMoves()) {
				if (move.element() != e || moveSub(move) != null) continue;
				nodes.add(new Node(nx, ry, move, null, 0, learned ? State.UNLOCKED : State.LOCKED));
				nx += NODE + 6;
			}
			SubElement sub = subOf(e);
			if (sub == null) continue;
			nx += 10;
			g.fill(nx - 9, ry + 3, nx - 8, ry + NODE - 3, 0xFF3A3840);
			boolean has = d.hasSub(sub);
			for (AbilityDef def : Abilities.ofSub(sub)) {
				nodes.add(new Node(nx, ry, def, null, 0, has ? State.UNLOCKED : State.LOCKED));
				nx += NODE + 6;
			}
			for (AbilityDef move : Abilities.avatarMoves()) {
				if (moveSub(move) != sub) continue;
				nodes.add(new Node(nx, ry, move, null, 0, has && learned ? State.UNLOCKED : State.LOCKED));
				nx += NODE + 6;
			}
		}
	}

	/** The sub-element an Avatar State move belongs to (Blood Frenzy, Moon Call, Sky Splitter), or null. */
	static SubElement moveSub(AbilityDef move) {
		for (SubElement sub : SubElement.values()) {
			if (move.id().startsWith(sub.id() + ".")) return sub;
		}
		return null;
	}

	private static boolean unlocked(BenderData d, AbilityDef def) {
		return def.isPassive() || def.isFree() || def.isSub() || d.isUnlocked(def.id());
	}

	// ================================================================== avatar tree

	private void buildAvatar(GuiGraphicsExtractor g, BenderData d) {
		Font font = s.getFont();
		int rowGap = Math.clamp((h - 40 - 4 * NODE) / 3, 4, 12);
		int treeH = 4 * NODE + 3 * rowGap;
		int top = y + 14;
		int colGap = Math.max(6, (w - 4 - NODE - 7 * NODE) / 7);
		int rootX = x + 2;
		int rootY = top + treeH / 2 - NODE / 2;
		int accent = Ui.opaque(Ui.accent(d));

		// column contents and states
		List<List<Node>> columns = new ArrayList<>();
		for (int slot = 1; slot <= BenderData.SLOTS; slot++) {
			int colX = rootX + NODE + colGap + (slot - 1) * (NODE + colGap);
			String chosen = d.avatarChoice(slot);
			boolean reachable = d.exp() >= Progression.avatarSlotThreshold(slot) && (slot == 1 || d.avatarChoice(1) != null);
			List<Node> col = new ArrayList<>();
			if (slot == 1) {
				for (int r = 0; r < Element.CLASSIC.length; r++) {
					Element el = Element.CLASSIC[r];
					col.add(new Node(colX, top + r * (NODE + rowGap), null, el, 1,
							avatarState(chosen, el.id(), reachable)));
				}
			} else {
				List<AbilityDef> options = Abilities.avatarOptions(slot);
				for (int r = 0; r < options.size(); r++) {
					AbilityDef def = options.get(r);
					col.add(new Node(colX, top + r * (NODE + rowGap), def, null, slot, avatarState(chosen, def.id(), reachable)));
				}
			}
			columns.add(col);
			// slot number above, exp threshold (or a check) below
			int labelColor = chosen != null ? Ui.TEXT_GOOD : reachable ? Ui.TEXT_GOLD : Ui.TEXT_DIM;
			g.centeredText(font, Integer.toString(slot), colX + NODE / 2, y + 2, labelColor);
			String below = chosen != null ? "✔" : AbilityInfo.fmt(Progression.avatarSlotThreshold(slot));
			drawSmall(g, font, below, colX + NODE / 2, top + treeH + 3, labelColor);
		}

		// connectors: from the root or the nearest chosen node on the left to every option of a column
		List<int[]> dark = new ArrayList<>();
		List<int[]> lit = new ArrayList<>();
		int srcX = rootX + NODE;
		int srcY = rootY + NODE / 2;
		for (List<Node> col : columns) {
			Node chosenNode = null;
			for (Node n : col) {
				int midX = n.x - (n.x - srcX) / 2;
				int[] seg = {srcX, srcY, midX, n.x, n.y + NODE / 2, n.state == State.CHOSEN ? Ui.opaque(n.color())
						: n.state == State.AVAILABLE ? Ui.alpha(accent, 0.45f + 0.55f * Ui.pulse(1100)) : 0};
				(n.state == State.CHOSEN || n.state == State.AVAILABLE ? lit : dark).add(seg);
				if (n.state == State.CHOSEN) chosenNode = n;
			}
			if (chosenNode != null) {
				srcX = chosenNode.x + NODE;
				srcY = chosenNode.y + NODE / 2;
			}
		}
		for (int[] seg : dark) elbow(g, seg, 0xFF3A3840);
		for (int[] seg : lit) elbow(g, seg, seg[5]);

		// root: Avatar State
		nodes.add(new Node(rootX, rootY, Abilities.AVATAR_STATE, null, 0, State.UNLOCKED));
		for (List<Node> col : columns) nodes.addAll(col);
	}

	private static State avatarState(String chosen, String value, boolean reachable) {
		if (chosen != null) return chosen.equals(value) ? State.CHOSEN : State.NOT_CHOSEN;
		return reachable ? State.AVAILABLE : State.LOCKED;
	}

	/** Elbow connector: horizontal from the source to midX, vertical to the target row, horizontal into the node. */
	private static void elbow(GuiGraphicsExtractor g, int[] seg, int color) {
		int sx = seg[0], sy = seg[1], mid = seg[2], tx = seg[3], ty = seg[4];
		g.fill(sx, sy - 1, mid + 1, sy + 1, color);
		g.fill(mid - 1, Math.min(sy, ty) - 1, mid + 1, Math.max(sy, ty) + 1, color);
		g.fill(mid - 1, ty - 1, tx, ty + 1, color);
	}

	// ================================================================== nodes and info panel

	private void drawNode(GuiGraphicsExtractor g, Node n) {
		boolean dim = n.state == State.LOCKED || n.state == State.NOT_CHOSEN;
		int tint = dim ? 0xFF5A5A5A : n.state == State.NEXT ? 0xFFB0B0B0 : Ui.WHITE;
		if (n.def != null) {
			Symbols.medal(g, n.icon(), n.x, n.y, tint);
		} else {
			Ui.sprite(g, dim ? Sprites.NODE_LOCKED : Sprites.NODE, n.x, n.y, NODE, NODE);
			Symbols.draw(g, n.icon(), n.x + 3, n.y + 3, 16, 16, tint);
		}
		switch (n.state) {
			case LOCKED -> Ui.sprite(g, Sprites.LOCK, n.x + 14, n.y + 13, 7, 8);
			case NEXT, AVAILABLE -> Symbols.halo(g, n.x, n.y, Ui.alpha(n.color(), 0.4f + 0.6f * Ui.pulse(1100)));
			case CHOSEN -> Symbols.halo(g, n.x, n.y, Ui.opaque(Ui.shade(n.color(), 0.2f)));
			default -> {
			}
		}
	}

	private static Component name(Node n) {
		if (n.def != null) return AbilityInfo.name(n.def);
		return Component.translatable("screen.avatarbending.main.name", Component.translatable(n.element.translationKey()));
	}

	private void drawInfo(GuiGraphicsExtractor g, BenderData d, int mx, int my) {
		Node n = selected;
		Font font = s.getFont();
		g.nextStratum();
		Ui.sprite(g, Sprites.INSET, ix, iy, iw, ih);
		g.fill(ix + 2, iy + 2, ix + iw - 2, iy + 3, Ui.opaque(n.color()));
		// the symbol at half its own size, big enough to see every stroke of it
		if (n.def != null) Symbols.draw(g, n.icon(), ix + 6, iy + 7, 38, 38);
		else Symbols.draw(g, Sprites.element(n.element), ix + 9, iy + 10, 32, 32);
		boolean closeHover = Ui.inside(mx, my, ix + iw - 13, iy + 5, 9, 9);
		Ui.sprite(g, Sprites.CLOSE, ix + iw - 13, iy + 5, 9, 9, closeHover ? Ui.WHITE : 0xFFC0C0C0);
		if (closeHover) s.hover("close");

		int tx = ix + 48;
		int tw = iw - 56 - 12;
		g.text(font, name(n), tx, iy + 8, Ui.opaque(Ui.shade(n.color(), 0.45f)), true);
		Component tags = n.def != null ? AbilityInfo.tags(n.def) : Component.translatable("ability.avatarbending.tag.base");
		g.text(font, tags, tx, iy + 19, Ui.TEXT_DIM, false);
		Component desc = n.def != null ? AbilityInfo.description(n.def) : mainDescription(n.element);
		g.enableScissor(tx, iy + 29, ix + iw - 4, iy + ih - 28);
		g.textWithWordWrap(font, desc, tx, iy + 30, tw, Ui.TEXT);
		g.disableScissor();

		AbilityInfo.Status st = status(d, n);
		g.text(font, st.text(), ix + 8, iy + ih - 19, st.color(), true);
		learn.visible = n.state == State.AVAILABLE;
	}

	private static Component mainDescription(Element el) {
		AbilityDef[] base = Abilities.baseOf(el);
		AbilityDef passive = Abilities.passiveOf(el);
		int bonus = (int) Math.round((BendingConfig.get().d("avatar.mainElementDamageBonus") - 1) * 100);
		Component tap = base[0] != null ? AbilityInfo.name(base[0]) : Component.literal("-");
		Component hold = base[1] != null ? AbilityInfo.name(base[1]) : Component.literal("-");
		var c = Component.translatable("screen.avatarbending.main.desc", Component.translatable(el.translationKey()), tap, hold,
				passive == null ? Component.literal("-") : AbilityInfo.name(passive), bonus);
		if (el == Element.WATER) c.append(Component.translatable("screen.avatarbending.main.water_extra"));
		return c;
	}

	private static AbilityInfo.Status status(BenderData d, Node n) {
		if (n.avatarSlot == 0) return AbilityInfo.status(d, n.def);
		int slot = n.avatarSlot;
		return switch (n.state) {
			case CHOSEN -> new AbilityInfo.Status(Component.translatable("screen.avatarbending.status.avatar_chosen", slot), Ui.TEXT_GOOD);
			case NOT_CHOSEN -> new AbilityInfo.Status(Component.translatable("screen.avatarbending.status.avatar_other", slot,
					choiceName(d.avatarChoice(slot), slot)), Ui.TEXT_DIM);
			case AVAILABLE -> new AbilityInfo.Status(Component.translatable("screen.avatarbending.status.avatar_available", slot), Ui.TEXT_GOLD);
			default -> {
				if (slot > 1 && d.avatarChoice(1) == null) {
					yield new AbilityInfo.Status(Component.translatable("screen.avatarbending.status.avatar_main_first"), Ui.TEXT_BAD);
				}
				double t = Progression.avatarSlotThreshold(slot);
				yield new AbilityInfo.Status(Component.translatable("screen.avatarbending.status.avatar_needs", slot,
						AbilityInfo.fmt(t), AbilityInfo.fmt(t - d.exp())), Ui.TEXT_BAD);
			}
		};
	}

	private static Component choiceName(String value, int slot) {
		if (value == null) return Component.literal("-");
		if (slot == 1) return Component.translatable("element.avatarbending." + value);
		AbilityDef def = Abilities.byId(value);
		return def == null ? Component.literal(value) : AbilityInfo.name(def);
	}

	private void learn() {
		Node n = selected;
		if (n == null || n.state != State.AVAILABLE) return;
		// one request per choice: a double click must not send a second one before the answer arrives (a refused one
		// can be sent again after a moment)
		long now = System.currentTimeMillis();
		if (n.avatarSlot == pendingSlot && now - pendingSince < 2000) return;
		pendingSlot = n.avatarSlot;
		pendingSince = now;
		String choice = n.def != null ? n.def.id() : n.element.id();
		ClientPlayNetworking.send(new Payloads.AvatarChoose(n.avatarSlot, choice));
		ClientSounds.ui("ui.unlock");
		ClientSounds.ui("ui.unlock_level");
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (infoOpen() && Ui.inside(mx, my, ix, iy, iw, ih)) {
			if (Ui.inside(mx, my, ix + iw - 13, iy + 5, 9, 9)) {
				selectedKey = null;
				ClientSounds.ui("ui.click");
			}
			return true;
		}
		for (Node n : nodes) {
			if (Ui.inside(mx, my, n.x, n.y, NODE, NODE)) {
				ClientSounds.ui("ui.click");
				selectedKey = n.key().equals(selectedKey) ? null : n.key();
				return true;
			}
		}
		if (infoOpen()) {
			selectedKey = null;
			return true;
		}
		return false;
	}

	@Override
	public boolean key(KeyEvent event) {
		if (event.isEscape() && infoOpen()) {
			selectedKey = null;
			ClientSounds.ui("ui.click");
			return true;
		}
		return false;
	}

	/** Small label text centered under a node. */
	private static void drawSmall(GuiGraphicsExtractor g, Font font, String text, int cx, int y, int color) {
		g.centeredText(font, text, cx, y, color);
	}
}
