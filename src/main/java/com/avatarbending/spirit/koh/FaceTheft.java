package com.avatarbending.spirit.koh;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.sound.BendingSounds;

/**
 * What Koh does to whoever shows him emotion (decision 128): he takes their face. For {@code koh.facelessSeconds}
 * (or until they beat him in a fight) their face is smooth skin with nothing on it (the public visual
 * {@link #VISUAL}, drawn on their head for everyone by the client's FacelessLayer), they are blind and they cannot eat
 * or drink: they have no mouth. The time it ends is kept with the player ({@link #STAT}, in game time), so leaving
 * and coming back does not end it.
 */
public final class FaceTheft {
	public static final String STAT = "koh.faceless_until";
	public static final String VISUAL = "koh.faceless";

	private FaceTheft() {
	}

	public static boolean faceless(ServerPlayer p) {
		return Benders.data(p).stat(STAT) > p.level().getGameTime();
	}

	/** Koh takes {@code p}'s face (decision 131: never a creative player's). */
	public static void take(ServerPlayer p) {
		if (p.isCreative()) return;
		long until = p.level().getGameTime() + BendingConfig.get().i("koh.facelessSeconds") * 20L;
		Benders.data(p).setStat(STAT, until);
		Benders.syncData(p);
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 1));
		p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false, true));
		p.sendSystemMessage(Component.translatable("message.avatarbending.koh.face_taken").withStyle(ChatFormatting.DARK_RED));
		Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.KOH_FACE_TAKEN);
	}

	/** Gives {@code p} their face back (the time ran out, or they beat Koh). */
	public static void restore(ServerPlayer p) {
		if (Benders.data(p).stat(STAT) <= 0) return;
		Benders.data(p).setStat(STAT, 0);
		Benders.syncData(p);
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 0));
		p.removeEffect(MobEffects.BLINDNESS);
		p.sendSystemMessage(Component.translatable("message.avatarbending.koh.face_back").withStyle(ChatFormatting.GRAY));
		BendingSounds.play(p, "koh.face_back", 1f);
	}

	/** Once a second: the blindness lasts as long as the theft, and the face comes back when its time is up. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			double until = Benders.data(p).stat(STAT);
			if (until <= 0) continue;
			// decision 131: a face is never kept from someone in creative
			if (until <= p.level().getGameTime() || p.isCreative()) {
				restore(p);
				continue;
			}
			p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, false, true));
			if (Benders.publicState(p).visual(VISUAL) == 0) Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 1));
		}
	}

	/** No eating or drinking without a mouth (UseItemCallback, on both sides; the client knows by the public visual). */
	public static InteractionResult mayUse(Player player, ItemStack stack) {
		if (!stack.has(DataComponents.CONSUMABLE) || Benders.publicState(player).visual(VISUAL) == 0) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("message.avatarbending.koh.no_mouth"));
		return InteractionResult.FAIL;
	}
}
