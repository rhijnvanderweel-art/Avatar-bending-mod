package com.avatarbending.world.sanctuary;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.avatar.AvatarMoves;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.block.StatueBlock;
import com.avatarbending.block.StatueBlockEntity;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.Scheduler;

/**
 * The sanctuary under the air temple (decision 115). Every statue's pedestal has a plaque to read. When an avatar who
 * does not yet know air's full potential has read the plaque of every statue in the air section (in one visit), the
 * air Avatars wake: their eyes light up, wind bursts out of the statues, and after {@code burstTicks} everyone within
 * {@code blackoutRadius} blacks out for {@code blackoutTicks}. When the avatar comes to, they know air's full
 * potential. The statues of the other sections only tell their story: fire's potential comes from Roku in the Fire
 * Temple, earth's from Kyoshi on her island, water's from Tui and La.
 */
public final class Sanctuary {
	/** The air statues each player has read on this visit. */
	private static final Map<UUID, Set<String>> READ = new HashMap<>();
	/** Players the statues are waking for right now (so it cannot start twice). */
	private static final Set<UUID> WAKING = new HashSet<>();

	private Sanctuary() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("world.sanctuary");
	}

	/** A player reads the plaque of a statue's pedestal. */
	public static void read(ServerPlayer p, BlockPos pedestal, String statue) {
		Statues.Info info = Statues.get(statue);
		ServerLevel level = p.level();
		if (info == null) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.statue.worn"));
			return;
		}
		p.sendSystemMessage(Component.translatable("statue.avatarbending." + statue).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		p.sendSystemMessage(Component.translatable("statue.avatarbending." + statue + ".description").withStyle(ChatFormatting.GRAY));
		BendingSounds.play(level, Vec3.atCenterOf(pedestal), "block.statue_pedestal.read", 1f);
		if (info.glow() != Statues.Glow.EYES || WAKING.contains(p.getUUID())) return;
		BenderData d = Benders.data(p);
		if (d.element() != Element.AVATAR || d.hasFullPotential(Element.AIR)) return;
		List<StatueBlockEntity> air = Statues.near(level, pedestal, cfg().i("trialRadius")).stream()
				.filter(s -> {
					Statues.Info i = Statues.get(s.statue());
					return i != null && i.glow() == Statues.Glow.EYES;
				}).toList();
		Set<String> needed = new HashSet<>();
		for (StatueBlockEntity s : air) needed.add(s.statue());
		Set<String> read = READ.computeIfAbsent(p.getUUID(), k -> new HashSet<>());
		read.add(statue);
		read.retainAll(needed);
		if (needed.isEmpty() || !read.containsAll(needed)) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.sanctuary.progress", read.size(), needed.size()));
			return;
		}
		wake(p, air);
	}

	/** The air Avatars wake for {@code p}. */
	private static void wake(ServerPlayer p, List<StatueBlockEntity> statues) {
		ConfigTree.Section c = cfg();
		ServerLevel level = p.level();
		UUID id = p.getUUID();
		WAKING.add(id);
		READ.remove(id);
		Vec3 centre = Vec3.ZERO;
		for (StatueBlockEntity s : statues) {
			s.light(c.i("statueGlowTicks"));
			Direction facing = s.getBlockState().getValue(StatueBlock.FACING);
			Vec3 head = Vec3.atBottomCenterOf(s.getBlockPos()).add(0, c.d("statueHeadHeight"), 0);
			Fx.send(level, "sanctuary.air_burst", head, new Vec3(facing.getStepX(), 0, facing.getStepZ()), 1f, 0xE8F4FF);
			centre = centre.add(head);
		}
		centre = centre.scale(1.0 / Math.max(1, statues.size()));
		BendingSounds.play(level, centre, "sanctuary.awaken", 1.5f);
		Vec3 at = centre;
		Scheduler.later(c.i("burstTicks"), () -> {
			// everyone in the room blacks out, the avatar too
			double r = c.d("blackoutRadius");
			// a blackout counts as a cutscene: nobody in it can be hurt (decision 118)
			for (ServerPlayer other : level.getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(r))) {
				ServerNet.send(other, new Payloads.Fx("sanctuary.blackout", at.x, at.y, at.z, c.i("blackoutTicks"), 0, 0, 1, 0, 0));
				CutsceneGuard.protect(other, c.i("blackoutTicks"));
			}
			if (p.level() == level && p.position().distanceTo(at) > r) {
				ServerNet.send(p, new Payloads.Fx("sanctuary.blackout", at.x, at.y, at.z, c.i("blackoutTicks"), 0, 0, 1, 0, 0));
				CutsceneGuard.protect(p, c.i("blackoutTicks"));
			}
			BendingSounds.play(level, at, "sanctuary.blackout", 1.5f);
			Scheduler.later(c.i("blackoutTicks"), () -> {
				WAKING.remove(id);
				if (!p.isRemoved()) AvatarMoves.teach(p, Element.AIR);
			});
		});
	}

	/** Forgets a player who left. */
	public static void forget(UUID player) {
		READ.remove(player);
		WAKING.remove(player);
	}

	public static void clear() {
		READ.clear();
		WAKING.clear();
	}
}
