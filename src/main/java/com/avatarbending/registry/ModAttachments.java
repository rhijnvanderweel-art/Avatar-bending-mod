package com.avatarbending.registry;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.GameType;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.blood.PossessionData;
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

	/**
	 * The level a player was last in (decision 138), so that a jar without that level (another edition's jar wrote the
	 * save) sends them to their respawn point (`world/LostLevel`). Saved, kept on death.
	 */
	public static final AttachmentType<Identifier> LAST_LEVEL = AttachmentRegistry.create(AvatarBending.id("last_level"),
			builder -> builder.persistent(Identifier.CODEC).copyOnDeath());

	/** Where a player inside the Spirit World goes back to when leaving. Saved; not kept on death (death leaves the Spirit World). */
	public static final AttachmentType<SpiritWorld.Return> SPIRIT_RETURN = AttachmentRegistry.create(AvatarBending.id("spirit_return"),
			builder -> builder.persistent(SpiritWorld.Return.CODEC));

	/** Puppet Master possession: the possessor's own things and home while they are in another body. Saved, not kept on death. */
	public static final AttachmentType<PossessionData.Backup> POSSESSION_BACKUP = AttachmentRegistry.create(AvatarBending.id("possession_backup"),
			builder -> builder.persistent(PossessionData.Backup.CODEC));

	/** Puppet Master possession: the game mode a possessed player goes back to. Saved, so a crash cannot leave them a spectator. */
	public static final AttachmentType<GameType> POSSESSED_MODE = AttachmentRegistry.create(AvatarBending.id("possessed_mode"),
			builder -> builder.persistent(GameType.CODEC));

	/** Puppet Master possession: how the possessor looks to everyone. Not saved; synced to everyone tracking them. */
	public static final AttachmentType<PossessionData.Disguise> DISGUISE = AttachmentRegistry.create(AvatarBending.id("disguise"),
			builder -> builder.syncWith(Codecs.viaNbt(PossessionData.Disguise.CODEC), AttachmentSyncPredicate.all()));

	private ModAttachments() {
	}

	public static void init() {
	}
}
