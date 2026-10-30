package com.avatarbending.world.raid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;
import com.avatarbending.sound.BendingSounds;

/**
 * Fire Nation raids (decision 115). A player who drinks the Fire Nation revenge potion among the Air Nomads of an air
 * temple or the Kyoshi Warriors of Kyoshi Island calls the Fire Nation down on them: {@code world.raid.waves} waves of
 * soldiers come in from {@code spawnDistance} blocks away, a boss bar counts them down for the players nearby, and the
 * nomads or warriors fight back. When the last wave falls, every player who stood with them gets {@code rewardExp}
 * bending exp and maps to Hama's village, Iroh's tea camp and the other sanctuary of the two (Kyoshi Island after an
 * air temple raid, an air temple after a Kyoshi Island raid). If every player leaves for {@code abandonTicks}, or it
 * takes longer than {@code maxTicks}, the soldiers withdraw from the raid (those still alive stay and fight).
 * Raids are not saved: a server restart ends them.
 */
public final class FireNationRaid {
	public enum Place {
		AIR_TEMPLE, KYOSHI_ISLAND
	}

	private static final class Raid {
		final ServerLevel level;
		final Vec3 centre;
		final Place place;
		final ServerBossEvent bar;
		final List<UUID> soldiers = new ArrayList<>();
		final Set<UUID> heroes = new HashSet<>();
		final long started;
		int wave;
		int waveSize;
		long lastPlayer;
		long nextWaveAt = -1;

		Raid(ServerLevel level, Vec3 centre, Place place) {
			this.level = level;
			this.centre = centre;
			this.place = place;
			this.started = level.getGameTime();
			this.lastPlayer = started;
			this.bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable("raid.avatarbending.title"), BossEvent.BossBarColor.RED,
					BossEvent.BossBarOverlay.NOTCHED_10);
		}
	}

	private static final List<Raid> RAIDS = new ArrayList<>();

	private FireNationRaid() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("world.raid");
	}

	/** A player drinks the revenge potion: starts a raid if they are among the nomads or the warriors. */
	public static boolean start(ServerPlayer p) {
		ConfigTree.Section c = cfg();
		ServerLevel level = p.level();
		double check = c.d("checkRadius");
		List<BenderNpc> folk = level.getEntitiesOfClass(BenderNpc.class, p.getBoundingBox().inflate(check),
				n -> n.isAlive() && (n.variant() == NpcVariant.AIR_NOMAD || n.variant() == NpcVariant.KYOSHI_WARRIOR));
		if (folk.isEmpty()) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.raid.wrong_place"));
			return false;
		}
		for (Raid r : RAIDS) {
			if (r.level == level && r.centre.distanceTo(p.position()) < c.d("radius") * 2) {
				p.sendOverlayMessage(Component.translatable("message.avatarbending.raid.already"));
				return false;
			}
		}
		Place place = folk.getFirst().variant() == NpcVariant.AIR_NOMAD ? Place.AIR_TEMPLE : Place.KYOSHI_ISLAND;
		Vec3 centre = Vec3.ZERO;
		for (BenderNpc n : folk) centre = centre.add(n.position());
		centre = centre.scale(1.0 / folk.size());
		Raid raid = new Raid(level, centre, place);
		RAIDS.add(raid);
		tell(raid, Component.translatable("message.avatarbending.raid.start").withStyle(ChatFormatting.RED));
		BendingSounds.play(level, centre, "raid.horn", 3f);
		nextWave(raid);
		return true;
	}

	private static void nextWave(Raid raid) {
		ConfigTree.Section c = cfg();
		raid.wave++;
		raid.nextWaveAt = -1;
		int count = c.i("baseSoldiers") + c.i("soldiersPerWave") * (raid.wave - 1);
		raid.waveSize = count;
		for (int k = 0; k < count; k++) {
			double a = raid.level.getRandom().nextDouble() * Math.PI * 2;
			double d = c.d("spawnDistance") * (0.85 + raid.level.getRandom().nextDouble() * 0.3);
			int x = (int) Math.floor(raid.centre.x + Math.cos(a) * d), z = (int) Math.floor(raid.centre.z + Math.sin(a) * d);
			int y = raid.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BenderNpc soldier = Npcs.TYPES.get(NpcVariant.SOLDIER).create(raid.level, EntitySpawnReason.EVENT);
			if (soldier == null) continue;
			soldier.snapTo(x + 0.5, y, z + 0.5, (float) Math.toDegrees(Math.atan2(-Math.cos(a), Math.sin(a))), 0f);
			soldier.setPersistenceRequired();
			raid.level.addFreshEntity(soldier);
			raid.soldiers.add(soldier.getUUID());
		}
		raid.bar.setName(Component.translatable("raid.avatarbending.wave", raid.wave, c.i("waves")));
		raid.bar.setProgress(1f);
		tell(raid, Component.translatable("message.avatarbending.raid.wave", raid.wave, c.i("waves")).withStyle(ChatFormatting.GOLD));
		BendingSounds.play(raid.level, raid.centre, "raid.horn", 3f);
	}

	/** Once a second: the soldiers left, who fights whom, the players around, and how the raid stands. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0 || RAIDS.isEmpty()) return;
		ConfigTree.Section c = cfg();
		Iterator<Raid> it = RAIDS.iterator();
		while (it.hasNext()) {
			Raid raid = it.next();
			ServerLevel level = raid.level;
			long now = level.getGameTime();
			double r = c.d("radius");
			List<LivingEntity> soldiers = new ArrayList<>();
			raid.soldiers.removeIf(id -> {
				Entity e = level.getEntity(id);
				if (e instanceof LivingEntity le && le.isAlive()) {
					soldiers.add(le);
					return false;
				}
				return true;
			});
			boolean anyone = false;
			for (ServerPlayer p : level.players()) {
				boolean near = !p.isSpectator() && p.position().distanceTo(raid.centre) < r;
				if (near) {
					anyone = true;
					raid.heroes.add(p.getUUID());
					if (!raid.bar.getPlayers().contains(p)) raid.bar.addPlayer(p);
				} else if (raid.bar.getPlayers().contains(p)) {
					raid.bar.removePlayer(p);
				}
			}
			if (anyone) raid.lastPlayer = now;
			if (now - raid.lastPlayer > c.i("abandonTicks") || now - raid.started > c.i("maxTicks")) {
				finish(raid, false);
				it.remove();
				continue;
			}
			// the nomads or warriors fight back; the soldiers go for whoever is nearest
			AABB area = new AABB(raid.centre, raid.centre).inflate(r);
			for (BenderNpc folk : level.getEntitiesOfClass(BenderNpc.class, area,
					n -> n.isAlive() && (n.variant() == NpcVariant.AIR_NOMAD || n.variant() == NpcVariant.KYOSHI_WARRIOR))) {
				if (folk.getTarget() == null || !folk.getTarget().isAlive()) folk.setTarget(nearest(folk, soldiers, c.d("fightRange")));
			}
			for (LivingEntity s : soldiers) {
				if (s instanceof BenderNpc soldier && (soldier.getTarget() == null || !soldier.getTarget().isAlive())) {
					List<LivingEntity> foes = new ArrayList<>(level.getEntitiesOfClass(BenderNpc.class, s.getBoundingBox().inflate(c.d("fightRange")),
							n -> n.isAlive() && (n.variant() == NpcVariant.AIR_NOMAD || n.variant() == NpcVariant.KYOSHI_WARRIOR)));
					for (ServerPlayer p : level.players()) {
						if (!p.isSpectator() && !p.isCreative() && p.distanceTo(s) < c.d("fightRange")) foes.add(p);
					}
					LivingEntity foe = nearest(s, foes, c.d("fightRange"));
					if (foe != null) soldier.setTarget(foe);
					else soldier.getNavigation().moveTo(raid.centre.x, raid.centre.y, raid.centre.z, 1.0);
				}
			}
			raid.bar.setProgress(raid.waveSize <= 0 ? 0f : Math.max(0f, Math.min(1f, soldiers.size() / (float) raid.waveSize)));
			if (soldiers.isEmpty()) {
				if (raid.wave >= c.i("waves")) {
					finish(raid, true);
					it.remove();
				} else if (raid.nextWaveAt < 0) {
					raid.nextWaveAt = now + c.i("waveDelayTicks");
					tell(raid, Component.translatable("message.avatarbending.raid.cleared", raid.wave).withStyle(ChatFormatting.YELLOW));
				} else if (now >= raid.nextWaveAt) {
					nextWave(raid);
				}
			}
		}
	}

	private static LivingEntity nearest(LivingEntity from, List<? extends LivingEntity> among, double range) {
		LivingEntity best = null;
		double bestD = range * range;
		for (LivingEntity e : among) {
			double d = e.distanceToSqr(from);
			if (d < bestD) {
				bestD = d;
				best = e;
			}
		}
		return best;
	}

	private static void finish(Raid raid, boolean won) {
		raid.bar.removeAllPlayers();
		ServerLevel level = raid.level;
		if (!won) {
			tell(raid, Component.translatable("message.avatarbending.raid.withdrawn").withStyle(ChatFormatting.GRAY));
			return;
		}
		ConfigTree.Section c = cfg();
		tell(raid, Component.translatable("message.avatarbending.raid.won").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		BendingSounds.play(level, raid.centre, "raid.victory", 2f);
		String other = raid.place == Place.AIR_TEMPLE ? "kyoshi_island" : "air_temple";
		BlockPos from = BlockPos.containing(raid.centre);
		List<ItemStack> maps = new ArrayList<>();
		for (String target : List.of("hamas_village", "irohs_tea_camp", other)) {
			ItemStack map = mapTo(level, from, target);
			if (!map.isEmpty()) maps.add(map);
		}
		for (UUID id : raid.heroes) {
			if (!(level.getPlayerByUUID(id) instanceof ServerPlayer p) || p.position().distanceTo(raid.centre) > c.d("radius") * 2) continue;
			Progression.addExp(p, c.d("rewardExp"), true);
			p.sendSystemMessage(Component.translatable("message.avatarbending.raid.reward", (int) c.d("rewardExp")));
			for (ItemStack map : maps) {
				ItemStack copy = map.copy();
				if (!p.getInventory().add(copy)) p.spawnAtLocation(level, copy);
			}
		}
	}

	/** A map to the nearest structure of the {@code avatarbending:<structure>} structure tag, or empty if none is found. */
	public static ItemStack mapTo(ServerLevel level, BlockPos from, String structure) {
		TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, AvatarBending.id(structure));
		BlockPos target = level.findNearestMapStructure(tag, from, cfg().i("mapSearchChunks"), false);
		if (target == null) return ItemStack.EMPTY;
		ItemStack map = MapItem.create(level, target.getX(), target.getZ(), (byte) 2, true, true);
		MapItem.renderBiomePreviewMap(level, map);
		MapItemSavedData.addTargetDecoration(map, target, "+", MapDecorationTypes.RED_X);
		map.set(DataComponents.ITEM_NAME, Component.translatable("item.avatarbending.map_to." + structure));
		return map;
	}

	private static void tell(Raid raid, Component message) {
		double r = cfg().d("radius") * 1.5;
		for (ServerPlayer p : raid.level.players()) {
			if (p.position().distanceTo(raid.centre) < r) p.sendSystemMessage(message);
		}
	}

	public static void clear() {
		for (Raid r : RAIDS) r.bar.removeAllPlayers();
		RAIDS.clear();
	}
}
