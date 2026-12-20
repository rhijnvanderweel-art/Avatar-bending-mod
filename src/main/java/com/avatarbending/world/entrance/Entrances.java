package com.avatarbending.world.entrance;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.stones.ElementLightBlock;
import com.avatarbending.block.EntranceSealBlock;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.spirit.wilds.WildsEffects;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;

/**
 * The element entrances (decision 130; since decision 131 domed shrines on a stepped base), one per element, whose dais
 * holds a 3 x 3 seal over a rough shaft down through the bedrock into the void, the way into the spirit wilds.
 * <ul>
 * <li>Opening: a bender of the seal's element (or the Avatar) stands on it, looks straight up at the glyph in the
 * ceiling ({@code lookUpPitch}) and uses their first slot's ability ({@link #tryOpen}, called before the ability would
 * start). The seal opens for {@code openTicks} and everyone on it drops in. Anyone else is refused: the press does
 * nothing but say whose seal it is.</li>
 * <li>The way down: whoever falls in sinks at most {@code descentSpeed} blocks a tick, drawn gently to the middle, and
 * never takes fall damage in the shaft, so the lights can be seen going by. Out of the bottom they fall into the void
 * as anyone would: only the Potion of Spirit Passage keeps it from killing them before the spirit wilds.</li>
 * <li>Closing: each seal block closes on its own scheduled tick, never on someone still in it.</li>
 * </ul>
 * Stepping on a closed seal says how it opens (once in {@code hintCooldownTicks}).
 * <p>
 * Nothing of an entrance can be broken (decision 131): not its temple, not its shaft, by nobody (creative players
 * included), not by bending, explosions or pistons ({@link #protects}). Only commands change it. Round 22's shafts kept
 * a floor of bedrock at the bottom of the world (world generation never hands structures that last layer); the shafts
 * generated now go through it, and opening an older seal clears it ({@link #clearBottom}).
 */
public final class Entrances {
	private static final String CFG = "entrances";

	private record Key(ResourceKey<Level> dimension, BlockPos middle) {
	}

	/** Someone sinking down a shaft (held by reference: the tests' fake players are in no player list). */
	private record Descent(ServerPlayer player, ResourceKey<Level> dimension, double x, double z, int top, int bottom) {
	}

	/** The seal found under someone: its middle block and its element. */
	public record Seal(BlockPos middle, Element element) {
	}

	/** The four entrance structures (their temples and shafts are what {@link #protects} keeps whole). */
	private static final List<ResourceKey<Structure>> STRUCTURES = List.of(key("fire"), key("water"), key("earth"), key("air"));
	private static final Predicate<Holder<Structure>> IS_ENTRANCE = h -> {
		for (ResourceKey<Structure> k : STRUCTURES) {
			if (h.is(k)) return true;
		}
		return false;
	};

	private static ResourceKey<Structure> key(String element) {
		return ResourceKey.create(Registries.STRUCTURE, AvatarBending.id(element + "_entrance"));
	}

	/** Open seals: when each closes (the descent of whoever drops in starts from here). */
	private static final Map<Key, Long> OPEN = new HashMap<>();
	private static final Map<UUID, Descent> DESCENTS = new HashMap<>();
	private static final Map<UUID, Long> HINTED = new HashMap<>();

	private Entrances() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section(CFG);
	}

	/** True if this bender may open a seal of that element: its own element's, or any for the Avatar. */
	public static boolean mayOpen(Bender b, Element seal) {
		Element e = b == null ? null : b.element();
		return e == seal || e == Element.AVATAR;
	}

	/**
	 * A press of the first slot: if the player stands on a closed seal looking straight up, the seal opens (or refuses
	 * them) and the press is used up; otherwise false and the ability goes ahead as usual.
	 */
	public static boolean tryOpen(ServerPlayer p, Bender b) {
		ConfigTree.Section c = cfg();
		if (p.getXRot() > -c.f("lookUpPitch") || !(p.level() instanceof ServerLevel level)) return false;
		Seal seal = sealUnder(level, p);
		if (seal == null) return false;
		if (!mayOpen(b, seal.element())) {
			refuse(level, p, seal);
			return true;
		}
		open(level, seal, p);
		return true;
	}

	/** The closed seal under {@code p}'s feet, if they stand on it (within its 3 x 3 square). */
	public static Seal sealUnder(ServerLevel level, Entity p) {
		BlockPos feet = p.blockPosition();
		for (int dy = -1; dy >= -3; dy--) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos at = feet.offset(dx, dy, dz);
					BlockState s = level.getBlockState(at);
					if (!(s.getBlock() instanceof EntranceSealBlock block) || s.getValue(EntranceSealBlock.OPEN)) continue;
					BlockPos middle = middle(at, s);
					double ox = p.getX() - (middle.getX() + 0.5), oz = p.getZ() - (middle.getZ() + 0.5);
					double oy = p.getY() - (middle.getY() + 1);
					if (Math.abs(ox) <= 1.75 && Math.abs(oz) <= 1.75 && oy > -0.1 && oy < 3) return new Seal(middle, block.element());
				}
			}
		}
		return null;
	}

	/** The middle block of the seal a tile belongs to: its part says where it lies, its facing how the temple is turned. */
	public static BlockPos middle(BlockPos tile, BlockState state) {
		int part = state.getValue(EntranceSealBlock.PART);
		Rotation turn = switch (state.getValue(HorizontalDirectionalBlock.FACING)) {
			case EAST -> Rotation.CLOCKWISE_90;
			case SOUTH -> Rotation.CLOCKWISE_180;
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
		return tile.subtract(new BlockPos(part % 3 - 1, 0, part / 3 - 1).rotate(turn));
	}

	private static void refuse(ServerLevel level, ServerPlayer p, Seal seal) {
		p.sendOverlayMessage(Component.translatable("message.avatarbending.entrance.refuse." + seal.element().id()));
		Vec3 at = Vec3.atBottomCenterOf(seal.middle()).add(0, 1.05, 0);
		BendingSounds.play(level, at, "entrance.refuse", 1f);
		Fx.send(level, "entrance.refuse", at, Vec3.ZERO, 1f, seal.element().color());
	}

	/** Opens the seal: its nine blocks give way for {@code openTicks}, with light, sound and the glyph flaring. */
	public static boolean open(ServerLevel level, Seal seal, ServerPlayer by) {
		ConfigTree.Section c = cfg();
		int ticks = Math.max(20, c.i("openTicks"));
		int opened = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BlockPos at = seal.middle().offset(dx, 0, dz);
				BlockState s = level.getBlockState(at);
				if (!(s.getBlock() instanceof EntranceSealBlock block) || block.element() != seal.element() || s.getValue(EntranceSealBlock.OPEN)) continue;
				level.setBlock(at, s.setValue(EntranceSealBlock.OPEN, true), Block.UPDATE_ALL);
				level.scheduleTick(at, s.getBlock(), ticks);
				opened++;
			}
		}
		if (opened == 0) return false;
		clearBottom(level, seal.middle());
		OPEN.put(new Key(level.dimension(), seal.middle().immutable()), level.getGameTime() + ticks);
		Vec3 at = Vec3.atBottomCenterOf(seal.middle()).add(0, 1.0, 0);
		Fx.send(level, "entrance.open", at, new Vec3(0, glyphHeight(level, seal.middle()), 0), 1f, seal.element().color());
		BendingSounds.play(level, at, "entrance.open_" + seal.element().id(), 1f);
		if (by != null) {
			by.sendOverlayMessage(Component.translatable("message.avatarbending.entrance.opened." + seal.element().id()));
			if (!by.hasEffect(WildsEffects.SPIRIT_PASSAGE)) {
				by.sendSystemMessage(Component.translatable("message.avatarbending.entrance.no_passage").withStyle(ChatFormatting.DARK_AQUA));
			}
			Achievements.fire(by, com.avatarbending.spirit.wilds.WildsAchievements.ENTRANCE_OPENED);
			if (by instanceof net.fabricmc.fabric.api.entity.FakePlayer) TESTERS.add(by);
		}
		return true;
	}

	/** How far above the seal's top the glyph in the dome is (where the opening's light reaches up to). */
	private static double glyphHeight(ServerLevel level, BlockPos middle) {
		for (int dy = 2; dy <= GLYPH_SEARCH; dy++) {
			if (level.getBlockState(middle.above(dy)).getBlock() instanceof ElementLightBlock) return dy - 1;
		}
		return 5;
	}

	/** How far above a seal its glyph may be (decision 131: the domed temples have it some fifteen blocks up). */
	public static final int GLYPH_SEARCH = 30;

	// ------------------------------------------------------------------ nothing of it breaks (decision 131)

	/** The entrance whose temple or shaft has a piece at {@code pos}, or null. */
	public static StructureStart start(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) return null;
		StructureStart start = level.structureManager().getStructureWithPieceAt(pos, IS_ENTRANCE);
		return start != null && start.isValid() ? start : null;
	}

	/**
	 * True if {@code pos} belongs to an element entrance: anywhere in its temple's box, or in the rock and air of its
	 * shaft (not the natural rock round the shaft). Nobody breaks such a block: players (in creative too), bending,
	 * explosions and pistons all leave it.
	 */
	public static boolean protects(Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel server)) return false;
		StructureStart start = start(server, pos);
		if (start == null) return false;
		for (StructurePiece piece : start.getPieces()) {
			if (!piece.getBoundingBox().isInside(pos)) continue;
			if (!(piece instanceof EntranceShaftPiece shaft)) return true;
			if (shaft.shape().kind(pos.getX(), pos.getY(), pos.getZ()) != ShaftShape.OUTSIDE) return true;
		}
		return false;
	}

	/** The shape of the shaft under the seal whose middle block is {@code middle}, or null (the world test reads it). */
	public static ShaftShape shape(ServerLevel level, BlockPos middle) {
		EntranceShaftPiece shaft = shaft(level, middle);
		return shaft == null ? null : shaft.shape();
	}

	/** The shaft under the seal whose middle block is {@code middle}, or null. */
	private static EntranceShaftPiece shaft(ServerLevel level, BlockPos middle) {
		StructureStart start = start(level, middle);
		if (start == null) return null;
		for (StructurePiece piece : start.getPieces()) {
			if (piece instanceof EntranceShaftPiece shaft) return shaft;
		}
		return null;
	}

	/**
	 * The shaft's open blocks in the world's last layer, made air: round 22's shafts were left closed there by bedrock
	 * (world generation hands structures each chunk only from one above the bottom), so opening an older seal clears it.
	 */
	static int clearBottom(ServerLevel level, BlockPos middle) {
		EntranceShaftPiece shaft = shaft(level, middle);
		if (shaft == null) return 0;
		ShaftShape shape = shaft.shape();
		int y = level.getMinY(), r = ShaftShape.halfWidth(), cleared = 0;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = middle.getX() - r; x <= middle.getX() + r; x++) {
			for (int z = middle.getZ() - r; z <= middle.getZ() + r; z++) {
				if (shape.kind(x, y, z) != ShaftShape.OPEN) continue;
				at.set(x, y, z);
				if (!level.isLoaded(at) || level.getBlockState(at).isAir()) continue;
				level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				cleared++;
			}
		}
		return cleared;
	}

	/** Server start: nobody's hands break an entrance, creative players' neither (only commands change it). */
	public static void register() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
			if (player.isSpectator() || !protects(level, pos)) return true;
			if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.avatarbending.entrance.no_break"));
			return false;
		});
	}

	/** A seal block's scheduled close: shut now, or a moment later if someone is still in it. */
	public static void closeTile(ServerLevel level, BlockPos pos, BlockState state) {
		if (!level.getEntitiesOfClass(Entity.class, new AABB(pos), e -> !e.isSpectator()).isEmpty()) {
			level.scheduleTick(pos, state.getBlock(), Math.max(1, cfg().i("closeRetryTicks")));
			return;
		}
		level.setBlock(pos, state.setValue(EntranceSealBlock.OPEN, false), Block.UPDATE_ALL);
		if (state.getValue(EntranceSealBlock.PART) == 4) {
			Vec3 at = Vec3.atBottomCenterOf(pos).add(0, 1.0, 0);
			BendingSounds.play(level, at, "entrance.close", 1f);
			Element element = state.getBlock() instanceof EntranceSealBlock b ? b.element() : Element.EARTH;
			Fx.send(level, "entrance.close", at, Vec3.ZERO, 1f, element.color());
			OPEN.remove(new Key(level.dimension(), pos.immutable()));
		}
	}

	/** Stepping on a closed seal: how it opens, or whose it is (once in a while). */
	public static void hint(ServerPlayer p, Element element) {
		long now = p.level().getGameTime();
		Long last = HINTED.get(p.getUUID());
		if (last != null && now - last < cfg().i("hintCooldownTicks")) return;
		HINTED.put(p.getUUID(), now);
		boolean can = mayOpen(Benders.of(p), element);
		p.sendOverlayMessage(Component.translatable("message.avatarbending.entrance." + (can ? "hint" : "hint_other") + "." + element.id()));
		BendingSounds.play(p, "entrance.hint", 0.7f);
	}

	/** Every server tick: who dropped through an open seal starts down its shaft; those in a shaft sink slowly. */
	public static void tick(MinecraftServer server) {
		if (OPEN.isEmpty() && DESCENTS.isEmpty()) return;
		ConfigTree.Section c = cfg();
		long now = server.overworld().getGameTime();
		int grace = c.i("descentGraceTicks");
		for (Iterator<Map.Entry<Key, Long>> it = OPEN.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Key, Long> e = it.next();
			if (now > e.getValue() + grace) {
				it.remove();
				continue;
			}
			ServerLevel level = server.getLevel(e.getKey().dimension());
			if (level == null) continue;
			BlockPos m = e.getKey().middle();
			for (ServerPlayer p : candidates(level)) {
				if (p.isSpectator() || DESCENTS.containsKey(p.getUUID())) continue;
				double ox = p.getX() - (m.getX() + 0.5), oz = p.getZ() - (m.getZ() + 0.5), oy = p.getY() - m.getY();
				if (Math.abs(ox) > 1.6 || Math.abs(oz) > 1.6 || oy > 0.95 || oy < -8) continue;
				DESCENTS.put(p.getUUID(), new Descent(p, level.dimension(), m.getX() + 0.5, m.getZ() + 0.5, m.getY(), level.getMinY()));
				BendingSounds.play(p, "entrance.descent", 1f);
			}
		}
		double speed = c.d("descentSpeed");
		double centring = c.d("descentCentring");
		for (Iterator<Map.Entry<UUID, Descent>> it = DESCENTS.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<UUID, Descent> e = it.next();
			Descent d = e.getValue();
			ServerPlayer p = d.player();
			if (p.isRemoved() || p.level().dimension() != d.dimension() || p.getY() < d.bottom() || p.getY() > d.top() + 3
					|| Math.hypot(p.getX() - d.x(), p.getZ() - d.z()) > 8) {
				it.remove();
				continue;
			}
			descend(p, d, speed, centring);
		}
	}

	/** One tick down the shaft: the fall held to {@code speed}, a pull towards the middle, no fall damage. */
	private static void descend(ServerPlayer p, Descent d, double speed, double centring) {
		Vec3 v = p.getDeltaMovement();
		double vy = Math.max(v.y, -speed);
		double vx = v.x * 0.9 + (d.x() - p.getX()) * centring;
		double vz = v.z * 0.9 + (d.z() - p.getZ()) * centring;
		if (Math.abs(vy - v.y) > 1e-3 || Math.abs(vx - v.x) > 0.01 || Math.abs(vz - v.z) > 0.01) Motion.set(p, new Vec3(vx, vy, vz));
		p.resetFallDistance();
	}

	/** Who may drop into a seal of this level: its players, and the world test's stand-in once it has opened one. */
	private static java.util.List<ServerPlayer> candidates(ServerLevel level) {
		java.util.List<ServerPlayer> out = new java.util.ArrayList<>(level.players());
		for (ServerPlayer t : TESTERS) {
			if (t.level() == level && !out.contains(t)) out.add(t);
		}
		return out;
	}

	/** Fake players of the world test that opened a seal (they are in no player list). */
	private static final java.util.Set<ServerPlayer> TESTERS = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	/** True while {@code p} is sinking down a shaft (for the tests). */
	public static boolean descending(ServerPlayer p) {
		return DESCENTS.containsKey(p.getUUID());
	}

	/** Forgets everything (server stop): open seals close on their own scheduled ticks. */
	public static void clear() {
		OPEN.clear();
		DESCENTS.clear();
		HINTED.clear();
		TESTERS.clear();
	}
}
