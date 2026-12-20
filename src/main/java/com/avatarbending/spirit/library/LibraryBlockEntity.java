package com.avatarbending.spirit.library;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.spirit.wilds.WildsBlocks;
import com.avatarbending.spirit.wilds.WildsEntities;

/**
 * The memory of one Wan Shi Tong's library (decision 128), kept by the invisible marker at the guardian's place in its
 * central hall.
 *
 * <p>When the library first runs it finds its doorway and the opening of its dome room (marker blocks the structure
 * left, at offsets tools/gen_structures.py writes into this block, turned the way the building was turned) and calls
 * up its guardian, {@link WanShiTong}. Then, twice a second while anyone is in the library:
 * <ul>
 * <li>if any of the library's treasure is out of its chests (on a visitor, lying on the floor, held by some creature),
 * the guardian closes both openings with his seal: twelve blocks of glowing glyph stone in each that nothing breaks,
 * and the library's walls cannot be broken or dug through either ({@link Library}). Nobody leaves, by the door or by
 * the dome, until every piece is back in a chest;</li>
 * <li>whoever has just taken something hears about it from him;</li>
 * <li>when someone climbs to the dome room he flies up and waits for them there, to carry them back to the world above
 * if they ask and carry nothing of his.</li>
 * </ul>
 */
public class LibraryBlockEntity extends BlockEntity {
	/** The offsets of the doorway marker, the dome opening marker and the dome room's middle (before turning). */
	private int doorDx, doorDy, doorDz = 31, domeDx, domeDy = 28, domeDz = -17, roomDx, roomDy = 28, roomDz = -6;
	private boolean located, sealed;
	private BlockPos door, dome, room;
	private Direction doorFacing = Direction.SOUTH, domeFacing = Direction.NORTH;
	private UUID owl;
	private int owlMissing;
	private BoundingBox region;
	private final Set<UUID> carrying = new HashSet<>();

	public LibraryBlockEntity(BlockPos pos, BlockState state) {
		super(WildsBlocks.LIBRARY_ENTITY, pos, state);
	}

	public boolean sealed() {
		return sealed;
	}

	public boolean located() {
		return located;
	}

	public UUID owl() {
		return owl;
	}

	/** The twelve cells of the doorway (empty until the openings are found). */
	public List<BlockPos> doorCells() {
		return door == null ? List.of() : cells(door, doorFacing);
	}

	public BlockPos room() {
		return room;
	}

	public Direction doorFacing() {
		return doorFacing;
	}

	public void serverTick() {
		if (!(this.level instanceof ServerLevel level)) return;
		if ((level.getGameTime() + worldPosition.asLong()) % 10 != 0) return;
		if (!located && !locate(level)) return;
		BoundingBox box = region(level);
		List<ServerPlayer> inside = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (!p.isSpectator() && box.isInside(p.blockPosition())) inside.add(p);
		}
		update(level, inside);
	}

	/** One check of the library with these visitors in it (the world test calls it with its fake players). */
	public void update(ServerLevel level, List<ServerPlayer> inside) {
		if (!located && !locate(level)) return;
		BoundingBox box = region(level);
		WanShiTong guardian = guardian(level, box);
		if (inside.isEmpty() && !sealed) {
			carrying.clear();
			if (guardian != null) guardian.watch(this, inside);
			return;
		}
		// whose pockets hold treasure, and is any lying about or held by a creature
		Set<UUID> now = new HashSet<>();
		for (ServerPlayer p : inside) {
			if (Treasure.carries(p)) now.add(p.getUUID());
		}
		boolean out = !now.isEmpty() || looseTreasure(level, box);
		if (guardian != null) {
			for (ServerPlayer p : inside) {
				if (now.contains(p.getUUID()) && !carrying.contains(p.getUUID())) {
					guardian.taunt(p);
					com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.LIBRARY_THIEF);
				}
			}
		}
		carrying.clear();
		carrying.addAll(now);
		if (out && !sealed) seal(level, guardian, inside);
		else if (!out && sealed) unseal(level, guardian, inside);
		if (guardian != null) guardian.watch(this, inside);
	}

	/** True if {@code p} is in the dome room. */
	public boolean inDome(Player p) {
		if (room == null) return false;
		double dx = p.getX() - (room.getX() + 0.5), dz = p.getZ() - (room.getZ() + 0.5);
		return dx * dx + dz * dz <= 16 * 16 && p.getY() >= room.getY() - 1.5 && p.getY() <= room.getY() + 28;
	}

	// ------------------------------------------------------------------ finding the openings

	/** Finds the doorway marker at its offset turned each of the four ways; the dome opening is turned the same. */
	private boolean locate(ServerLevel level) {
		for (Rotation rot : Rotation.values()) {
			BlockPos d = worldPosition.offset(new BlockPos(doorDx, doorDy, doorDz).rotate(rot));
			if (!level.isLoaded(d)) return false;
			BlockState s = level.getBlockState(d);
			if (!s.is(WildsBlocks.LIBRARY_ENTRANCE)) continue;
			door = d;
			doorFacing = s.getValue(HorizontalDirectionalBlock.FACING);
			dome = worldPosition.offset(new BlockPos(domeDx, domeDy, domeDz).rotate(rot));
			room = worldPosition.offset(new BlockPos(roomDx, roomDy, roomDz).rotate(rot));
			domeFacing = rot.rotate(Direction.NORTH);
			if (level.isLoaded(dome) && level.getBlockState(dome).is(WildsBlocks.LIBRARY_DOME_ENTRANCE)) {
				domeFacing = level.getBlockState(dome).getValue(HorizontalDirectionalBlock.FACING);
			}
			located = true;
			setChanged();
			return true;
		}
		return false;
	}

	/** The library's whole structure (its pieces' box), or a box round this block if the structure cannot be found. */
	private BoundingBox region(ServerLevel level) {
		if (region == null) {
			var start = Library.start(level, worldPosition);
			region = start != null ? start.getBoundingBox()
					: new BoundingBox(worldPosition.getX() - 60, worldPosition.getY() - 30, worldPosition.getZ() - 60, worldPosition.getX() + 60,
							worldPosition.getY() + 80, worldPosition.getZ() + 60);
		}
		return region;
	}

	// ------------------------------------------------------------------ the guardian

	/** The library's guardian: found, adopted (if someone else's is about) or, once its place is loaded, called up. */
	private WanShiTong guardian(ServerLevel level, BoundingBox box) {
		if (owl != null && level.getEntity(owl) instanceof WanShiTong w && w.isAlive()) {
			owlMissing = 0;
			return w;
		}
		List<WanShiTong> found = level.getEntitiesOfClass(WanShiTong.class, AABB.of(box));
		if (!found.isEmpty()) {
			WanShiTong w = found.getFirst();
			owl = w.getUUID();
			w.setHome(this);
			setChanged();
			for (int i = 1; i < found.size(); i++) found.get(i).discard(); // never two guardians
			return w;
		}
		// entities load a little after their chunk: wait a few seconds before deciding he is really gone
		if (++owlMissing < BendingConfig.get().i("library.guardianWaitChecks")) return null;
		WanShiTong w = WildsEntities.WAN_SHI_TONG.create(level, EntitySpawnReason.STRUCTURE);
		if (w == null) return null;
		w.snapTo(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5, doorFacing.toYRot(), 0f);
		w.setHome(this);
		level.addFreshEntity(w);
		owl = w.getUUID();
		owlMissing = 0;
		setChanged();
		return w;
	}

	// ------------------------------------------------------------------ treasure out of its chests

	/** True if treasure lies about in the library or is held by anything but a player (items, frames, creatures, carts). */
	private static boolean looseTreasure(ServerLevel level, BoundingBox box) {
		for (Entity e : level.getEntities((Entity) null, AABB.of(box), e -> !(e instanceof Player))) {
			if (e instanceof ItemEntity item && Treasure.holds(item.getItem())) return true;
			if (e instanceof ItemFrame frame && Treasure.holds(frame.getItem())) return true;
			if (e instanceof LivingEntity living) {
				for (EquipmentSlot slot : EquipmentSlot.values()) {
					if (Treasure.holds(living.getItemBySlot(slot))) return true;
				}
			}
			if (e instanceof InventoryCarrier carrier && holds(carrier.getInventory())) return true;
			if (e instanceof Container container && holds(container)) return true;
		}
		return false;
	}

	private static boolean holds(Container c) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			if (Treasure.holds(c.getItem(i))) return true;
		}
		return false;
	}

	// ------------------------------------------------------------------ the seal

	/** The twelve cells of an opening: three across, four up, from its bottom middle marker. */
	private static List<BlockPos> cells(BlockPos marker, Direction facing) {
		List<BlockPos> out = new ArrayList<>();
		Direction across = facing.getClockWise();
		for (int a = -1; a <= 1; a++) {
			for (int e = 0; e < 4; e++) out.add(marker.relative(across, a).above(e));
		}
		return out;
	}

	private void seal(ServerLevel level, WanShiTong guardian, List<ServerPlayer> inside) {
		sealed = true;
		setChanged();
		BlockState glyphs = WildsBlocks.LIBRARY_SEAL.defaultBlockState();
		for (BlockPos[] opening : openings()) {
			BlockPos marker = opening[0];
			Direction facing = marker.equals(door) ? doorFacing : domeFacing;
			for (BlockPos c : cells(marker, facing)) {
				// someone in the doorway is put inside first
				for (ServerPlayer p : inside) {
					if (p.blockPosition().equals(c) || p.blockPosition().equals(c.below())) {
						Vec3 in = Vec3.atBottomCenterOf(c.relative(facing.getOpposite(), 2));
						p.teleportTo(in.x, in.y, in.z);
					}
				}
				BlockState s = level.getBlockState(c);
				if (s.isAir() || s.is(WildsBlocks.LIBRARY_ENTRANCE) || s.is(WildsBlocks.LIBRARY_DOME_ENTRANCE) || s.canBeReplaced()) {
					level.setBlock(c, glyphs, Block.UPDATE_ALL);
				}
			}
			Vec3 mid = Vec3.atBottomCenterOf(marker).add(0, 2, 0);
			BendingSounds.play(level, mid, "library.seal_close", 1.6f);
			Fx.send(level, "library.seal", mid, new Vec3(facing.getStepX(), 0, facing.getStepZ()), 1f, 0xFFD27A);
		}
		if (guardian != null) guardian.sayTo(inside, "sealed");
	}

	private void unseal(ServerLevel level, WanShiTong guardian, List<ServerPlayer> inside) {
		sealed = false;
		setChanged();
		for (BlockPos[] opening : openings()) {
			BlockPos marker = opening[0];
			boolean front = marker.equals(door);
			Direction facing = front ? doorFacing : domeFacing;
			for (BlockPos c : cells(marker, facing)) {
				if (level.getBlockState(c).is(WildsBlocks.LIBRARY_SEAL)) level.setBlock(c, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
			BlockState mark = (front ? WildsBlocks.LIBRARY_ENTRANCE : WildsBlocks.LIBRARY_DOME_ENTRANCE).defaultBlockState()
					.setValue(HorizontalDirectionalBlock.FACING, facing);
			if (level.getBlockState(marker).isAir()) level.setBlock(marker, mark, Block.UPDATE_ALL);
			Vec3 mid = Vec3.atBottomCenterOf(marker).add(0, 2, 0);
			BendingSounds.play(level, mid, "library.seal_open", 1.4f);
			Fx.send(level, "library.unseal", mid, new Vec3(facing.getStepX(), 0, facing.getStepZ()), 1f, 0xFFD27A);
		}
		if (guardian != null) guardian.sayTo(inside, "returned");
	}

	private List<BlockPos[]> openings() {
		List<BlockPos[]> out = new ArrayList<>();
		if (door != null) out.add(new BlockPos[] {door});
		if (dome != null) out.add(new BlockPos[] {dome});
		return out;
	}

	// ------------------------------------------------------------------ saving

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		doorDx = input.getIntOr("DoorDX", 0);
		doorDy = input.getIntOr("DoorDY", 0);
		doorDz = input.getIntOr("DoorDZ", 31);
		domeDx = input.getIntOr("DomeDX", 0);
		domeDy = input.getIntOr("DomeDY", 28);
		domeDz = input.getIntOr("DomeDZ", -17);
		roomDx = input.getIntOr("RoomDX", 0);
		roomDy = input.getIntOr("RoomDY", 28);
		roomDz = input.getIntOr("RoomDZ", -6);
		located = input.getBooleanOr("Located", false);
		sealed = input.getBooleanOr("Sealed", false);
		if (located) {
			door = new BlockPos(input.getIntOr("DoorX", 0), input.getIntOr("DoorY", 0), input.getIntOr("DoorZ", 0));
			dome = new BlockPos(input.getIntOr("DomeX", 0), input.getIntOr("DomeY", 0), input.getIntOr("DomeZ", 0));
			room = new BlockPos(input.getIntOr("RoomX", 0), input.getIntOr("RoomY", 0), input.getIntOr("RoomZ", 0));
			doorFacing = Direction.from2DDataValue(input.getIntOr("DoorFacing", 0));
			domeFacing = Direction.from2DDataValue(input.getIntOr("DomeFacing", 2));
		}
		String o = input.getStringOr("Owl", "");
		owl = o.isEmpty() ? null : UUID.fromString(o);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("DoorDX", doorDx);
		output.putInt("DoorDY", doorDy);
		output.putInt("DoorDZ", doorDz);
		output.putInt("DomeDX", domeDx);
		output.putInt("DomeDY", domeDy);
		output.putInt("DomeDZ", domeDz);
		output.putInt("RoomDX", roomDx);
		output.putInt("RoomDY", roomDy);
		output.putInt("RoomDZ", roomDz);
		output.putBoolean("Located", located);
		output.putBoolean("Sealed", sealed);
		if (located) {
			output.putInt("DoorX", door.getX());
			output.putInt("DoorY", door.getY());
			output.putInt("DoorZ", door.getZ());
			output.putInt("DomeX", dome.getX());
			output.putInt("DomeY", dome.getY());
			output.putInt("DomeZ", dome.getZ());
			output.putInt("RoomX", room.getX());
			output.putInt("RoomY", room.getY());
			output.putInt("RoomZ", room.getZ());
			output.putInt("DoorFacing", doorFacing.get2DDataValue());
			output.putInt("DomeFacing", domeFacing.get2DDataValue());
		}
		if (owl != null) output.putString("Owl", owl.toString());
	}
}
