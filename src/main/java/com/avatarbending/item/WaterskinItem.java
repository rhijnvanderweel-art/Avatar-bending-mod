package com.avatarbending.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModItems;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.water.WaterSources;

/**
 * The waterskin, worn in the chest slot. Full, it is a water source for Tide Shield and Water Whip (it stays full) and
 * for Icefall and Frost Barrage (they empty it), used when no lake, river or rain is in reach. Refill it by holding it
 * and right-clicking water; right click elsewhere puts it on. Full or empty is the {@code avatarbending:water}
 * component (the item model shows it).
 */
public class WaterskinItem extends Item {
	public WaterskinItem(Properties properties) {
		super(properties);
	}

	public static boolean full(ItemStack stack) {
		return stack.getItem() instanceof WaterskinItem && stack.has(ModItems.WATER);
	}

	/** The full waterskin a creature wears, or EMPTY. */
	public static ItemStack worn(LivingEntity e) {
		ItemStack s = e.getItemBySlot(EquipmentSlot.CHEST);
		return full(s) ? s : ItemStack.EMPTY;
	}

	/** Lets the water rules use the worn waterskin (abilities 2, 3, 6 and 7 of water). */
	public static void install() {
		WaterSources.setWaterskinCheck((b, def) -> def.waterskin() != AbilityDef.WaterskinUse.NONE && !worn(b.entity()).isEmpty());
	}

	/**
	 * The water comes out of the worn waterskin: the hand goes to the bag at the hip (an overlay animation, so the
	 * ability's own animation keeps playing) and abilities that use all of it empty it. Returns where the water leaves
	 * the skin.
	 */
	public static Vec3 draw(LivingEntity e, AbilityDef def) {
		ItemStack skin = worn(e);
		AnimationSync.play(e, "water/waterskin_draw");
		BendingSounds.play(e, "item.waterskin_draw");
		if (def.waterskin() == AbilityDef.WaterskinUse.EMPTIES && !skin.isEmpty()) {
			skin.remove(ModItems.WATER);
			BendingSounds.play(e, "item.waterskin_empty");
		}
		double yaw = Math.toRadians(e.getYRot());
		// the bag hangs at the left hip
		Vec3 left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
		return e.position().add(left.scale(0.3)).add(0, 0.85, 0);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
		if (hit.getType() == HitResult.Type.BLOCK && level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
			if (full(stack)) return InteractionResult.PASS;
			if (level instanceof ServerLevel server && player instanceof ServerPlayer p) {
				BlockPos pos = hit.getBlockPos();
				if (!WaterSources.isSourceBlock(server, pos)) return InteractionResult.FAIL;
				stack.set(ModItems.WATER, Unit.INSTANCE);
				BendingSounds.play(p, "item.waterskin_fill");
				AnimationSync.play(p, "water/waterskin_fill");
				Fx.send(server, "water.splash", Vec3.atCenterOf(pos).add(0, 0.5, 0), 0.6f);
			}
			return InteractionResult.SUCCESS;
		}
		// anywhere else: put it on (the equippable component swaps it into the chest slot)
		return super.use(level, player, hand);
	}
}
