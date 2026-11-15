package com.avatarbending.ability.koizilla;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.sound.BendingSounds;

/**
 * The Koizilla's fifth move (decision 128): its water form, a toggle. Switched on, the giant pours itself into a mass
 * of living water ({@link Koizilla#toWater}); the mouse wheel makes the water bigger or smaller while it lasts; switched
 * off where the sky is open, the water swells and the giant rises out of it again ({@link Koizilla#fromWater}), and
 * this ends once it has risen. Three quick sneaks end the whole form, as they do for the giant.
 */
final class KoizillaWaterForm extends ActiveAbility {
	KoizillaWaterForm(Bender bender) {
		super(bender, Abilities.KOI_WATER);
	}

	@Override
	protected void onStart() {
		ServerPlayer p = bender.player();
		if (p == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (Koizilla.water(p) != null) {
			// already water (the toggle was lost): this press asks for the giant back
			back(p);
			finish(EndReason.FINISHED);
			return;
		}
		if (!Koizilla.toWater(p)) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		fired(true);
	}

	@Override
	protected void onTick() {
		// the giant has risen again, or the form ended
		if (age > 2 && Koizilla.water(entity()) == null) finish(EndReason.FINISHED);
	}

	@Override
	protected void onToggleOff() {
		ServerPlayer p = bender.player();
		if (p == null) {
			finish(EndReason.TOGGLED_OFF);
			return;
		}
		back(p);
	}

	private static void back(ServerPlayer p) {
		String why = Koizilla.fromWater(p);
		if (why != null) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.koizilla." + why));
			BendingSounds.play(p, "fail.generic");
		}
	}

	@Override
	protected void onInput(InputAction action) {
		ServerPlayer p = bender.player();
		if (p == null) return;
		switch (action) {
			case SNEAK -> Koizilla.sneak(p);
			case SCROLL_UP -> Koizilla.resizeWater(p, 1);
			case SCROLL_DOWN -> Koizilla.resizeWater(p, -1);
			default -> {
			}
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		startCooldown();
	}
}
