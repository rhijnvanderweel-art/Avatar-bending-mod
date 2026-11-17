package com.avatarbending.ability.koizilla;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoiWaterEntity;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.sound.BendingSounds;

/**
 * The Koizilla's seventh move (decision 128): Spirit Regeneration. The giant (or its water form) holds still and draws
 * the water round it into itself: streams of it rise from the sea or the lake and pour into La's light in its chest,
 * which flares when they arrive. Holding still for {@code channelTicks} fills the form's spirit bar by up to
 * {@code restore}, by how much water there is round it; moving breaks it, and without water nearby it fails.
 */
final class KoizillaRegeneration extends ActiveAbility {
	private Vec3 start;
	private int water;
	private float radius;

	KoizillaRegeneration(Bender bender) {
		super(bender, Abilities.KOI_REGEN);
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		KoizillaEntity body = Koizilla.body(entity());
		KoiWaterEntity form = Koizilla.water(entity());
		if (body == null && form == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		Vec3 foot = body != null ? new Vec3(body.getX(), body.swimming() ? body.waterY() : body.baseY(1f), body.getZ()) : entity().position();
		radius = body != null ? c.f("waterRadius") * body.fullHeight() : c.f("waterFormRadius");
		water = countWater(level(), foot, radius);
		if (water < c.i("minWater")) {
			refuse("koizilla.regen_dry");
			return;
		}
		start = where();
		if (body != null) body.act(KoizillaEntity.REGEN, KoizillaEntity.BOTH, body.position());
		BendingSounds.play(entity(), "koizilla.regen_draw", 2f);
	}

	private void refuse(String key) {
		if (bender.player() != null) bender.player().sendOverlayMessage(Component.translatable("message.avatarbending." + key));
		BendingSounds.play(entity(), "fail.generic");
		finish(EndReason.INTERRUPTED);
	}

	/** Where the one who regenerates is: the giant's body, or the player in the water. */
	private Vec3 where() {
		KoizillaEntity body = Koizilla.body(entity());
		return body != null ? body.position() : entity().position();
	}

	/** The water columns within {@code r} blocks of {@code foot}, counted every three blocks. */
	private static int countWater(ServerLevel level, Vec3 foot, float r) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int n = 0, step = 3, ri = Mth.ceil(r);
		int fy = Mth.floor(foot.y);
		for (int dx = -ri; dx <= ri; dx += step) {
			for (int dz = -ri; dz <= ri; dz += step) {
				if (dx * dx + dz * dz > r * r) continue;
				// the column's chunk, asked at the foot's own height (a height outside the world is never loaded: near the
				// bottom of a world the scan below the foot used to end every column at once)
				if (!level.isLoaded(p.set(Mth.floor(foot.x) + dx, fy, Mth.floor(foot.z) + dz))) continue;
				for (int dy = -5; dy <= 3; dy++) {
					if (fy + dy < level.getMinY() || fy + dy > level.getMaxY()) continue;
					p.set(Mth.floor(foot.x) + dx, fy + dy, Mth.floor(foot.z) + dz);
					if (level.getFluidState(p).is(FluidTags.WATER)) {
						n++;
						break;
					}
				}
			}
		}
		return n;
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		Vec3 now = where();
		if (start != null && now.distanceTo(start) > c.d("moveTolerance") * Math.max(1, age)) {
			refuse("koizilla.regen_moved");
			return;
		}
		if (Koizilla.body(entity()) == null && Koizilla.water(entity()) == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (age % 5 == 0) {
			Vec3 core = entity().getEyePosition();
			Koizilla.far(level(), "koizilla.regen_draw", core, Vec3.ZERO, radius, entity().getId());
		}
		if (age >= c.i("channelTicks")) {
			float share = Mth.clamp(water / (float) Math.max(1, c.i("fullWater")), 0.25f, 1f);
			Koizilla.restore(entity(), c.f("restore") * share);
			BendingSounds.play(entity(), "koizilla.regen_flare", 2.5f);
			Koizilla.far(level(), "koizilla.regen_flare", entity().getEyePosition(), Vec3.ZERO, radius, entity().getId());
			fired(true);
			startCooldown();
			finish(EndReason.FINISHED);
		}
	}
}
