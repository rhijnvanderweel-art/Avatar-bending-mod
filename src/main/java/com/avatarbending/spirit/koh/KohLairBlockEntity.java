package com.avatarbending.spirit.koh;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModEntities;

/**
 * The heart of Koh's lair (decision 128), the invisible marker in front of the dead tree: it keeps Koh there (calls
 * him up the first time, adopts him after a reload, and brings him back {@code koh.returnMinutes} after he was beaten)
 * and tells the clients of everyone in the lair to play its music and its sounds of dread.
 */
public class KohLairBlockEntity extends BlockEntity {
	private UUID koh;
	private int missing;
	private long returnsAt;
	private final Set<UUID> inside = new HashSet<>();

	public KohLairBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.KOH_LAIR_ENTITY, pos, state);
	}

	public void serverTick() {
		if (!(this.level instanceof ServerLevel level)) return;
		if ((level.getGameTime() + worldPosition.asLong()) % 10 != 0) return;
		double r = BendingConfig.get().d("koh.encounter.lairRadius");
		Vec3 c = Vec3.atBottomCenterOf(worldPosition);
		// the lair's music for whoever is in it
		Set<UUID> now = new HashSet<>();
		for (ServerPlayer p : level.players()) {
			if (!p.isSpectator() && Math.abs(p.getY() - c.y) < 32 && p.position().distanceToSqr(c) < r * r) now.add(p.getUUID());
		}
		for (UUID id : now) {
			if (!inside.contains(id) && level.getPlayerByUUID(id) instanceof ServerPlayer p) ServerNet.send(p, new Payloads.KohCue("lair", 0, 1, 0));
		}
		for (UUID id : inside) {
			if (!now.contains(id) && level.getPlayerByUUID(id) instanceof ServerPlayer p) ServerNet.send(p, new Payloads.KohCue("lair", 0, 0, 0));
		}
		inside.clear();
		inside.addAll(now);
		keepKoh(level, r);
	}

	private void keepKoh(ServerLevel level, double r) {
		if (koh != null && level.getEntity(koh) instanceof Koh k && k.isAlive()) {
			missing = 0;
			return;
		}
		if (level.getGameTime() < returnsAt) return;
		List<Koh> found = level.getEntitiesOfClass(Koh.class, new AABB(worldPosition).inflate(r));
		if (!found.isEmpty()) {
			Koh k = found.getFirst();
			koh = k.getUUID();
			k.setHome(worldPosition);
			for (int i = 1; i < found.size(); i++) found.get(i).discard();
			setChanged();
			return;
		}
		if (++missing < BendingConfig.get().i("koh.waitChecks")) return;
		Koh k = ModEntities.KOH.create(level, EntitySpawnReason.STRUCTURE);
		if (k == null) return;
		k.snapTo(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
		k.setHome(worldPosition);
		level.addFreshEntity(k);
		koh = k.getUUID();
		missing = 0;
		setChanged();
	}

	/** One check that Koh is here (the world test calls it directly). */
	public void keepNow(ServerLevel level) {
		keepKoh(level, BendingConfig.get().d("koh.encounter.lairRadius"));
	}

	/** Koh was beaten: he comes back after a while. */
	void defeated(long now) {
		koh = null;
		missing = 0;
		returnsAt = now + BendingConfig.get().i("koh.returnMinutes") * 1200L;
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		String k = input.getStringOr("Koh", "");
		koh = k.isEmpty() ? null : UUID.fromString(k);
		returnsAt = input.getLongOr("ReturnsAt", 0L);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (koh != null) output.putString("Koh", koh.toString());
		output.putLong("ReturnsAt", returnsAt);
	}
}
