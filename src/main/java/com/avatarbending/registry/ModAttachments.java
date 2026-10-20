package com.avatarbending.registry;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.bender.RuntimeState;
import com.avatarbending.spirit.SpiritWorld;
import com.avatarbending.util.Codecs;

/** Per-entity data. Everything about a bender is stored on the player (or NPC), never on the world. */
public final class ModAttachments {
	/** Learned things: element, exp, unlocks, layout, keys, advantages. Saved, kept on death, synced to the owner only. */
	public static final AttachmentType<BenderData> BENDER = AttachmentRegistry.create(AvatarBending.id("bender"),
			builder -> builder
					.persistent(BenderData.CODEC)
					.copyOnDeath()
					.initializer(BenderData::new)
					.syncWith(Codecs.viaNbt(BenderData.CODEC), AttachmentSyncPredicate.targetOnly()));

	/** Stamina, cooldowns, fighting mode, selected slot. Saved and kept on death; synced with our own small packets. */
	public static final AttachmentType<RuntimeState> RUNTIME = AttachmentRegistry.create(AvatarBending.id("runtime"),
			builder -> builder
					.persistent(RuntimeState.CODEC)
					.copyOnDeath()
					.initializer(RuntimeState::new));

	/** What other players need to render this bender. Not saved; synced to everyone tracking the entity. */
	public static final AttachmentType<PublicBenderState> PUBLIC = AttachmentRegistry.create(AvatarBending.id("public"),
			builder -> builder
					.initializer(() -> PublicBenderState.EMPTY)
					.syncWith(Codecs.viaNbt(PublicBenderState.CODEC), AttachmentSyncPredicate.all()));

	/** Where a player inside the Spirit World goes back to when leaving. Saved; not kept on death (death leaves the Spirit World). */
	public static final AttachmentType<SpiritWorld.Return> SPIRIT_RETURN = AttachmentRegistry.create(AvatarBending.id("spirit_return"),
			builder -> builder.persistent(SpiritWorld.Return.CODEC));

	private ModAttachments() {
	}

	public static void init() {
	}
}
