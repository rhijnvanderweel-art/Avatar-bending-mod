package com.avatarbending.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Progression;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;

/**
 * The K screen: skill tree (linear path, or the branching avatar tree, with the info panel), the fighting hotbar
 * layout ("toggle") tab, the per-player keys tab and a small settings tab.
 */
public class SkillTreeScreen extends BendingScreen {
	/** One tab of the screen. Coordinates are absolute screen coordinates. */
	interface Tab {
		void layout(SkillTreeScreen s, int x, int y, int w, int h);

		void draw(GuiGraphicsExtractor g, int mx, int my, float delta);

		default boolean click(double mx, double my, int button) {
			return false;
		}

		default boolean release(double mx, double my, int button) {
			return false;
		}

		default boolean drag(double mx, double my, int button) {
			return false;
		}

		default boolean key(KeyEvent event) {
			return false;
		}
	}

	private static final String[] TAB_KEYS = {"tree", "hotbar", "keys", "settings"};
	private static int lastTab;

	private final Tab[] tabs = {new TreeTab(), new HotbarTab(), new KeysTab(), new SettingsTab()};
	private int tab = lastTab;
	int px, py, pw, ph;
	int cx, cy, cw, ch;
	private final int[] tabX = new int[TAB_KEYS.length];
	private final int[] tabW = new int[TAB_KEYS.length];

	public SkillTreeScreen() {
		super(Component.translatable("screen.avatarbending.skill_tree.title"));
	}

	@Override
	protected void layout() {
		pw = Math.min(this.width - 12, 384);
		int total = Math.min(this.height - 8, 256);
		ph = total - 18;
		px = (this.width - pw) / 2;
		py = (this.height - total) / 2 + 18;
		cx = px + 8;
		cy = py + 32;
		cw = pw - 16;
		ch = ph - 38;
		int x = px + 6;
		for (int i = 0; i < TAB_KEYS.length; i++) {
			tabW[i] = this.font.width(Component.translatable("screen.avatarbending.tab." + TAB_KEYS[i])) + 16;
			tabX[i] = x;
			x += tabW[i] + 2;
		}
		tabs[tab].layout(this, cx, cy, cw, ch);
	}

	void addButton(PixelButton b) {
		buttons.add(b);
	}

	BenderData data() {
		return ClientState.data();
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		BenderData d = data();
		if (d == null || !d.hasElement()) {
			onClose();
			return;
		}
		panel(g, px, py, pw, ph);
		for (int i = 0; i < TAB_KEYS.length; i++) {
			if (i == tab) continue;
			boolean hover = Ui.inside(mx, my, tabX[i], py - 18, tabW[i], 18);
			if (hover) hovering("tab" + i);
			Ui.sprite(g, hover ? Sprites.TAB_HOVER : Sprites.TAB, tabX[i], py - 18, tabW[i], 20);
			g.centeredText(this.font, Component.translatable("screen.avatarbending.tab." + TAB_KEYS[i]),
					tabX[i] + tabW[i] / 2, py - 12, hover ? Ui.TEXT_GOLD : Ui.TEXT_DIM);
		}
		Ui.sprite(g, Sprites.TAB_SELECTED, tabX[tab], py - 20, tabW[tab], 24);
		g.centeredText(this.font, Component.translatable("screen.avatarbending.tab." + TAB_KEYS[tab]),
				tabX[tab] + tabW[tab] / 2, py - 13, Ui.TEXT_GOLD);
		header(g, d);
		tabs[tab].draw(g, mx, my, delta);
	}

	private void header(GuiGraphicsExtractor g, BenderData d) {
		Element e = d.element();
		int accent = Ui.accent(d);
		Ui.sprite(g, Sprites.elementSmall(e), px + 9, py + 8, 16, 16);
		g.text(this.font, Component.translatable(e.translationKey()), px + 30, py + 8, Ui.opaque(Ui.shade(accent, 0.45f)), true);
		Component sub;
		if (e == Element.AVATAR) {
			Element main = d.mainElement();
			sub = main == null || main == Element.AVATAR ? Component.translatable("screen.avatarbending.no_main")
					: Component.translatable("screen.avatarbending.main_element", Component.translatable(main.translationKey()));
		} else {
			sub = Component.translatable("element.avatarbending." + e.id() + ".short");
		}
		g.text(this.font, sub, px + 30, py + 18, Ui.TEXT_DIM, false);

		// bending exp bar
		double exp = d.exp();
		double next = Progression.nextThreshold(d);
		double prev = AbilityInfo.previousThreshold(d);
		int bw = Math.min(130, pw / 2 - 20);
		int bx = px + pw - bw - 10;
		int by = py + 19;
		Component label = next < 0
				? Component.translatable("screen.avatarbending.exp_max", AbilityInfo.fmt(Math.floor(exp)))
				: Component.translatable("screen.avatarbending.exp_next", AbilityInfo.fmt(Math.floor(exp)), AbilityInfo.fmt(next));
		g.text(this.font, label, px + pw - 10 - this.font.width(label), py + 8, Ui.TEXT, false);
		Ui.sprite(g, Sprites.EXP_BACKGROUND, bx, by, bw, 7);
		float f = next < 0 ? 1f : (float) Math.clamp((exp - prev) / Math.max(1, next - prev), 0, 1);
		Ui.spriteClipped(g, Sprites.EXP_FILL, bx + 1, by + 1, bw - 2, 5, 0xFFF0C050, bx + 1, by + 1,
				bx + 1 + Math.round((bw - 2) * f), by + 6);
		g.fill(px + 8, py + 29, px + pw - 8, py + 30, 0xFF6B4A22);
	}

	@Override
	protected boolean contentClicked(double mx, double my, int button) {
		for (int i = 0; i < TAB_KEYS.length; i++) {
			if (i != tab && Ui.inside(mx, my, tabX[i], py - 18, tabW[i], 18)) {
				switchTab(i);
				return true;
			}
		}
		return tabs[tab].click(mx, my, button);
	}

	private void switchTab(int i) {
		ClientSounds.ui("ui.tab");
		tab = i;
		lastTab = i;
		rebuildButtons();
	}

	/** Re-runs the current tab's layout (after data or tab changes that add/remove buttons). */
	void rebuildButtons() {
		buttons.clear();
		tabs[tab].layout(this, cx, cy, cw, ch);
	}

	@Override
	protected boolean contentReleased(double mx, double my, int button) {
		return tabs[tab].release(mx, my, button);
	}

	@Override
	protected boolean contentDragged(double mx, double my, int button) {
		return tabs[tab].drag(mx, my, button);
	}

	@Override
	protected boolean contentKey(KeyEvent event) {
		if (tabs[tab].key(event)) return true;
		if (!event.isEscape() && this.minecraft != null
				&& com.avatarbending.client.input.Keys.SKILL_TREE.matches(event)) {
			onClose();
			return true;
		}
		return false;
	}

	void showTooltip(Component text) {
		tooltip(text);
	}

	void hover(Object key) {
		hovering(key);
	}
}
