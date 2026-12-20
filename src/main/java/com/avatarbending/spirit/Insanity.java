package com.avatarbending.spirit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.spirit.wilds.WildsEffects;
import com.avatarbending.spirit.wilds.WildsPotions;
import com.avatarbending.spirit.wilds.WildsEntities;

/**
 * The Fog of Lost Souls (decision 128): the spirit wilds' grey valley, where the mind slips.
 *
 * <p>While someone is in it their insanity rises ({@code riseSeconds} from nothing to full; slower under Peace of Mind,
 * the Potion of Peaceful's effect). The meter shows over their hotbar while they are in the fog, and outside it the
 * insanity drains away fast. The more of it they have, the slower they walk, the more their view shakes and sways
 * (and from {@code nauseaAt} the world warps), and the more others see of it (a dark haze round them, their head
 * twitching: the public visual {@link #VISUAL}). At full insanity they are possessed: it hurts them every half second
 * until they bring it down.
 *
 * <p>Eating or drinking brings it down: cooked meat a fair way, fish hardly, a golden apple a lot, an enchanted golden
 * apple all of it, the Potion of Peaceful most of it ({@code fogOfLostSouls.foods}). Every time the same thing is eaten
 * it helps less ({@code fatiguePerMeal} more fatigue for that food), and the fatigue only wears off slowly
 * ({@code fatigueRecoverSeconds} per meal's worth), so after eating nothing but one food for a long time it takes a long
 * while before it helps as it did. Lost souls wander the fog round anyone in it ({@link LostSoulSpawner}).
 */
public final class Insanity {
	/** Bender stat: insanity in thousandths (persistent, synced to its player). */
	public static final String STAT = "fog.insanity";
	/** Public visual: insanity in tenths (0..10), so others see it on the player. */
	public static final String VISUAL = "fog.insanity";
	public static final ResourceKey<Biome> FOG = ResourceKey.create(Registries.BIOME, AvatarBending.id("fog_of_lost_souls"));
	public static final ResourceKey<DamageType> LOST_MIND = ResourceKey.create(Registries.DAMAGE_TYPE, AvatarBending.id("lost_mind"));
	private static final Identifier SLOW = AvatarBending.id("fog_insanity_slow");
	private static final String CFG = "fogOfLostSouls";

	/** Per player: how tired they are of each food (meals' worth), and what clients last heard. */
	private static final class State {
		final Map<Item, Float> fatigue = new HashMap<>();
		int sentStat = -1, sentVisual = -1;
		boolean inFog;
		/** The exact level (0..100); the stat only saves and syncs it, rounded to thousandths. */
		float level = Float.NaN;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();

	private Insanity() {
	}

	/** True if {@code pos} in {@code level} is in the Fog of Lost Souls. */
	public static boolean inFog(Level level, BlockPos pos) {
		return SpiritWilds.isWilds(level) && level.getBiome(pos).is(FOG);
	}

	/**
	 * Insanity of {@code p}, 0..100 (server side; clients read their own from the data synced to them). Decision 130: the
	 * exact level is kept in memory. Rounds 20 and 21 read the stat back every tick, rounded to thousandths, and a tick's
	 * rise (a thirtieth of a percent) always rounded away again: the meter never rose. A stat changed from outside (a
	 * command, a test) wins over the remembered level.
	 */
	public static float of(ServerPlayer p) {
		double stat = Benders.data(p).stat(STAT);
		State s = STATES.get(p.getUUID());
		if (s != null && !Float.isNaN(s.level) && Math.abs(stat - s.level * 10.0) <= 1.0) return s.level;
		return (float) (stat / 10.0);
	}

	private static void set(ServerPlayer p, float value) {
		float v = Mth.clamp(value, 0f, 100f);
		STATES.computeIfAbsent(p.getUUID(), k -> new State()).level = v;
		BenderData d = Benders.data(p);
		d.setStat(STAT, Math.round(v * 10f));
	}

	public static void tick(MinecraftServer server) {
		ServerLevel wilds = server.getLevel(SpiritWilds.LEVEL);
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			// decision 131: creative players feel nothing of it (round 21 had them feel it; the owner now wants creative free
			// of it): no rise, and what they had is gone at once
			if (p.isCreative() && of(p) > 0f) set(p, 0f);
			boolean fog = !p.isSpectator() && !p.isCreative() && p.isAlive() && wilds != null && p.level() == wilds
					&& inFog(wilds, p.blockPosition());
			float now = update(p, fog, c);
			State s = STATES.get(p.getUUID());
			// the fatigue of every food wears off slowly
			if (server.getTickCount() % 20 == 0 && !s.fatigue.isEmpty()) {
				float rec = 1f / Math.max(1f, c.f("fatigueRecoverSeconds"));
				s.fatigue.replaceAll((item, f) -> f - rec);
				s.fatigue.values().removeIf(f -> f <= 0f);
			}
			sync(p, s, now);
		}
		if (wilds != null && server.getTickCount() % Math.max(1, c.i("soulSpawnEveryTicks")) == 0) LostSoulSpawner.tick(wilds, c);
	}

	/**
	 * One tick of {@code p}'s madness, in the fog or not, and its effects; returns the new level (the world test drives
	 * it for a fake player, decision 130).
	 */
	public static float update(ServerPlayer p, boolean fog, ConfigTree.Section c) {
		State s = STATES.computeIfAbsent(p.getUUID(), k -> new State());
		float now = of(p);
		boolean entered = fog && !s.inFog;
		s.inFog = fog;
		if (fog) {
			if (entered) {
				// it takes hold the moment you step in (decision 130: the owner wants to see it at once)
				now = Math.min(100f, now + c.f("enterJolt"));
				BendingSounds.play(p, "fog.enter", 1f);
			}
			float rate = 100f / Math.max(1f, c.f("riseSeconds") * 20f);
			if (p.hasEffect(WildsEffects.PEACE_OF_MIND)) rate *= c.f("peaceRiseScale");
			now = Math.min(100f, now + rate);
		} else if (now > 0f) {
			now = Math.max(0f, now - 100f / Math.max(1f, c.f("fallSeconds") * 20f));
		}
		if (now != of(p)) set(p, now);
		effects(p, now, c);
		return now;
	}

	/** Slowness, warping, and the possession's harm. */
	private static void effects(ServerPlayer p, float level, ConfigTree.Section c) {
		float from = c.f("slowAt");
		float slow = level <= from ? 0f : (level - from) / Math.max(1f, 100f - from) * c.f("slowMax");
		if (slow > 0f) Attr.set(p, Attributes.MOVEMENT_SPEED, SLOW, -slow, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		else Attr.clear(p, Attributes.MOVEMENT_SPEED, SLOW);
		if (level >= c.f("nauseaAt") && p.tickCount % 40 == 0) {
			p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0, true, false, false));
		}
		if (level >= 99.95f && p.tickCount % Math.max(1, c.i("possessedEveryTicks")) == 0) {
			ServerLevel lvl = (ServerLevel) p.level();
			DamageSource source = new DamageSource(lvl.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(LOST_MIND));
			p.hurtServer(lvl, source, c.f("possessedDamage"));
			com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.FOG_POSSESSED);
			if (p.tickCount % 40 == 0) BendingSounds.play(p, "fog.possessed", 0.8f);
		}
	}

	/** Tells the player (and, coarser, everyone) how far gone they are, when it changed enough. */
	private static void sync(ServerPlayer p, State s, float level) {
		int stat = (int) Benders.data(p).stat(STAT);
		if (Math.abs(stat - s.sentStat) >= 5 || (stat == 0 && s.sentStat != 0)) {
			s.sentStat = stat;
			Benders.syncData(p);
		}
		int visual = Math.round(level / 10f);
		if (visual != s.sentVisual) {
			s.sentVisual = visual;
			Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, visual));
		}
	}

	/** Someone finished eating or drinking {@code stack}: it brings their insanity down. */
	public static void consumed(ServerPlayer p, ItemStack stack) {
		float level = of(p);
		if (level <= 0f) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		State s = STATES.computeIfAbsent(p.getUUID(), k -> new State());
		float base;
		boolean full = false;
		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion != null && WildsPotions.PEACEFUL != null && (potion.is(WildsPotions.PEACEFUL) || potion.is(WildsPotions.LONG_PEACEFUL))) {
			base = c.f("peacefulPotion");
		} else if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			full = true;
			base = 100f;
		} else {
			String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
			ConfigTree.Section foods = c.sub("foods");
			if (foods.has(id)) base = foods.f(id);
			else if (stack.has(DataComponents.FOOD)) base = c.f("otherFood");
			else base = c.f("otherDrink");
		}
		float fatigue = s.fatigue.getOrDefault(stack.getItem(), 0f);
		float relief = full ? 100f : base / (1f + fatigue);
		s.fatigue.put(stack.getItem(), fatigue + c.f("fatiguePerMeal"));
		set(p, level - relief);
		if (relief >= 4f) BendingSounds.play(p, "fog.calm", Math.min(1f, relief / 30f) + 0.3f);
		// brought back from the edge: from possessed (or nearly) to calm enough
		if (level >= 95f && level - relief <= 50f) com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.FOG_CALMED);
	}

	/** True while {@code p} sees the meter: in the fog, or with insanity still draining. */
	public static boolean showsMeter(ServerPlayer p) {
		State s = STATES.get(p.getUUID());
		return s != null && s.inFog;
	}

	public static void forget(ServerPlayer p) {
		STATES.remove(p.getUUID());
		Attr.clear(p, Attributes.MOVEMENT_SPEED, SLOW);
	}

	/**
	 * One try to bring a lost soul out of the fog somewhere round {@code from} (the spawner's helper; the world test calls
	 * it too, decision 129); the soul, or null where the spot would not do.
	 */
	public static com.avatarbending.npc.LostSoul spawnSoulNear(ServerLevel level, net.minecraft.world.phys.Vec3 from, ConfigTree.Section c) {
		double a = level.getRandom().nextDouble() * Math.PI * 2;
		double d = c.d("soulMinDistance") + level.getRandom().nextDouble() * (c.d("soulMaxDistance") - c.d("soulMinDistance"));
		int x = Mth.floor(from.x + Math.cos(a) * d), z = Mth.floor(from.z + Math.sin(a) * d);
		// asked at the height it is tried from: y 0 lies outside the spirit wilds, where isLoaded is always false
		// (decision 129: round 20 never made a lost soul)
		BlockPos at = new BlockPos(x, Mth.floor(from.y), z);
		if (!level.isLoaded(at)) return null;
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		BlockPos pos = new BlockPos(x, y, z);
		if (!inFog(level, pos) || y < c.i("soulMinY")) return null;
		var soul = WildsEntities.LOST_SOUL.create(level, EntitySpawnReason.NATURAL);
		if (soul == null) return null;
		soul.snapTo(x + 0.5, y, z + 0.5, level.getRandom().nextFloat() * 360f, 30f);
		soul.setVariant(level.getRandom().nextInt(com.avatarbending.npc.LostSoul.VARIANTS));
		level.addFreshEntity(soul);
		return soul;
	}
}
