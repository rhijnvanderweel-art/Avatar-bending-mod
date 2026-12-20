package com.avatarbending.bender;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.registry.ModAttachments;

/** Lookup and sync helpers for bender data on entities. */
public final class Benders {
	private Benders() {
	}

	/** The bender view of an entity, or null if it cannot bend (players always can; NPC benders register a provider). */
	public static Bender of(Entity entity) {
		if (entity instanceof ServerPlayer p) return new PlayerBender(p);
		if (entity instanceof BenderProvider provider) return provider.bender();
		return null;
	}

	public static BenderData data(ServerPlayer player) {
		return player.getAttachedOrCreate(ModAttachments.BENDER);
	}

	public static RuntimeState runtime(LivingEntity entity) {
		return entity.getAttachedOrCreate(ModAttachments.RUNTIME);
	}

	public static PublicBenderState publicState(Entity entity) {
		return entity.getAttachedOrElse(ModAttachments.PUBLIC, PublicBenderState.EMPTY);
	}

	/** Replaces the public state; Fabric syncs it to every player tracking the entity. */
	public static void setPublic(Entity entity, PublicBenderState state) {
		if (!state.equals(publicState(entity))) entity.setAttached(ModAttachments.PUBLIC, state);
	}

	/**
	 * Re-sends the (mutated) bender data to its owner. Fabric only syncs an attachment when the attached object changes,
	 * and the data is changed in place: so a copy goes in for a moment (that change is sent), then the same object goes
	 * back (sent again, same content), and every reference the caller still holds stays the attached one.
	 */
	public static void syncData(ServerPlayer player) {
		BenderData d = data(player);
		player.setAttached(ModAttachments.BENDER, d.copy());
		player.setAttached(ModAttachments.BENDER, d);
	}

	/** Rebuilds the public state from the private data (after element changes, login, respawn). */
	public static void refreshPublic(ServerPlayer player) {
		BenderData d = data(player);
		RuntimeState r = runtime(player);
		// a Koizilla glows like an avatar in the Avatar State (decisions 126, 138: anyone in an extension's form)
		boolean avatarState = r.avatarStateUntil() > player.level().getGameTime() || com.avatarbending.extension.Extensions.inForm(player);
		setPublic(player, publicState(player).withElement(d.element(), d.blueFire()).withFighting(r.fighting()).withAvatarState(avatarState));
	}

	/** Implemented by NPC entities that bend. */
	public interface BenderProvider {
		Bender bender();
	}
}
