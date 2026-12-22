package com.avatarbending.client.hud;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Symbols;
import com.avatarbending.client.gui.Ui;

/** "Ability unlocked!" / "Avatar slot available" toast with the ability symbol. Its sounds are played by Feedback. */
public final class UnlockToast implements Toast {
	private static final long DISPLAY_MS = 5000;
	private final Component title;
	private final Component body;
	private final Identifier icon;
	private final int titleColor;
	private Toast.Visibility visibility = Toast.Visibility.HIDE;

	public UnlockToast(Component title, Component body, Identifier icon, int accentRgb) {
		this.title = title;
		this.body = body;
		this.icon = icon;
		this.titleColor = Ui.opaque(Ui.shade(accentRgb, 0.45f));
	}

	@Override
	public Toast.Visibility getWantedVisibility() {
		return visibility;
	}

	@Override
	public void update(ToastManager manager, long fullyVisibleForMs) {
		visibility = fullyVisibleForMs >= DISPLAY_MS * manager.getNotificationDisplayTimeMultiplier()
				? Toast.Visibility.HIDE : Toast.Visibility.SHOW;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, Font font, long fullyVisibleForMs) {
		Ui.sprite(g, Sprites.TOAST_UNLOCK, 0, 0, width(), height());
		Symbols.draw(g, icon, 8, 8, 16, 16);
		List<FormattedCharSequence> lines = font.split(body, width() - 36);
		if (lines.size() <= 1) {
			g.text(font, title, 30, 7, titleColor, false);
			if (!lines.isEmpty()) g.text(font, lines.getFirst(), 30, 18, 0xFFFFFFFF, false);
		} else {
			g.text(font, title, 30, 3, titleColor, false);
			g.text(font, lines.get(0), 30, 13, 0xFFFFFFFF, false);
			g.text(font, lines.get(1), 30, 22, 0xFFFFFFFF, false);
		}
	}
}
