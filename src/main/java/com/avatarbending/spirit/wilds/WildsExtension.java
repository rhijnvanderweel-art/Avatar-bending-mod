package com.avatarbending.spirit.wilds;

import java.util.List;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import com.avatarbending.bender.Bender;
import com.avatarbending.extension.Extension;
import com.avatarbending.spirit.Insanity;
import com.avatarbending.spirit.PeacefulLoot;
import com.avatarbending.spirit.SpiritWilds;
import com.avatarbending.spirit.koh.FaceTheft;
import com.avatarbending.spirit.koh.KohAnswer;
import com.avatarbending.spirit.koh.KohCue;
import com.avatarbending.spirit.koh.KohTalk;
import com.avatarbending.spirit.library.Library;
import com.avatarbending.stones.ElementStones;
import com.avatarbending.talk.Talk;
import com.avatarbending.world.entrance.Entrances;

/**
 * The spirit wilds (decisions 128 to 131) as an extension (decision 138): the second spirit world under the bedrock with
 * its lands and wild spirits, the Fog of Lost Souls and its insanity, Wan Shi Tong's library, Koh, the four element
 * entrances and the Potions of Spirit Passage and Peaceful. A jar without it has none of these: no class, block, item,
 * creature, effect, potion, packet, sound, texture, structure, dimension or word of them.
 */
public final class WildsExtension implements Extension {
	@Override
	public void init() {
		ElementStones.init();
		WildsBlocks.init();
		WildsEffects.init();
		WildsPotions.init();
		WildsEntities.init();
		WildsWorldgen.init();
		PayloadTypeRegistry.clientboundPlay().register(KohCue.TYPE, KohCue.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(KohAnswer.TYPE, KohAnswer.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(KohAnswer.TYPE, (p, ctx) -> KohTalk.answer(ctx.player(), p.id(), p.hit()));
		Talk.speaker("wan_shi_tong", Library::choose);
		Talk.speaker("koh", KohTalk::choose);
		PeacefulLoot.register();
		Library.register();
		Entrances.register();
		// no eating or drinking without a face (decision 128)
		UseItemCallback.EVENT.register((player, level, hand) -> FaceTheft.mayUse(player, player.getItemInHand(hand)));
	}

	@Override
	public void tick(MinecraftServer server) {
		SpiritWilds.tick(server);
		Entrances.tick(server);
		Library.tick(server);
		FaceTheft.tick(server);
		Insanity.tick(server);
	}

	@Override
	public void stopping(MinecraftServer server) {
		Entrances.clear();
	}

	@Override
	public void left(ServerPlayer player) {
		Insanity.forget(player);
		Library.forget(player);
		KohTalk.forget(player);
	}

	@Override
	public void worldTest(MinecraftServer server, List<String> problems) {
		WildsTest.run(server, problems);
	}

	/** Falling through the void under the bedrock leads into the spirit wilds: it does not hurt (decision 128). */
	@Override
	public boolean allowDamage(LivingEntity entity, DamageSource source) {
		return SpiritWilds.allowDamage(entity, source);
	}

	/** The library stands (decision 128) and so do the entrances (decision 131). */
	@Override
	public boolean guards(ServerLevel level, BlockPos pos) {
		return Library.protects(level, pos) || Entrances.protects(level, pos);
	}

	@Override
	public boolean refusesTempBlocks(ServerLevel level, BlockPos pos) {
		return Library.protects(level, pos);
	}

	@Override
	public boolean pinned(Level level, BlockPos pos) {
		return Entrances.protects(level, pos);
	}

	/** On an element entrance's seal, looking straight up, the first slot opens the seal instead (decision 130). */
	@Override
	public boolean press(Bender bender, boolean sub, int slot, boolean sneaking) {
		return !sub && slot == 0 && bender.player() != null && Entrances.tryOpen(bender.player(), bender);
	}

	/** Only one who learned the secret from Koh finds the way to Tui and La (decision 128). */
	@Override
	public String oasisRefusal(ServerPlayer player) {
		return KohTalk.knowsSecret(player) ? null : "message.avatarbending.spirit.no_secret";
	}
}
