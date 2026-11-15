package com.avatarbending.ability.koizilla;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.entity.WhirlpoolEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;

/**
 * The Koizilla's sixth move (decision 128): Whirlpool. Only where the giant swims, in a large body of water. It reaches
 * out with one arm and stirs the sea in a wide circle for {@code castTicks}; then a whirlpool tens of blocks wide opens
 * on the water where it looked ({@link WhirlpoolEntity}), drags everything round and down into its eye and hurts what
 * it holds, never the giant itself.
 */
final class KoizillaWhirlpool extends ActiveAbility {
	private KoizillaEntity body;
	private Vec3 at;
	private boolean opened;

	KoizillaWhirlpool(Bender bender) {
		super(bender, Abilities.KOI_WHIRLPOOL);
	}

	@Override
	protected void onStart() {
		body = Koizilla.body(entity());
		if (body == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (!body.swimming()) {
			refuse("koizilla.whirlpool_shallow");
			return;
		}
		at = spot(level(), body, cfg());
		if (at == null) {
			refuse("koizilla.whirlpool_no_water");
			return;
		}
		body.act(KoizillaEntity.WHIRL, KoizillaEntity.RIGHT, at);
		BendingSounds.play(entity(), "koizilla.whirlpool_stir", 2.5f);
		Koizilla.far(level(), "koizilla.whirlpool_stir", at, Vec3.ZERO, cfg().f("radius"), entity().getId());
	}

	private void refuse(String key) {
		if (bender.player() != null) bender.player().sendOverlayMessage(Component.translatable("message.avatarbending." + key));
		BendingSounds.play(entity(), "fail.generic");
		finish(EndReason.INTERRUPTED);
	}

	/**
	 * Where on the water it opens: where the eyes meet the water's surface, no nearer than half a whirlpool beyond the
	 * giant's foot and no further than {@code range}; null if there is no open water there.
	 */
	private Vec3 spot(ServerLevel level, KoizillaEntity k, ConfigTree.Section c) {
		double surface = k.waterY();
		Vec3 eye = entity().getEyePosition(), look = entity().getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		if (flat.lengthSqr() < 1e-6) flat = lookFlat();
		flat = flat.normalize();
		double dist = look.y < -0.02 ? (eye.y - surface) / -look.y : c.d("range");
		double near = c.d("radius") * 0.5 + k.fullHeight() * 0.12;
		dist = Mth.clamp(dist, near, c.d("range"));
		Vec3 p = new Vec3(eye.x + flat.x * dist, surface, eye.z + flat.z * dist);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		// the water's own surface in that column
		for (int y = Mth.floor(surface) + 3; y > Mth.floor(surface) - 8; y--) {
			pos.set(Mth.floor(p.x), y, Mth.floor(p.z));
			if (!level.isLoaded(pos)) return null;
			FluidState f = level.getFluidState(pos);
			if (f.is(FluidTags.WATER)) return new Vec3(p.x, y + f.getHeight(level, pos), p.z);
			if (!level.getBlockState(pos).isAir()) return null;
		}
		return null;
	}

	@Override
	protected void onTick() {
		if (body == null || body.isRemoved()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		ConfigTree.Section c = cfg();
		if (!opened && age >= c.i("castTicks")) {
			opened = true;
			open(c);
		}
		if (age >= c.i("castTicks") + 20) finish(EndReason.FINISHED);
	}

	private void open(ConfigTree.Section c) {
		ServerLevel level = level();
		WhirlpoolEntity pool = ModEntities.WHIRLPOOL.create(level, EntitySpawnReason.TRIGGERED);
		if (pool == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		pool.init(bender, def, harmless());
		pool.setPos(at.x, at.y, at.z);
		pool.setup(c.f("radius"), c.f("depth"), c.i("durationTicks"));
		level.addFreshEntity(pool);
		Koizilla.spend(entity(), c.f("formCost"));
		BendingSounds.play(level, at, "koizilla.whirlpool_open", 3f);
		Koizilla.far(level, "koizilla.whirlpool_open", at, Vec3.ZERO, c.f("radius"), entity().getId());
		Cinematics.shake(level, at, c.d("pullRadius") * 1.5, 0.35f, 30);
		fired(true);
		startCooldown();
	}
}
