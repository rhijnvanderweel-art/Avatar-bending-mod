package com.avatarbending.world.sanctuary;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Element;
import com.avatarbending.block.SanctuaryDoorBlock;
import com.avatarbending.block.SanctuaryDoorBlockEntity;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.world.Scheduler;

/**
 * The sanctuary doors open to airbending through a cutscene (decision 118). When a player bends air at the closed
 * doors from outside (any air ability started while looking at them within {@code doorTriggerReach}, or any airbending
 * effect of theirs reaching the space in front of them), they step to the spot {@code doorStand} blocks in front of the
 * middle of the doorway, face the doors, and the camera takes over ({@code cutscene.sanctuary_door}, shot in Blender):
 * they thrust both hands out and blast a beam of air from each into the mouths of the two great bronze horns on the
 * doors, the wind roars up through the horns round the emblem to the iron clasp at the top, the clasp springs, and the
 * doors swing open. Everyone around sees the beams and the wind in the horns ({@code sanctuary.door_blast}).
 * <p>
 * One person at a time: while a door's cutscene runs, nobody else's wind moves it. The player cannot be hurt while it
 * plays ({@link CutsceneGuard}) and is held where they stand. Benders without a player (Air Nomads) do not open the
 * doors; from inside, a right click still does.
 */
public final class DoorCutscene {
	private static final Identifier STILL = AvatarBending.id("door_cutscene_still");
	private static final Identifier NO_JUMP = AvatarBending.id("door_cutscene_no_jump");
	public static final String SCENE = "sanctuary_door";

	/** A door, by its left hinge. */
	private record Key(ResourceKey<Level> dimension, BlockPos hinge) {
	}

	/** The door each running cutscene belongs to, and who is in it. */
	private static final Map<Key, UUID> DOORS = new HashMap<>();
	private static final Map<UUID, Key> PLAYERS = new HashMap<>();

	private DoorCutscene() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("world.sanctuary");
	}

	/** True while a cutscene opens the door whose left hinge is {@code hinge}. */
	public static boolean busy(ServerLevel level, BlockPos hinge) {
		return DOORS.containsKey(new Key(level.dimension(), hinge.immutable()));
	}

	// ------------------------------------------------------------------ what sets it off

	/**
	 * A player started an air ability (called by the ability runner): if they stand outside closed doors, near
	 * enough and looking at them, the cutscene starts on the next tick (after the ability's own start has finished).
	 */
	public static void onAirBend(ServerPlayer p, AbilityDef def) {
		if (def.element() != Element.AIR || CutsceneGuard.isProtected(p) || PLAYERS.containsKey(p.getUUID())) return;
		ServerLevel level = p.level();
		double reach = cfg().d("doorTriggerReach");
		Vec3 eye = p.getEyePosition();
		Vec3 end = eye.add(p.getLookAngle().scale(reach));
		for (SanctuaryDoorBlockEntity door : leftHingesNear(level, p.blockPosition(), (int) Math.ceil(reach) + 8)) {
			BlockPos hinge = door.getBlockPos();
			BlockState state = door.getBlockState();
			if (state.getValue(SanctuaryDoorBlock.OPEN) || busy(level, hinge)) continue;
			if (SanctuaryDoorBlock.isInside(hinge, state, p.position())) continue;
			AABB doorway = SanctuaryDoorBlock.doorway(hinge, state).inflate(0.5);
			if (doorway.clip(eye, end).isEmpty() && !doorway.contains(eye)) continue;
			Scheduler.later(1, () -> start(p, level, hinge));
			return;
		}
	}

	/** An airbending effect reached the space in front of the closed doors: its player bender opens them. */
	public static void onWind(ServerLevel level, BlockPos hinge, net.minecraft.world.entity.Entity owner) {
		if (!(owner instanceof ServerPlayer p) || p.level() != level || CutsceneGuard.isProtected(p) || PLAYERS.containsKey(p.getUUID())) return;
		if (p.position().distanceTo(Vec3.atCenterOf(hinge)) > cfg().d("doorWindOwnerRange")) return;
		start(p, level, hinge);
	}

	/** Every loaded sanctuary door's left hinge within {@code radius} blocks (by chunk) of {@code at}. */
	private static java.util.List<SanctuaryDoorBlockEntity> leftHingesNear(ServerLevel level, BlockPos at, int radius) {
		java.util.List<SanctuaryDoorBlockEntity> out = new java.util.ArrayList<>();
		int c0x = (at.getX() - radius) >> 4, c1x = (at.getX() + radius) >> 4;
		int c0z = (at.getZ() - radius) >> 4, c1z = (at.getZ() + radius) >> 4;
		for (int cx = c0x; cx <= c1x; cx++) {
			for (int cz = c0z; cz <= c1z; cz++) {
				if (!level.isLoaded(new BlockPos(cx << 4, at.getY(), cz << 4))) continue;
				LevelChunk chunk = level.getChunk(cx, cz);
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (be instanceof SanctuaryDoorBlockEntity door
							&& door.getBlockState().getValue(SanctuaryDoorBlock.SIDE) == SanctuaryDoorBlock.Side.LEFT) {
						out.add(door);
					}
				}
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ the cutscene

	/** Starts the cutscene for {@code p} at the door whose left hinge is {@code hinge}, if nothing stands in the way. */
	public static boolean start(ServerPlayer p, ServerLevel level, BlockPos hinge) {
		BlockState state = level.getBlockState(hinge);
		if (!state.is(com.avatarbending.registry.ModBlocks.SANCTUARY_DOOR) || state.getValue(SanctuaryDoorBlock.OPEN)) return false;
		if (!p.isAlive() || p.isSpectator() || p.isSleeping() || p.level() != level) return false;
		if (CutsceneGuard.isProtected(p) || PLAYERS.containsKey(p.getUUID())) return false;
		Key key = new Key(level.dimension(), hinge.immutable());
		if (DOORS.containsKey(key)) return false;
		ConfigTree.Section c = cfg();
		int ticks = c.i("doorCutsceneTicks");
		Direction out = state.getValue(SanctuaryDoorBlock.FACING);
		Vec3 outV = new Vec3(out.getStepX(), 0, out.getStepZ());
		Vec3 centre = SanctuaryDoorBlock.doorwayFloorCentre(hinge, state);
		Vec3 stand = standSpot(p, level, centre, outV, c.d("doorStand"));
		Vec3 look = outV.reverse();

		DOORS.put(key, p.getUUID());
		PLAYERS.put(p.getUUID(), key);
		// the bend goes into the doors: whatever the player was bending ends, and they step up to the doors
		AbilityRunner.endAll(p, EndReason.INTERRUPTED);
		p.stopRiding();
		float yaw = out.getOpposite().toYRot();
		p.teleport(new TeleportTransition(level, stand, Vec3.ZERO, yaw, -8f, TeleportTransition.DO_NOTHING));
		p.setDeltaMovement(Vec3.ZERO);
		hold(p, true);
		Cinematics.cutscene(p, SCENE, ticks, stand, look);
		AnimationSync.play(p, "air/door_blast");
		// everyone around sees the beams and the wind in the horns; the burst carries the bender for the hands
		double dist = stand.subtract(centre).dot(outV);
		ServerNet.sendAround(level, centre, c.d("doorFxRadius"), new Payloads.Fx("sanctuary.door_blast", centre.x, centre.y, centre.z,
				(float) outV.x, (float) dist, (float) outV.z, ticks, 0, p.getId()));

		Vec3 clasp = centre.add(0, c.d("doorClaspHeight"), 0).add(outV.scale(0.5));
		Vec3 horns = centre.add(0, 5.0, 0).add(outV.scale(0.5));
		Scheduler.later(c.i("doorBeamTick"), () -> BendingSounds.play(level, stand.add(0, 1.4, 0), "sanctuary.door_blast", 1f));
		Scheduler.later(c.i("doorFlowTick"), () -> BendingSounds.play(level, horns, "sanctuary.door_horns", 1.4f));
		Scheduler.later(c.i("doorUnlockTick"), () -> {
			BendingSounds.play(level, clasp, "sanctuary.door_unlock", 1.4f);
			Cinematics.shake(level, clasp, 24, 0.35f, 14);
		});
		Scheduler.later(c.i("doorOpenTick"), () -> {
			BlockState now = level.getBlockState(hinge);
			if (now.is(com.avatarbending.registry.ModBlocks.SANCTUARY_DOOR) && !now.getValue(SanctuaryDoorBlock.OPEN)) {
				SanctuaryDoorBlock.openDoorway(level, hinge, now);
			}
		});
		UUID id = p.getUUID();
		Scheduler.later(ticks, () -> finish(id, key, level));
		return true;
	}

	/**
	 * Where the player stands to bend: {@code dist} blocks out from the middle of the doorway, or the nearest free
	 * spot a little closer or further; where they already are if nothing nearer the doors is free.
	 */
	private static Vec3 standSpot(ServerPlayer p, ServerLevel level, Vec3 centre, Vec3 out, double dist) {
		for (double d : new double[] {dist, dist - 1, dist + 1, dist - 2, dist + 2}) {
			if (d < 1.5) continue;
			Vec3 at = centre.add(out.scale(d));
			AABB box = p.getDimensions(p.getPose()).makeBoundingBox(at);
			if (level.noCollision(p, box) && !level.noCollision(p, box.move(0, -0.2, 0))) return at;
		}
		return p.position();
	}

	private static void hold(Player p, boolean on) {
		if (on) {
			Attr.set(p, Attributes.MOVEMENT_SPEED, STILL, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Attr.set(p, Attributes.JUMP_STRENGTH, NO_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(p, Attributes.MOVEMENT_SPEED, STILL);
			Attr.clear(p, Attributes.JUMP_STRENGTH, NO_JUMP);
		}
	}

	private static void finish(UUID id, Key key, ServerLevel level) {
		DOORS.remove(key);
		PLAYERS.remove(id);
		ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
		if (p != null) hold(p, false);
	}

	/** The player left: they are let go (the doors still open on their own). */
	public static void forget(ServerPlayer p) {
		Key key = PLAYERS.remove(p.getUUID());
		if (key != null) DOORS.remove(key);
		hold(p, false);
	}

	public static void clear() {
		DOORS.clear();
		PLAYERS.clear();
	}
}
