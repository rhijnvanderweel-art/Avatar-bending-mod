package com.avatarbending.item;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.RuntimeState;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * The wind staff, for air benders (and the avatar). Decision 121: it is worn, not held.
 * <ul>
 * <li><b>Worn</b>: a right click puts it in the chest-plate slot (it is an equippable item for that slot), where nobody
 * sees it. Jump, then jump again in the air, and it opens on your back into a glider (the vanilla glider component;
 * {@code WindStaffGlideMixin} keeps it to air benders).</li>
 * <li><b>Boosts</b> while gliding (client: {@code GliderInput}, packet {@code GlideBoost}): a quick right click pushes
 * you forward ({@code boostStrength}, every {@code boostCooldownTicks}); holding right click fills a meter and letting
 * go throws you forward, the harder the fuller ({@code chargedBoostMin}..{@code chargedBoostMax}, every
 * {@code chargedCooldownTicks}). The two have their own cooldowns, so one can be used while the other recovers.</li>
 * <li><b>Weapon mode</b>: in the main hand, on the ground in fighting mode, right click on the base slot throws a
 * staff air slash instead of Gust (see AbilityRunner).</li>
 * </ul>
 * Worn or in the main hand it also makes air bending stronger (damage and range, see Modifiers).
 */
public class WindStaffItem extends Item {
	/** Public visual flag while gliding on the staff: every client draws the open glider and plays the glide loop. */
	public static final String GLIDE_VISUAL = "air.staff_glide";
	/** Cooldown ids of the two boosts (synced to the owner, so the glider's HUD can show them). */
	public static final String TAP_BOOST = "item.glider_boost", CHARGED_BOOST = "item.glider_charged_boost";
	private static final Set<UUID> GLIDING = new HashSet<>();

	public WindStaffItem(Properties properties) {
		super(properties);
	}

	/** Air benders and the avatar may use the staff (read from the synced bender data, so it works on both sides). */
	public static boolean canUse(LivingEntity e) {
		BenderData d = e.getAttached(ModAttachments.BENDER);
		return d != null && (d.element() == Element.AIR || d.element() == Element.AVATAR);
	}

	/** In the main hand (weapon mode). */
	public static boolean holds(LivingEntity e) {
		return e.getMainHandItem().getItem() instanceof WindStaffItem;
	}

	/** Worn in the chest-plate slot (decision 121: that is where it glides from). */
	public static boolean worn(LivingEntity e) {
		return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof WindStaffItem;
	}

	/** Gliding on the staff right now. */
	public static boolean gliding(LivingEntity e) {
		return e.isFallFlying() && worn(e) && canUse(e);
	}

	/** On the ground (or at least not gliding) with the staff in hand: right click on the base slot slashes. */
	public static boolean weaponMode(LivingEntity e) {
		return holds(e) && canUse(e) && !e.isFallFlying();
	}

	/** Air abilities are stronger while the staff is worn or in the main hand. */
	public static boolean empowers(LivingEntity e) {
		return (holds(e) || worn(e)) && canUse(e);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!canUse(player)) {
			if (player instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("message.avatarbending.staff.not_air"));
			return InteractionResult.FAIL;
		}
		// put it on (the equippable swap into the chest-plate slot)
		return super.use(level, player, hand);
	}

	/**
	 * A gust while gliding (decision 121). {@code charge} below 0: a tap, a push forward along the view; 0..1: the
	 * charged boost from the meter, from {@code chargedBoostMin} to {@code chargedBoostMax}. Each kind has its own
	 * cooldown; a boost still cooling down does nothing.
	 */
	public static void boost(ServerPlayer p, float charge) {
		if (!gliding(p)) return;
		boolean charged = charge >= 0;
		ConfigTree c = BendingConfig.get();
		RuntimeState r = Benders.runtime(p);
		long now = p.level().getGameTime();
		String id = charged ? CHARGED_BOOST : TAP_BOOST;
		if (r.onCooldown(id, now)) return;
		float k = Mth.clamp(charge, 0f, 1f);
		double strength = charged ? Mth.lerp(k, c.d("items.windStaff.chargedBoostMin"), c.d("items.windStaff.chargedBoostMax"))
				: c.d("items.windStaff.boostStrength");
		Vec3 look = p.getLookAngle();
		Vec3 v = p.getDeltaMovement();
		// like a firework, towards a target speed along the view, but at once
		Vec3 push = look.scale(strength).add(look.scale(strength).subtract(v).scale(0.35));
		Motion.add(p, push);
		r.startCooldown(id, now, c.i(charged ? "items.windStaff.chargedCooldownTicks" : "items.windStaff.boostCooldownTicks"));
		AnimationSync.play(p, "air/staff_boost");
		if (charged) {
			BendingSounds.play(p, "item.glider_charged_boost");
			// a ring of air bursts off the glider, everyone near sees it
			Fx.send(p.level(), "air.glider_charged", p.position().add(0, 0.8, 0), look, 0.6f + k, 0xFFFFFF);
		} else {
			BendingSounds.play(p, "item.staff_boost");
			Fx.send(p.level(), "air.burst", p.position().add(0, 0.8, 0), look.scale(-1), 1.2f, 0xFFFFFF);
		}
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
