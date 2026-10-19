package com.avatarbending.bender;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.registry.ModAttachments;

/** A player as a bender. Thin view over the player's attachments; create freely, it holds no state of its own. */
public record PlayerBender(ServerPlayer serverPlayer) implements Bender {
	@Override
	public LivingEntity entity() {
		return serverPlayer;
	}

	@Override
	public ServerPlayer player() {
		return serverPlayer;
	}

	public BenderData data() {
		return serverPlayer.getAttachedOrCreate(ModAttachments.BENDER);
	}

	@Override
	public Element element() {
		return data().element();
	}

	@Override
	public Element mainElement() {
		return data().mainElement();
	}

	@Override
	public boolean blueFire() {
		return data().blueFire();
	}

	@Override
	public RuntimeState runtime() {
		return serverPlayer.getAttachedOrCreate(ModAttachments.RUNTIME);
	}

	@Override
	public boolean hasAdvantage(Advantage advantage) {
		BenderData d = data();
		Element e = d.element();
		if (e == null) return false;
		if (e == advantage.owner()) return true;
		if (e == Element.AVATAR) return d.mainElement() == advantage.owner() || d.learnedAdvantages().contains(advantage);
		return false;
	}

	@Override
	public boolean hasSub(SubElement sub) {
		return data().hasSub(sub);
	}

	@Override
	public boolean inAvatarState() {
		return serverPlayer.getAttachedOrElse(ModAttachments.PUBLIC, PublicBenderState.EMPTY).avatarState();
	}

	@Override
	public boolean ignoresWaterSource() {
		return false;
	}

	@Override
	public boolean earnsExp() {
		return true;
	}
}
