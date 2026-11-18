package com.avatarbending.spirit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Advantage;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModItems;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.TimeConditions;

/**
 * Meditation and the oasis' moon blessing (server side, every tick per player).
 * <p>
 * <b>Meditating:</b> sneak while standing still, outside fighting mode, for {@code spirit.meditationStartTicks} and
 * the bender sits down cross-legged (animation {@code common/meditate}, seen by everyone). Moving, standing up (letting
 * go of sneak), entering fighting mode or getting hurt ends it. To keep builders who sneak at a ledge from sitting
 * down, it only starts while looking roughly ahead and not holding a block. Where you meditate matters:
 * <ul>
 * <li>On the mat of a Fire Temple at noon, an avatar who chose Fire 8 (Inferno Blast) and does not have the sun
 * advantage yet: after {@code spirit.templeMeditationTicks} the firebending scroll appears in front of them.</li>
 * <li>On the spirit oasis (outside the Spirit World), an avatar: after {@code spirit.oasisMeditationTicks} the
 * mini-game that opens the way into the Spirit World starts ({@link Minigame}).</li>
 * <li>Anywhere in the Spirit World: after {@code spirit.oasisMeditationTicks} you wake up back at the oasis.</li>
 * </ul>
 * <b>The moon:</b> an avatar who does not have the moon advantage and looks at the oasis (its water, grass or stone)
 * for {@code spirit.oasisLookTicks} without moving learns it, if it would be their one extra advantage.
 */
public final class Meditation {
	public static final String VISUAL = "common.meditate";
	public static final ResourceKey<Structure> FIRE_TEMPLE = ResourceKey.create(Registries.STRUCTURE, AvatarBending.id("fire_temple"));

	/** What the progress ring on the HUD stands for (Payloads.Meditation kind). */
	public static final int NONE = 0, TEMPLE = 1, OASIS = 2, MOON = 3, WAKE = 4;

	private static final class State {
		Vec3 anchor;
		int still;
		/** Ticks since the pose began, or -1 while not meditating. */
		int meditating = -1;
		/** Ticks the spot has counted towards its reward (only while its conditions hold). */
		int count;
		/** The spot's reward was given (or refused) during this meditation. */
		boolean done;
		String hint;
		Vec3 lookAnchor;
		int look;
		boolean lookDone;
		int sentKind;
		int sentPercent = -1;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();

	private Meditation() {
	}

	public static boolean meditating(ServerPlayer p) {
		State s = STATES.get(p.getUUID());
		return s != null && s.meditating >= 0;
	}

	public static void tick(ServerPlayer p) {
		State s = STATES.computeIfAbsent(p.getUUID(), u -> new State());
		ConfigTree c = BendingConfig.get();
		int kind = NONE;
		float progress = 0;

		// ---- meditation
		boolean minigame = Minigame.isOpen(p);
		boolean calm = (p.isShiftKeyDown() || minigame) && p.onGround() && p.isAlive() && !p.isSpectator() && !p.isPassenger()
				&& !p.isSleeping() && !p.isFallFlying() && !p.isInWater() && !Benders.runtime(p).fighting() && p.hurtTime == 0;
		// no spot yet (just teleported, just joined, sneak held all along): standing still starts counting from here
		if (calm && s.anchor == null) {
			s.anchor = p.position();
			s.still = 0;
		}
		if (calm && p.position().distanceToSqr(s.anchor) > 0.01) calm = false;
		if (!calm) {
			if (s.meditating >= 0) end(p, s);
			s.still = 0;
			s.anchor = p.position();
		} else {
			s.still++;
			if (s.meditating < 0 && s.still >= c.i("spirit.meditationStartTicks") && mayStart(p)) begin(p, s);
		}
		if (s.meditating >= 0) {
			s.meditating++;
			Spot spot = spot(p);
			int need = spot == Spot.TEMPLE ? c.i("spirit.templeMeditationTicks") : c.i("spirit.oasisMeditationTicks");
			boolean counts = !s.done && switch (spot) {
				case TEMPLE -> templeReady(p, s);
				case OASIS -> oasisReady(p, s, minigame);
				case SPIRIT_WORLD -> true;
				case NONE -> false;
			};
			if (counts) {
				s.count++;
				kind = spot == Spot.TEMPLE ? TEMPLE : spot == Spot.OASIS ? OASIS : WAKE;
				progress = Math.min(1f, s.count / (float) need);
				if (s.count % 10 == 0) {
					Fx.send(p.level(), "spirit.meditate", p.position().add(0, 0.6, 0), Vec3.ZERO, progress,
							spot == Spot.TEMPLE ? 0xFFB040 : 0x9FD8FF);
				}
				if (s.count >= need) {
					s.done = true;
					switch (spot) {
						case TEMPLE -> templeReward(p);
						case OASIS -> {
							// decision 128: only one who learned the secret from Koh finds the way to Tui and La
							if (com.avatarbending.Edition.lite() || com.avatarbending.spirit.koh.KohTalk.knowsSecret(p)) Minigame.offer(p); // decision 132: no Koh in the lite jar
							else {
								p.sendSystemMessage(Component.translatable("message.avatarbending.spirit.no_secret")
										.withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
								BendingSounds.play(p, "spirit.minigame_fail");
							}
						}
						case SPIRIT_WORLD -> SpiritWorld.leave(p);
						default -> {
						}
					}
				}
			}
		}

		// ---- the moon blessing: looking at the oasis without moving
		if (kind == NONE || kind == OASIS) {
			float moon = moonLook(p, s);
			if (moon > 0 && kind == NONE) {
				kind = MOON;
				progress = moon;
			}
		}
		sendProgress(p, s, kind, progress);
	}

	private enum Spot {
		NONE, TEMPLE, OASIS, SPIRIT_WORLD
	}

	private static Spot spot(ServerPlayer p) {
		if (SpiritWorld.in(p)) return Spot.SPIRIT_WORLD;
		BlockPos feet = p.blockPosition();
		BlockState at = p.level().getBlockState(feet);
		BlockState below = p.level().getBlockState(feet.below());
		if (at.is(ModBlocks.MEDITATION_MAT) || below.is(ModBlocks.MEDITATION_MAT)) {
			StructureStart temple = p.level().structureManager().getStructureWithPieceAt(feet, h -> h.is(FIRE_TEMPLE));
			if (temple != null && temple.isValid()) return Spot.TEMPLE;
		}
		if (ModBlocks.isOasis(at) || ModBlocks.isOasis(below)) return Spot.OASIS;
		return Spot.NONE;
	}

	/** Not while bridging at a ledge: looking roughly ahead and no block in the main hand. */
	private static boolean mayStart(ServerPlayer p) {
		return Math.abs(p.getXRot()) < 50 && !(p.getMainHandItem().getItem() instanceof BlockItem);
	}

	private static void begin(ServerPlayer p, State s) {
		s.meditating = 0;
		s.count = 0;
		s.done = false;
		s.hint = null;
		AnimationSync.play(p, "common/meditate");
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 1));
		BendingSounds.play(p, "spirit.meditate_start");
	}

	private static void end(ServerPlayer p, State s) {
		s.meditating = -1;
		s.done = false;
		AnimationSync.stop(p, "full");
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 0));
		BendingSounds.play(p, "spirit.meditate_end");
	}

	/** Ends meditation right away (teleports, death). */
	public static void stop(ServerPlayer p) {
		State s = STATES.get(p.getUUID());
		if (s == null) return;
		if (s.meditating >= 0) end(p, s);
		s.still = 0;
		s.anchor = null;
		s.look = 0;
		s.lookAnchor = null;
		sendProgress(p, s, NONE, 0);
	}

	public static void forget(UUID player) {
		STATES.remove(player);
	}

	public static void clear() {
		STATES.clear();
	}

	// ------------------------------------------------------------------ the temple

	private static boolean templeReady(ServerPlayer p, State s) {
		BenderData d = Benders.data(p);
		if (d.element() != Element.AVATAR || !Abilities.INFERNO_BLAST.id().equals(d.avatarChoice(7))) return hint(p, s, "temple_calm");
		if (new PlayerBender(p).hasAdvantage(Advantage.SUN)) return hint(p, s, "temple_known");
		// no scroll for an avatar who could not learn from it anyway
		String block = d.extraAdvantageBlock();
		if (block != null) return hint(p, s, "temple_" + block);
		if (!TimeConditions.isNoon(p.level())) return hint(p, s, "temple_noon");
		return true;
	}

	/** Stat: 1 + the game day (game time / 24000, not the settable day time) the temple last gave this player a scroll. */
	private static final String TEMPLE_DAY = "temple_scroll_day";

	/** The firebending scroll appears in front of the avatar (unless one is already there or in their bag). */
	private static void templeReward(ServerPlayer p) {
		ServerLevel level = p.level();
		// one scroll a day: putting it away (a chest, a bundle, a friend) and meditating again gives no second one
		BenderData d = Benders.data(p);
		long day = level.getGameTime() / 24000L + 1;
		if (d.stat(TEMPLE_DAY) == day) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.meditate.temple_given"));
			return;
		}
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (inv.getItem(i).is(ModItems.FIREBENDING_SCROLL)) {
				p.sendOverlayMessage(Component.translatable("message.avatarbending.meditate.temple_have"));
				return;
			}
		}
		if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(8),
				e -> e.getItem().is(ModItems.FIREBENDING_SCROLL)).isEmpty()) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.meditate.temple_have"));
			return;
		}
		Vec3 look = p.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		flat = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
		Vec3 at = p.position().add(flat.scale(1.3)).add(0, 0.7, 0);
		ItemEntity scroll = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(ModItems.FIREBENDING_SCROLL), 0, 0.12, 0);
		scroll.setPickUpDelay(30);
		level.addFreshEntity(scroll);
		d.setStat(TEMPLE_DAY, day);
		Fx.send(level, "spirit.scroll", at, Vec3.ZERO, 1f, 0xFFB040);
		BendingSounds.play(p, "spirit.scroll_appears");
		p.sendOverlayMessage(Component.translatable("message.avatarbending.meditate.temple_scroll"));
	}

	// ------------------------------------------------------------------ the oasis

	private static boolean oasisReady(ServerPlayer p, State s, boolean minigame) {
		if (Benders.data(p).element() != Element.AVATAR) return hint(p, s, "oasis_calm");
		if (minigame) return false;
		if (!Minigame.canOffer(p)) return hint(p, s, "oasis_retry");
		return true;
	}

	/** Progress of the moon blessing (0 when not looking, not eligible or already decided). */
	private static float moonLook(ServerPlayer p, State s) {
		if (SpiritWorld.in(p)) return reset(s);
		BenderData d = Benders.data(p);
		if (d.element() != Element.AVATAR || new PlayerBender(p).hasAdvantage(Advantage.MOON)) return reset(s);
		if (s.lookAnchor == null || p.position().distanceToSqr(s.lookAnchor) > 0.01) {
			s.lookAnchor = p.position();
			s.look = 0;
			s.lookDone = false;
			return 0;
		}
		if (s.lookDone || !lookingAtOasis(p)) {
			s.look = 0;
			return 0;
		}
		s.look++;
		int need = BendingConfig.get().i("spirit.oasisLookTicks");
		if (s.look < need) return s.look / (float) need;
		s.lookDone = true;
		// the extra advantage needs a main element to go with (else the moon, learned first, could later double as
		// the main element's own advantage and be traded away for free)
		String block = d.avatarChoice(1) == null ? "choose_main" : d.extraAdvantageBlock();
		if (block != null) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.moon." + block));
			BendingSounds.play(p, "item.scroll_fail");
			return 0;
		}
		d.learnedAdvantages().add(Advantage.MOON);
		Benders.syncData(p);
		Benders.refreshPublic(p);
		p.sendSystemMessage(Component.translatable("message.avatarbending.moon.learned"));
		p.sendOverlayMessage(Component.translatable("message.avatarbending.moon.learned"));
		BendingSounds.play(p, "spirit.moon_learned");
		Fx.send(p.level(), "spirit.moon", p.position().add(0, 1.2, 0), Vec3.ZERO, 1.2f, 0xCFE8FF);
		return 0;
	}

	private static float reset(State s) {
		s.look = 0;
		s.lookAnchor = null;
		return 0;
	}

	private static boolean lookingAtOasis(ServerPlayer p) {
		HitResult hit = p.pick(BendingConfig.get().d("spirit.oasisLookRange"), 1f, false);
		return hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
				&& ModBlocks.isOasis(p.level().getBlockState(b.getBlockPos()));
	}

	/** Shows a hint above the hotbar once per meditation; returns false (the spot does not count). */
	private static boolean hint(ServerPlayer p, State s, String key) {
		if (!key.equals(s.hint)) {
			s.hint = key;
			p.sendOverlayMessage(Component.translatable("message.avatarbending.meditate." + key));
		}
		return false;
	}

	private static void sendProgress(ServerPlayer p, State s, int kind, float progress) {
		int percent = kind == NONE ? -1 : (int) (progress * 100);
		if (kind == s.sentKind && percent == s.sentPercent) return;
		s.sentKind = kind;
		s.sentPercent = percent;
		ServerNet.send(p, new Payloads.MeditationProgress(kind, Math.max(0, progress)));
	}
}
