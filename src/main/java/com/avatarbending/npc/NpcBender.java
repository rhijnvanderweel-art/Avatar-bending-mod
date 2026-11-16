package com.avatarbending.npc;

import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Advantage;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.RuntimeState;
import com.avatarbending.bender.SubElement;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModAttachments;

/**
 * An NPC bender as the ability framework sees it: its element, its own stamina and cooldowns (same rules as players),
 * no advantages, no avatar state, no bending exp; only Hama (blood) and Iroh (lightning) know a sub-element. Always "in
 * fighting mode". Water benders carry their own water (config {@code npc.waterIgnoresSource}).
 */
public final class NpcBender implements Bender {
	private final BenderNpc npc;

	NpcBender(BenderNpc npc) {
		this.npc = npc;
	}

	@Override
	public LivingEntity entity() {
		return npc;
	}

	public BenderNpc npc() {
		return npc;
	}

	@Override
	public Element element() {
		return npc.variant().element();
	}

	@Override
	public Element mainElement() {
		return element();
	}

	@Override
	public boolean blueFire() {
		return npc.blueFire();
	}

	@Override
	public RuntimeState runtime() {
		return npc.getAttachedOrCreate(ModAttachments.RUNTIME);
	}

	@Override
	public boolean hasAdvantage(Advantage advantage) {
		return false;
	}

	@Override
	public boolean hasSub(SubElement sub) {
		return sub != null && npc.variant().sub() == sub;
	}

	/** Hama has bloodbent for so long that she no longer waits for the full moon. */
	@Override
	public boolean bloodbendsAnytime() {
		return npc.variant() == NpcVariant.HAMA;
	}

	/** The share of a player's damage its bending deals (the characters and the tribe have their own). */
	public float damageMultiplier() {
		if (npc.variant().resident()) return npc.character().f("damageMultiplier");
		return BendingConfig.get().f("npc.damageMultiplier");
	}

	@Override
	public boolean inAvatarState() {
		return false;
	}

	@Override
	public boolean ignoresWaterSource() {
		return element() == Element.WATER && BendingConfig.get().b("npc.waterIgnoresSource");
	}

	@Override
	public boolean earnsExp() {
		return false;
	}

	@Override
	public boolean fighting() {
		return true;
	}
}
