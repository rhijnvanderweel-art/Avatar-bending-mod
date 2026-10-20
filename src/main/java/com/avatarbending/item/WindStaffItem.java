package com.avatarbending.item;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * The wind staff, for air benders (and the avatar). Two modes:
 * <ul>
 * <li><b>Glide mode</b>: jump, then jump again in the air with the staff in hand and you glide on it, like with
 * elytra (the staff carries the vanilla glider component; {@code WindStaffGlideMixin} keeps it to air benders). While
 * gliding, right click boosts you forward (weaker than a firework, short cooldown); fireworks work too.</li>
 * <li><b>Weapon mode</b>: on the ground in fighting mode, right click on the base slot throws a staff air slash
 * instead of Gust (see AbilityRunner).</li>
 * </ul>
 * Held in the main hand it also makes air bending stronger (damage and range, see Modifiers).
 */
public class WindStaffItem extends Item {
	/** Public visual flag while gliding on the staff: every client draws the open glider and plays the glide loop. */
	public static final String GLIDE_VISUAL = "air.staff_glide";
	private static final Set<UUID> GLIDING = new HashSet<>();

	public WindStaffItem(Properties properties) {
		super(properties);
	}

	/** Air benders and the avatar may use the staff (read from the synced bender data, so it works on both sides). */
	public static boolean canUse(LivingEntity e) {
		BenderData d = e.getAttached(ModAttachments.BENDER);
		return d != null && (d.element() == Element.AIR || d.element() == Element.AVATAR);
	}

	public static boolean holds(LivingEntity e) {
		return e.getMainHandItem().getItem() instanceof WindStaffItem;
	}

	/** Gliding on the staff right now. */
	public static boolean gliding(LivingEntity e) {
		return e.isFallFlying() && holds(e) && canUse(e);
	}

	/** On the ground (or at least not gliding) with the staff: right click on the base slot slashes. */
	public static boolean weaponMode(LivingEntity e) {
		return holds(e) && canUse(e) && !e.isFallFlying();
	}

	/** Air abilities are stronger while the staff is in the main hand. */
	public static boolean empowers(LivingEntity e) {
		return holds(e) && canUse(e);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!canUse(player)) {
			if (player instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("message.avatarbending.staff.not_air"));
			return InteractionResult.FAIL;
		}
		if (player.isFallFlying()) {
			if (player instanceof ServerPlayer p) boost(p);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	/** A push forward along the view while gliding; weaker than a firework, with a short cooldown. */
	public static void boost(ServerPlayer p) {
		ItemStack stack = p.getMainHandItem();
		if (!(stack.getItem() instanceof WindStaffItem) || p.getCooldowns().isOnCooldown(stack)) return;
		ConfigTree c = BendingConfig.get();
		Vec3 look = p.getLookAngle();
		Vec3 v = p.getDeltaMovement();
		double strength = c.d("items.windStaff.boostStrength");
		// like a firework, towards a target speed along the view, but only once and weaker
		Vec3 push = look.scale(strength).add(look.scale(strength).subtract(v).scale(0.35));
		Motion.add(p, push);
		p.getCooldowns().addCooldown(stack, c.i("items.windStaff.boostCooldownTicks"));
		BendingSounds.play(p, "item.staff_boost");
		AnimationSync.play(p, "air/staff_boost");
		Fx.send(p.level(), "air.burst", p.position().add(0, 0.8, 0), look.scale(-1), 1.2f, 0xFFFFFF);
	}

	/** Server, every tick per player: starts and ends the glide's look (open glider, arms up, sound, burst). */
	public static void tick(ServerPlayer p) {
		boolean now = gliding(p);
		if (now == GLIDING.contains(p.getUUID())) return;
		if (now) {
			GLIDING.add(p.getUUID());
			BendingSounds.play(p, "item.staff_glide_start");
			AnimationSync.play(p, "air/staff_glide");
			Fx.send(p.level(), "air.burst", p.position().add(0, 0.5, 0), new Vec3(0, -1, 0), 1f, 0xFFFFFF);
		} else {
			GLIDING.remove(p.getUUID());
			AnimationSync.stop(p, "upper");
		}
		Benders.setPublic(p, Benders.publicState(p).withVisual(GLIDE_VISUAL, now ? 1 : 0));
	}

	public static void forget(UUID player) {
		GLIDING.remove(player);
	}
}
