package com.avatarbending.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.avatarbending.ability.Abilities;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Advantage;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.SubElement;
import com.avatarbending.sound.BendingSounds;

/**
 * The three scrolls. Right click reads it: the message from the spec appears above the hotbar, and if the reader is
 * fit for the technique they learn it and the scroll is used up.
 * <ul>
 * <li>Bloodbending (Hama's scroll): water benders who have unlocked every water ability.</li>
 * <li>Firebending (from the Fire Temple): avatars who chose Fire 8 (Inferno Blast); teaches the sun advantage (the
 * avatar's one extra advantage).</li>
 * <li>Lightning: fire benders who have unlocked every fire ability.</li>
 * </ul>
 */
public class ScrollItem extends Item {
	public enum Kind {
		BLOODBENDING, FIREBENDING, LIGHTNING
	}

	private final Kind kind;

	public ScrollItem(Kind kind, Properties properties) {
		super(properties);
		this.kind = kind;
	}

	public Kind kind() {
		return kind;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		ItemStack stack = player.getItemInHand(hand);
		BenderData d = Benders.data(p);
		String result = switch (kind) {
			case BLOODBENDING -> bloodbending(d);
			case FIREBENDING -> firebending(d);
			case LIGHTNING -> lightning(d);
		};
		boolean learned = result.endsWith(".learned");
		p.sendOverlayMessage(Component.translatable("message.avatarbending.scroll." + result));
		AnimationSync.play(p, "common/read_scroll");
		if (!learned) {
			BendingSounds.play(p, "item.scroll_fail");
			return InteractionResult.SUCCESS;
		}
		BendingSounds.play(p, "item.scroll_learn");
		Benders.syncData(p);
		Benders.refreshPublic(p);
		Achievements.fire(p, Achievements.SCROLL_LEARNED);
		if (kind == Kind.LIGHTNING) Achievements.fire(p, Achievements.LIGHTNING_LEARNED);
		if (!p.isCreative()) stack.shrink(1);
		return InteractionResult.SUCCESS;
	}

	/** Water benders who mastered water only. */
	private static String bloodbending(BenderData d) {
		if (d.element() == null) return "blood.confused";
		if (d.element() != Element.WATER) return "blood.not_fit";
		if (d.hasSub(SubElement.BLOOD)) return "blood.known";
		if (!Progression.isMaster(d)) return "blood.not_master";
		d.subElements().add(SubElement.BLOOD);
		return "blood.learned";
	}

	/** Avatars who chose Fire 8 learn the sun advantage (their one extra advantage). */
	private static String firebending(BenderData d) {
		if (d.element() != Element.AVATAR || !Abilities.INFERNO_BLAST.id().equals(d.avatarChoice(7))) return "fire.not_fit";
		if (d.mainElement() == Element.FIRE || d.learnedAdvantages().contains(Advantage.SUN)) return "fire.known";
		String block = d.extraAdvantageBlock();
		if (block != null) return "fire." + block;
		d.learnedAdvantages().add(Advantage.SUN);
		return "fire.learned";
	}

	/** Fire benders who mastered fire only. */
	private static String lightning(BenderData d) {
		if (d.element() != Element.FIRE) return "lightning.not_fire";
		if (d.hasSub(SubElement.LIGHTNING)) return "lightning.known";
		if (!Progression.isMaster(d)) return "lightning.not_master";
		d.subElements().add(SubElement.LIGHTNING);
		return "lightning.learned";
	}
}
