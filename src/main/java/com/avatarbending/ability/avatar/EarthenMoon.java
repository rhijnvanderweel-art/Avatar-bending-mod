package com.avatarbending.ability.avatar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.EarthenMoonEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.util.Motion;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.Craters;

/**
 * Earthen Moon (Avatar State, earth 4-8; decision 109). Slowly, over {@code formTicks} (about 25 seconds), the avatar
 * tears the ground around them out block by block ({@code gatherBlocksPerTick} real blocks within
 * {@code gatherRadius}, up to {@code maxHardness}) and packs it into a ball high above ({@code height}), growing to
 * {@code radius}. The ball is drawn from a block shape modelled in Blender, built from its heart outwards, its blocks
 * wearing the textures of the {@code paletteSize} kinds of block torn up most (decision 113). Creatures near the
 * ground within {@code gatherRadius} are swept up into it and held inside. When the ball is complete it is hurled at
 * the spot the avatar looks at that moment ({@code range}, {@code fallTicks}) and smashes down: whoever it lands on
 * directly takes {@code damageDirect}, anyone carried inside {@code damageInside}, everyone else within
 * {@code nearRadius} still a lot ({@code damageNear}, less further out); worn gear with durability loses
 * {@code armorDamage}. It leaves a giant crater ({@code craterScale} times as wide as the moon, cracks running out of it; decision 115), with an
 * earthquake and impact frames for all.
 */
final class EarthenMoon extends AvatarMove {
	private EarthenMoonEntity ball;
	/** Creatures carried in the ball, with where they sit relative to its centre. */
	private final Map<UUID, Vec3> carried = new HashMap<>();
	private final Map<UUID, LivingEntity> carriedEntities = new HashMap<>();
	private long colorR, colorG, colorB, colorN;
	/** How many of each kind of block went into the ball: its palette. */
	private final Map<BlockState, Integer> torn = new HashMap<>();
	private Vec3 target;
	private boolean thrown;
	private boolean landed;
	private int landedAt;

	EarthenMoon(Bender bender) {
		super(bender, Abilities.EARTHEN_MOON);
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		ball = ModEntities.EARTHEN_MOON.create(level(), EntitySpawnReason.TRIGGERED);
		if (ball == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		Vec3 at = entity().position().add(0, c.d("height"), 0);
		ball.init(bender, def, harmless());
		ball.setPos(at.x, at.y, at.z);
		ball.setColor(0x7A6A55);
		ball.setup(c.i("formTicks") + c.i("fallTicks") + 60, c.f("radius"));
		level().addFreshEntity(ball);
		holdStill(true);
		// decision 115: the forming is now short enough to be shot as a cutscene on the avatar's screen
		cutscene("earthen_moon", c.i("formTicks"));
		playAnim("avatar/earthen_moon_raise");
		cue("earth.earthen_moon_start");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (ball == null || ball.isRemoved()) {
			finish(landed ? EndReason.FINISHED : EndReason.INTERRUPTED);
			return;
		}
		int form = c.i("formTicks");
		if (!thrown) {
			double f = Math.min(1.0, age / (double) form);
			ball.setSize((float) Math.max(0.5, c.d("radius") * Math.cbrt(f)));
			ball.setBuild((float) f);
			if (!harmless()) {
				gather(c);
				sweepUp(c);
			}
			if (age % 20 == 1) ball.setPalette(palette(c.i("paletteSize")));
			if (age % 40 == 0) {
				playAnim("avatar/earthen_moon_raise_loop");
				cue("earth.earthen_moon_grind");
				Cinematics.shake(level(), entity().position(), c.d("gatherRadius") + 30, 0.25f, 40);
			}
			if (age >= form) throwBall(c);
		} else if (!landed && ball.flight() >= 1.0) {
			land(c);
		}
		holdCarried();
		if (landed && age - landedAt > 20) {
			ball.discard();
			finish(EndReason.FINISHED);
		}
	}

	/** Real blocks from the ground fly up into the ball (with mobGriefing off they are only looked at, for its look). */
	private void gather(ConfigTree.Section c) {
		ServerLevel level = level();
		boolean griefing = BlockJobs.griefing(level);
		Vec3 me = entity().position();
		double r = c.d("gatherRadius");
		float hardness = (float) c.d("maxHardness");
		for (int k = 0; k < c.i("gatherBlocksPerTick"); k++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			double d = c.d("gatherInner") + Math.sqrt(level.getRandom().nextDouble()) * (r - c.d("gatherInner"));
			int x = (int) Math.floor(me.x + Math.cos(a) * d), z = (int) Math.floor(me.z + Math.sin(a) * d);
			BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
			BlockState st = level.getBlockState(top);
			if (!BlockJobs.breakable(level, top, st, hardness)) continue;
			torn.merge(st, 1, Integer::sum);
			if (!griefing) continue;
			MapColor mc = st.getMapColor(level, top);
			if (mc != null && mc.col != 0) {
				colorR += (mc.col >> 16) & 0xFF;
				colorG += (mc.col >> 8) & 0xFF;
				colorB += mc.col & 0xFF;
				colorN++;
			}
			BlockJobs.blast(level, top, hardness);
			if (k % 3 == 0) {
				farFx(level, "earth.earthen_moon_chunk", Vec3.atCenterOf(top), ball.position().subtract(Vec3.atCenterOf(top)),
						1f, mc == null ? 0x7A6A55 : mc.col, 128);
			}
		}
		if (colorN > 0 && age % 10 == 0) {
			int col = (int) (colorR / colorN) << 16 | (int) (colorG / colorN) << 8 | (int) (colorB / colorN);
			ball.setColor(col);
		}
	}

	/** The most common blocks in the ball, as "block state id:count,..." for the renderer. */
	private String palette(int size) {
		StringBuilder out = new StringBuilder();
		torn.entrySet().stream().sorted(Map.Entry.<BlockState, Integer>comparingByValue().reversed()).limit(size).forEach(e -> {
			if (!out.isEmpty()) out.append(',');
			out.append(net.minecraft.world.level.block.Block.getId(e.getKey())).append(':').append(e.getValue());
		});
		return out.toString();
	}

	/** Creatures on the ground nearby are pulled up into the ball. */
	private void sweepUp(ConfigTree.Section c) {
		ServerLevel level = level();
		Vec3 me = entity().position();
		double r = c.d("gatherRadius");
		double radius = ball.size();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(me, me).inflate(r, 0, r).expandTowards(0, c.d("height") + 40, 0).move(0, -4, 0),
				e -> e != entity() && e.isAlive() && !e.isSpectator() && !carried.containsKey(e.getUUID()))) {
			Vec3 toBall = ball.position().subtract(e.position());
			if (toBall.length() <= radius + 1.5) {
				// caught: it sits somewhere inside from now on
				Vec3 spot = e.position().subtract(ball.position());
				double len = spot.length();
				carried.put(e.getUUID(), len < 1e-3 ? Vec3.ZERO : spot.scale(Math.min(1.0, radius * 0.6 / len)));
				carriedEntities.put(e.getUUID(), e);
				continue;
			}
			double flat = Math.hypot(e.getX() - me.x, e.getZ() - me.z);
			if (flat > r) continue;
			Motion.set(e, toBall.normalize().scale(c.d("liftSpeed")));
			e.resetFallDistance();
		}
	}

	private void holdCarried() {
		carriedEntities.values().removeIf(e -> !e.isAlive() || e.isRemoved());
		for (LivingEntity e : carriedEntities.values()) {
			Vec3 spot = ball.position().add(carried.get(e.getUUID()));
			if (e instanceof net.minecraft.server.level.ServerPlayer p) p.teleportTo(spot.x, spot.y, spot.z);
			else e.setPos(spot.x, spot.y, spot.z);
			Motion.set(e, Vec3.ZERO);
			e.resetFallDistance();
		}
	}

	private void throwBall(ConfigTree.Section c) {
		thrown = true;
		target = aimPoint(c.d("range"));
		ball.flyTo(target, c.i("fallTicks"));
		holdStill(false);
		playAnim("avatar/earthen_moon_throw");
		cue("earth.earthen_moon_throw");
	}

	private void land(ConfigTree.Section c) {
		landed = true;
		landedAt = age;
		ServerLevel level = level();
		Vec3 at = target;
		double radius = c.d("radius");
		double near = c.d("nearRadius");
		boolean hit = false;
		if (!harmless()) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(near),
					e -> e != entity() && e.isAlive() && !e.isSpectator())) {
				double d = e.position().distanceTo(at);
				float dmg;
				if (carried.containsKey(e.getUUID())) dmg = c.f("damageInside");
				else if (d <= radius) dmg = c.f("damageDirect");
				else if (d <= near) dmg = (float) (c.d("damageNear") * (1.0 - 0.6 * (d - radius) / Math.max(1, near - radius)));
				else continue;
				if (BendingDamage.pierce(bender, e, def, BendingDamage.Kind.EARTH, dmg) > 0) hit = true;
				wearOut(e, c.i("armorDamage"));
				BendingDamage.knockback(bender, e, e.position().subtract(at), 2.0, 0.9);
			}
			// the crater is craterScale times as wide as the moon itself (decision 115)
			Craters.blast(level, BlockPos.containing(at), c.d("radius") * c.d("craterScale"), c.d("craterDepth"), (float) c.d("craterHardness"), false,
					c.i("fissures"));
		}
		carried.clear();
		carriedEntities.clear();
		farFx(level, "earth.earthen_moon_impact", at, Vec3.ZERO, (float) (c.d("radius") * c.d("craterScale")), ball.color(), c.d("shakeRadius"));
		cue("earth.earthen_moon_impact");
		Cinematics.quake(level, at, c.d("shakeRadius"), c);
		Cinematics.impactFrame(level, at, c.d("shakeRadius") * 0.7, 6);
		fired(hit);
		startCooldown();
	}

	/** Everything worn with durability (armour, the held weapon, a shield) is badly damaged. */
	private static void wearOut(LivingEntity e, int amount) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack stack = e.getItemBySlot(slot);
			if (!stack.isEmpty() && stack.isDamageableItem()) stack.hurtAndBreak(amount, e, slot);
		}
	}

	@Override
	protected void end(EndReason reason) {
		torn.clear();
		carried.clear();
		carriedEntities.clear();
		if (ball != null && !ball.isRemoved() && reason != EndReason.FINISHED) ball.discard();
	}
}
