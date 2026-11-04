package com.avatarbending.ability.elite;

import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.world.Scheduler;

/**
 * The entry into elite mode (decision 119): a cutscene on the bender's own screen (shot in Blender,
 * {@code cutscene/elite_<element>.json}) while everyone around sees it happen ({@code elite.enter}, drawn by the
 * client's EliteFx), with lines the bender "says" above the hotbar, different each time ({@code elite.phrases}).
 * <ul>
 * <li>Water: drops of water gather out of the air and circle the bender, growing; a stamp and they all shatter.</li>
 * <li>Air: a beam of wind strikes down on the bender from the sky and roars on; a stamp and it stops dead.</li>
 * <li>Fire: fire catches at the bender's feet and climbs until it wraps them five blocks high; the arms sweep it away.</li>
 * <li>Earth: spikes of rock close in round the bender until they are walled in, boulders rain down onto the spikes
 * until it is all buried, then the bender blasts the whole mound apart.</li>
 * </ul>
 * The bender is held still and cannot be hurt meanwhile (the cutscene's {@link com.avatarbending.combat.CutsceneGuard});
 * at the climax ({@code elite.entry.<element>.climax}) whatever stands close by is thrown back a little.
 */
public final class EliteEntry {
	private static final Identifier STILL = AvatarBending.id("elite_entry_still");
	private static final Identifier NO_JUMP = AvatarBending.id("elite_entry_no_jump");

	private EliteEntry() {
	}

	private static ConfigTree.Section cfg(Element e) {
		return EliteMode.cfg().sub("entry").sub(e.name().toLowerCase(java.util.Locale.ROOT));
	}

	/** How long the entry cutscene of {@code e} lasts. */
	public static int ticks(Element e) {
		return cfg(e).i("ticks");
	}

	public static String scene(Element e) {
		return "elite_" + e.name().toLowerCase(java.util.Locale.ROOT);
	}

	public static void play(ServerPlayer p, Element e, int ticks) {
		ConfigTree.Section c = cfg(e);
		ServerLevel level = p.level();
		String name = e.name().toLowerCase(java.util.Locale.ROOT);
		hold(p, true);
		Cinematics.cutscene(p, scene(e), ticks);
		AnimationSync.play(p, "elite/" + name + "_enter");
		Vec3 at = p.position();
		Vec3 look = p.getLookAngle();
		Fx.sendSeeded(level, "elite.enter", at, new Vec3(look.x, 0, look.z), ticks, e.ordinal(), p.getId(),
				EliteMode.cfg().d("fxRange"));
		// the lines they say: picked on the client from this number, so every entry sounds a little different
		Fx.sendTo(p, "elite.phrases", at, Vec3.ZERO, ticks, e.ordinal());
		BendingSounds.play(level, at.add(0, 1, 0), "elite.enter_" + name, 1.2f);
		int climax = c.i("climax");
		UUID id = p.getUUID();
		Scheduler.later(climax, () -> {
			BendingSounds.play(level, at.add(0, 1, 0), "elite.climax_" + name, 1.4f);
			Cinematics.shake(level, at, 24, c.f("shake"), 16);
			ServerPlayer q = level.getServer().getPlayerList().getPlayer(id);
			Bender b = q == null ? null : Benders.of(q);
			if (b == null) return;
			double r = c.d("pushRadius");
			for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
					o -> o != q && o.isAlive() && o.position().distanceTo(at) <= r)) {
				BendingDamage.knockback(b, other, other.position().subtract(at), c.d("push"), 0.35);
			}
		});
		Scheduler.later(ticks, () -> {
			ServerPlayer q = level.getServer().getPlayerList().getPlayer(id);
			if (q != null) hold(q, false);
		});
	}

	static void hold(LivingEntity e, boolean on) {
		if (on) {
			Attr.set(e, Attributes.MOVEMENT_SPEED, STILL, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Attr.set(e, Attributes.JUMP_STRENGTH, NO_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(e, Attributes.MOVEMENT_SPEED, STILL);
			Attr.clear(e, Attributes.JUMP_STRENGTH, NO_JUMP);
		}
	}
}
