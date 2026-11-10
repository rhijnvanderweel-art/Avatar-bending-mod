package com.avatarbending.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;

/**
 * A block torn away by Ocean's Wrath's tsunami (decision 121): a log, a clump of leaves, a fence post, a clod of earth
 * ... tumbling along inside the wave, which moves it every tick ({@link #carry}). Creatures it runs into in the water
 * are hurt (the wave checks). Once the wave lets go of it, or after a while, it breaks up into its block's particles.
 * Drawn as its block, turning over and over (synced: the block state).
 *
 * <p>Decision 122: it can also be a whole tree, logs and leaves together ({@link #spawnTree}): the blocks travel to the
 * clients as one synced string ({@link #blocks()}), its box covers the whole crown (so it hits whoever it rolls into)
 * and it rolls over slowly, as something that big would.
 */
public class TsunamiDebris extends BendingEffectEntity {
	private static final EntityDataAccessor<Integer> BLOCK = SynchedEntityData.defineId(TsunamiDebris.class, EntityDataSerializers.INT);
	/** A whole tree: per block 12 hex digits, its offset from the piece's block (x, y, z, each +128) and its state id. */
	private static final EntityDataAccessor<String> TREE = SynchedEntityData.defineId(TsunamiDebris.class, EntityDataSerializers.STRING);
	private int lastCarried;
	/** A tree's blocks (offsets from the piece's own block, then the state id), decoded from {@link #TREE}. */
	private List<int[]> blocks = List.of();
	/** How far the tree reaches from its middle (0 for a single block). */
	private float treeRadius;

	public TsunamiDebris(EntityType<? extends TsunamiDebris> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(BLOCK, 0);
		builder.define(TREE, "");
	}

	/** The block state it is (its id); for a tree, its first log. */
	public int blockId() {
		return entityData.get(BLOCK);
	}

	/** A tree's blocks: {dx, dy, dz, state id} from the piece's own block; empty for a single block. */
	public List<int[]> blocks() {
		return blocks;
	}

	/** How far a tree reaches from its middle, in blocks (0 for a single block). */
	public float radius() {
		return treeRadius;
	}

	public static TsunamiDebris spawn(ServerLevel level, Bender owner, AbilityDef ability, BlockState state, Vec3 at) {
		if (owner == null) return null;
		TsunamiDebris piece = ModEntities.TSUNAMI_DEBRIS.create(level, EntitySpawnReason.TRIGGERED);
		if (piece == null) return null;
		piece.init(owner, ability, false);
		piece.entityData.set(BLOCK, Block.getId(state));
		piece.setPos(at.x, at.y, at.z);
		piece.maxLife = 20 * 40;
		piece.lastCarried = 0;
		level.addFreshEntity(piece);
		return piece;
	}

	/**
	 * A whole tree torn out (decision 122): the blocks at {@code positions} with their {@code states}, as one piece
	 * centred on the block nearest {@code centre}.
	 */
	public static TsunamiDebris spawnTree(ServerLevel level, Bender owner, AbilityDef ability, Vec3 centre, List<BlockPos> positions,
			List<BlockState> states) {
		if (owner == null || positions.isEmpty()) return null;
		TsunamiDebris piece = ModEntities.TSUNAMI_DEBRIS.create(level, EntitySpawnReason.TRIGGERED);
		if (piece == null) return null;
		BlockPos origin = BlockPos.containing(centre);
		StringBuilder sb = new StringBuilder(positions.size() * 12);
		for (int i = 0; i < positions.size(); i++) {
			BlockPos p = positions.get(i);
			int dx = Mth.clamp(p.getX() - origin.getX(), -127, 127) + 128;
			int dy = Mth.clamp(p.getY() - origin.getY(), -127, 127) + 128;
			int dz = Mth.clamp(p.getZ() - origin.getZ(), -127, 127) + 128;
			sb.append(String.format("%02x%02x%02x%06x", dx, dy, dz, Block.getId(states.get(i)) & 0xFFFFFF));
		}
		piece.init(owner, ability, false);
		piece.entityData.set(BLOCK, Block.getId(states.get(0)));
		piece.entityData.set(TREE, sb.toString());
		piece.decode();
		piece.setPos(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
		piece.maxLife = 20 * 40;
		piece.lastCarried = 0;
		level.addFreshEntity(piece);
		return piece;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (TREE.equals(accessor)) {
			decode();
			setPos(position());
		}
	}

	private void decode() {
		String s = entityData.get(TREE);
		List<int[]> out = new ArrayList<>(s.length() / 12);
		float r = 0f;
		for (int i = 0; i + 12 <= s.length(); i += 12) {
			try {
				int dx = Integer.parseInt(s, i, i + 2, 16) - 128;
				int dy = Integer.parseInt(s, i + 2, i + 4, 16) - 128;
				int dz = Integer.parseInt(s, i + 4, i + 6, 16) - 128;
				int id = Integer.parseInt(s, i + 6, i + 12, 16);
				out.add(new int[] {dx, dy, dz, id});
				r = Math.max(r, (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.9f);
			} catch (NumberFormatException e) {
				break;
			}
		}
		blocks = out;
		treeRadius = out.isEmpty() ? 0f : r;
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		// a tree: its whole crown, so creatures it rolls into are hit and it is drawn while any of it is in view
		if (treeRadius > 0f) return new AABB(at, at).inflate(treeRadius * 0.8);
		return super.makeBoundingBox(at);
	}

	/** The wave moves it towards {@code target} this tick. */
	public void carry(Vec3 target) {
		Vec3 v = target.subtract(position()).scale(0.45);
		if (v.lengthSqr() > 9) v = v.normalize().scale(3);
		setDeltaMovement(v);
		setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
		lastCarried = life;
	}

	/** Breaks up into its block's particles and is gone (a tree: all over its crown). */
	public void breakUp() {
		if (level() instanceof ServerLevel server) {
			if (blocks.isEmpty()) {
				Fx.send(server, "water.debris_break", position(), Vec3.ZERO, 1f, blockId());
			} else {
				int n = Math.min(10, blocks.size());
				for (int k = 0; k < n; k++) {
					int[] b = blocks.get(k * blocks.size() / n);
					Fx.send(server, "water.debris_break", position().add(b[0], b[1], b[2]), Vec3.ZERO, 1.6f, b[3]);
				}
			}
		}
		discard();
	}

	@Override
	protected void serverTick(ServerLevel level) {
		// let go of: it sinks a moment, then breaks up
		if (life - lastCarried > 8) breakUp();
	}
}
