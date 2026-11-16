package com.avatarbending.spirit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.avatar.AvatarMoves;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.block.StatueBlock;
import com.avatarbending.block.StatueBlockEntity;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TimeConditions;
import com.avatarbending.world.sanctuary.Statues;

/**
 * When the spirits of past Avatars come (decision 115). Roku: in a Fire Temple with a second floor, at sunset
 * ({@code spirit.avatars.rokuFrom} to {@code rokuTo}), when an avatar who does not know fire's full potential stands within
 * {@code searchRadius} of his statue, the sun through the window lights the gem on his brow ({@code gemTicks}, with a
 * sunbeam), and after {@code gemLeadTicks} his spirit steps out of the statue. Kyoshi: at midnight ({@code kyoshiFrom}
 * to {@code kyoshiTo}), by her statue on Kyoshi Island, for an avatar who does not know earth's full potential. Each
 * comes once per window for each avatar. Only avatars see them; talking to one teaches its element's full potential.
 */
public final class AvatarSpirits {
	/** The spirit each avatar has with them now, per variant (entity UUID). */
	private static final Map<String, UUID> ACTIVE = new HashMap<>();
	/** The day each avatar last met each spirit, so it comes once a window. */
	private static final Map<String, Long> MET = new HashMap<>();

	private AvatarSpirits() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("spirit.avatars");
	}

	private static String key(UUID player, int variant) {
		return player + "/" + variant;
	}

	/** Once a second: checks every avatar near a statue at the right time. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) return;
		ConfigTree.Section c = cfg();
		for (ServerLevel level : server.getAllLevels()) {
			long time = TimeConditions.timeOfDay(level);
			boolean sunset = time >= c.i("rokuFrom") && time <= c.i("rokuTo");
			boolean midnight = time >= c.i("kyoshiFrom") && time <= c.i("kyoshiTo");
			if (!sunset && !midnight) continue;
			// which window this is: game time minus the time of day only changes from one day to the next
			long day = Math.floorDiv(level.getGameTime() - time, 24000L);
			for (ServerPlayer p : level.players()) {
				BenderData d = Benders.data(p);
				if (d.element() != Element.AVATAR || p.isSpectator()) continue;
				if (sunset && !d.hasFullPotential(Element.FIRE)) visit(level, p, AvatarSpirit.ROKU, "roku_temple", day, c);
				if (midnight && !d.hasFullPotential(Element.EARTH)) visit(level, p, AvatarSpirit.KYOSHI, "kyoshi_island", day, c);
			}
		}
	}

	private static void visit(ServerLevel level, ServerPlayer p, int variant, String statueId, long day, ConfigTree.Section c) {
		String key = key(p.getUUID(), variant);
		Long met = MET.get(key);
		if (met != null && met == day) return;
		UUID active = ACTIVE.get(key);
		if (active != null && level.getEntity(active) instanceof AvatarSpirit) return;
		List<StatueBlockEntity> statues = Statues.near(level, p.blockPosition(), c.i("searchRadius"));
		StatueBlockEntity statue = statues.stream().filter(s -> statueId.equals(s.statue())).findFirst().orElse(null);
		if (statue == null) return;
		MET.put(key, day);
		BlockPos at = statue.getBlockPos();
		Direction facing = statue.getBlockState().getValue(StatueBlock.FACING);
		Vec3 front = new Vec3(facing.getStepX(), 0, facing.getStepZ());
		if (variant == AvatarSpirit.ROKU) {
			// the setting sun strikes the gem through the window, then Roku steps out
			statue.light(c.i("gemTicks"));
			Vec3 gem = Vec3.atBottomCenterOf(at).add(0, c.d("gemHeight"), 0).add(front.scale(0.3));
			Fx.send(level, "spirit.sunbeam", gem, front, (float) c.d("sunbeamLength"), 0xFFB347);
			BendingSounds.play(level, gem, "spirit.gem_shine", 1f);
		} else {
			Fx.send(level, "spirit.kyoshi_mist", Vec3.atBottomCenterOf(at).add(front.scale(c.d("kyoshiFront"))), front, 1f, 0x9FE8B0);
		}
		Scheduler.later(variant == AvatarSpirit.ROKU ? c.i("gemLeadTicks") : 20, () -> {
			if (p.isRemoved() || p.level() != level) return;
			AvatarSpirit spirit = ModEntities.AVATAR_SPIRIT.create(level, EntitySpawnReason.TRIGGERED);
			if (spirit == null) return;
			double out = variant == AvatarSpirit.ROKU ? c.d("rokuFront") : c.d("kyoshiFront");
			Vec3 pos = Vec3.atBottomCenterOf(at).add(front.scale(out)).add(0, 0.2, 0);
			spirit.setPos(pos.x, pos.y, pos.z);
			spirit.setup(variant, p.getUUID(), c.i("lifeTicks"));
			level.addFreshEntity(spirit);
			ACTIVE.put(key, spirit.getUUID());
			Fx.send(level, "spirit.avatar_appear", pos.add(0, 1, 0), Vec3.ZERO, 1f, variant == AvatarSpirit.ROKU ? 0xFF9A4D : 0x9FE8B0);
			BendingSounds.play(level, pos, "spirit.avatar_appear", 1f);
			p.sendOverlayMessage(Component.translatable("message.avatarbending.avatar_spirit." + (variant == AvatarSpirit.ROKU ? "roku" : "kyoshi")));
		});
	}

	/** An avatar right clicks a spirit: it speaks and, for the avatar it came for, teaches its element's potential. */
	public static void talk(ServerPlayer p, AvatarSpirit spirit) {
		if (Benders.data(p).element() != Element.AVATAR) return;
		String state;
		if (!p.getUUID().equals(spirit.student())) state = "stranger";
		else state = AvatarMoves.teach(p, spirit.element()) ? "teach" : "known";
		ServerNet.send(p, new Payloads.OpenScreen("spirit_dialogue", List.of(String.valueOf(spirit.variant() + 2), state)));
		if (!"stranger".equals(state)) {
			// they stay a little while after speaking, then fade
			int linger = cfg().i("lingerTicks");
			Scheduler.later(linger, () -> {
				if (!spirit.isRemoved() && spirit.level() instanceof ServerLevel level) fade(level, spirit);
			});
		}
	}

	/** The spirit fades away. */
	public static void fade(ServerLevel level, AvatarSpirit spirit) {
		if (spirit.isRemoved()) return;
		Fx.send(level, "spirit.avatar_fade", spirit.position().add(0, 1, 0), Vec3.ZERO, 1f, spirit.variant() == AvatarSpirit.ROKU ? 0xFF9A4D : 0x9FE8B0);
		BendingSounds.play(level, spirit.position(), "spirit.avatar_fade", 1f);
		spirit.discard();
	}

	public static void forget(UUID player) {
		ACTIVE.remove(key(player, AvatarSpirit.ROKU));
		ACTIVE.remove(key(player, AvatarSpirit.KYOSHI));
	}

	public static void clear() {
		ACTIVE.clear();
		MET.clear();
	}
}
