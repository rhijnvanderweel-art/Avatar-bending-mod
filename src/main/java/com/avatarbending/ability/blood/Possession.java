package com.avatarbending.ability.blood;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.Restraints;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.TestModes;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.DamageReducers;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.mixin.MannequinAccess;
import com.avatarbending.mixin.MobAccess;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.world.Scheduler;

/**
 * Puppet Master used by a player (decision 107): the bloodbender takes over the body of a player or of one of the
 * allowed mobs ({@code possessTypes}) and plays as them for {@code possessTicks}.
 * <ul>
 * <li>The bloodbender's player moves into the target's place and view. They get the target's inventory, ender chest,
 * experience, health and hunger (a mob: what it really carries, see {@link #mobInventory}) and can do everything a
 * player can. Everything they change is written back into the target at the end.</li>
 * <li>A possessed player becomes a spectator whose camera is locked onto the bloodbender: they can only watch. Others
 * see the bloodbender with the target's skin and name ({@link PossessionData.Disguise}).</li>
 * <li>A possessed mob stays in the world as the visible body: it follows the bloodbender, shows what they hold and
 * wear, cannot be hit or pushed (hits land on the bloodbender, whose own model is hidden), and its AI is off. The
 * bloodbender is scaled to its size, so the view is from its eyes.</li>
 * <li>The bloodbender's own body stays behind as a mannequin in the bloodbending pose. Hits on it (and on the possessed
 * body) are softened by {@code possessDamageReduction}. If the bloodbender's own health runs out they wake up and die;
 * if the possessed body dies, the bloodbender wakes up and the target dies.</li>
 * </ul>
 * It ends after {@code possessTicks}, when the bloodbender presses Puppet Master again, walks the body more than
 * {@code possessMaxDistance} from their own, changes dimension, or either player leaves. Then come the cooldown
 * ({@code possessCooldown}) and the burn-out. NPC bloodbenders (Hama) keep the old Puppet Master.
 */
public final class Possession {
	/** Visual flag on a possessed mob: the possessor's entity id (not pushable, not pickable, see LivingEntityMixin). */
	public static final String BODY_VISUAL = "blood.possessed";
	/** Tag on the bloodbender's left-behind mannequin and on possessed mobs, so leftovers of a crash are cleaned up on load. */
	private static final String SHELL_TAG = "avatarbending_shell";
	private static final String BODY_TAG = "avatarbending_possessed";
	private static final Identifier MAX_HEALTH = AvatarBending.id("possession_health");
	private static final Identifier SCALE = AvatarBending.id("possession_scale");
	private static final String SECTION = "abilities.blood.puppet_master";

	private static final Map<UUID, Possession> BY_USER = new ConcurrentHashMap<>();
	private static final Map<UUID, Possession> BY_TARGET = new ConcurrentHashMap<>();
	private static final Map<UUID, Possession> BY_SHELL = new ConcurrentHashMap<>();

	private final ServerPlayer user;
	private final LivingEntity target;
	private final PossessionData.Backup own;
	private Mannequin shell;
	/** A possessed player's game mode before. */
	private GameType targetMode;
	/** Arrows that only exist for the possession (a skeleton's quiver): they are not dropped at the end. */
	private ItemStack ammo = ItemStack.EMPTY;
	/** A mob's own inventory (villager, piglin, pillager) sits in the main inventory from slot 9 on. */
	private int carrierSlots;
	private float ownHealth;
	private long lastShellHit = -100;
	private int age;
	private boolean ended;

	private Possession(ServerPlayer user, LivingEntity target) {
		this.user = user;
		this.target = target;
		this.own = PossessionData.Backup.of(user);
		this.ownHealth = user.getHealth();
	}

	// ================================================================== rules and queries

	public static void init() {
		// hits on the bloodbender while possessing (in the body they took) are softened too
		DamageReducers.add((target, source, amount) -> BY_USER.containsKey(target.getUUID())
				? amount * (1f - BendingConfig.get().f(SECTION + ".possessDamageReduction")) : amount);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			Possession shellOf = BY_SHELL.get(entity.getUUID());
			if (shellOf != null) {
				shellOf.hitShell(source, amount);
				return false;
			}
			// a possessed mob is only the look of the body: what hits it is meant for the bloodbender inside
			return !BY_TARGET.containsKey(entity.getUUID()) || entity instanceof ServerPlayer;
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			Possession p = BY_USER.get(entity.getUUID());
			if (p == null) return true;
			p.end(source, null); // the body dies, not the bloodbender: they wake up in their own
			return false;
		});
		// leftovers of a server that stopped without ending a possession: the mannequin goes, the mob gets its gravity back
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.entityTags().contains(SHELL_TAG) && !BY_SHELL.containsKey(entity.getUUID())) entity.discard();
			if (entity.entityTags().contains(BODY_TAG) && !BY_TARGET.containsKey(entity.getUUID())) {
				entity.removeTag(BODY_TAG);
				entity.setNoGravity(false);
			}
		});
	}

	/** Can a player possess this creature: another player (not a spectator) or one of {@code possessTypes}? */
	public static boolean canPossess(LivingEntity e) {
		if (involved(e)) return false;
		if (e instanceof ServerPlayer p) return !p.isSpectator();
		String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
		for (String allowed : BendingConfig.get().strings(SECTION + ".possessTypes")) {
			if (allowed.equals(id) || ("minecraft:" + allowed).equals(id)) return true;
		}
		return false;
	}

	/** Possessing someone, being possessed, or being a bloodbender's left-behind body. */
	public static boolean involved(LivingEntity e) {
		return BY_USER.containsKey(e.getUUID()) || BY_TARGET.containsKey(e.getUUID()) || BY_SHELL.containsKey(e.getUUID());
	}

	public static boolean isPossessing(LivingEntity e) {
		return BY_USER.containsKey(e.getUUID());
	}

	/** The bloodbender lets go (Puppet Master pressed again). */
	public static void release(LivingEntity user) {
		Possession p = BY_USER.get(user.getUUID());
		if (p != null) p.end(null, null);
	}

	/** A player leaves the server: whatever possession they are part of ends before they are saved. */
	public static void onLeave(ServerPlayer player) {
		Possession p = BY_USER.get(player.getUUID());
		if (p == null) p = BY_TARGET.get(player.getUUID());
		if (p != null) p.end(null, null);
	}

	/** Server stopping: everything goes back before the players are saved. */
	public static void endAll() {
		for (Possession p : new ArrayList<>(BY_USER.values())) p.end(null, null);
	}

	/** A player joins with leftovers of a possession the server never ended (a crash): they get their own things back. */
	public static void onJoin(ServerPlayer p) {
		PossessionData.Backup backup = p.getAttached(ModAttachments.POSSESSION_BACKUP);
		if (backup != null && !BY_USER.containsKey(p.getUUID())) {
			p.removeAttached(ModAttachments.POSSESSION_BACKUP);
			backup.restore(p);
			ServerLevel home = p.level().getServer().getLevel(backup.dimension());
			if (home != null) p.teleport(new TeleportTransition(home, backup.pos(), Vec3.ZERO, backup.yaw(), backup.pitch(), TeleportTransition.DO_NOTHING));
		}
		GameType mode = p.getAttached(ModAttachments.POSSESSED_MODE);
		if (mode != null && !BY_TARGET.containsKey(p.getUUID())) {
			p.removeAttached(ModAttachments.POSSESSED_MODE);
			p.setGameMode(mode);
			p.setCamera(p);
		}
		p.removeAttached(ModAttachments.DISGUISE);
	}

	public static void tickAll() {
		for (Possession p : new ArrayList<>(BY_USER.values())) p.tick();
	}

	// ================================================================== starting

	/** Takes over {@code target}. Returns false (and changes nothing) if it cannot be done. */
	public static boolean begin(ServerPlayer user, LivingEntity target) {
		if (user == target || involved(user) || !canPossess(target) || !(user.level() instanceof ServerLevel level)) return false;
		ConfigTree.Section c = BendingConfig.get().section(SECTION);
		Possession p = new Possession(user, target);
		Vec3 at = target.position();
		float yaw = target.getYRot(), pitch = target.getXRot();
		user.stopRiding();
		user.closeContainer();
		target.stopRiding();
		target.ejectPassengers();
		AbilityRunner.endAll(target, EndReason.RESTRAINED);
		user.setAttached(ModAttachments.POSSESSION_BACKUP, p.own);
		p.spawnShell(level);

		// the body's things in the bloodbender's hands
		if (target instanceof ServerPlayer t) {
			t.closeContainer();
			PossessionData.paste(PossessionData.copy(t.getInventory()), user.getInventory());
			PossessionData.paste(PossessionData.copy(t.getEnderChestInventory()), user.getEnderChestInventory());
			PossessionData.setXp(user, t.experienceLevel, t.experienceProgress, t.totalExperience);
			user.getFoodData().setFoodLevel(t.getFoodData().getFoodLevel());
			user.getFoodData().setSaturation(t.getFoodData().getSaturationLevel());
		} else {
			p.mobInventory(c);
			user.getEnderChestInventory().clearContent(); // a mob has no ender chest
			PossessionData.setXp(user, 0, 0f, 0);
			user.getFoodData().setFoodLevel(20); // nor hunger
			user.getFoodData().setSaturation(5f);
			// relative to a standing player (1.8 high), whatever pose the bloodbender is in
			Attr.set(user, Attributes.SCALE, SCALE, target.getBbHeight() / 1.8 - 1.0, AttributeModifier.Operation.ADD_VALUE);
		}
		Attr.set(user, Attributes.MAX_HEALTH, MAX_HEALTH, target.getMaxHealth() - user.getMaxHealth(), AttributeModifier.Operation.ADD_VALUE);
		user.setHealth(target.getHealth());
		user.teleport(new TeleportTransition(level, at, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
		user.resetFallDistance();

		// the body itself
		if (target instanceof ServerPlayer t) {
			p.targetMode = t.gameMode();
			t.setAttached(ModAttachments.POSSESSED_MODE, p.targetMode);
			t.setGameMode(GameType.SPECTATOR);
			if (inLevel(t)) t.setCamera(user);
			user.setAttached(ModAttachments.DISGUISE, new PossessionData.Disguise(0, Optional.of(t.getUUID()), t.getName().getString()));
		} else {
			if (target instanceof Mob mob) {
				mob.getNavigation().stop();
				mob.setTarget(null);
			}
			target.addTag(BODY_TAG);
			target.setNoGravity(true);
			target.noPhysics = true;
			Benders.setPublic(target, Benders.publicState(target).withVisual(BODY_VISUAL, user.getId()));
			user.setAttached(ModAttachments.DISGUISE, new PossessionData.Disguise(target.getId(), Optional.empty(), ""));
		}
		Restraints.restrain(target, Restraints.Kind.PUPPETED, 10);
		if (target instanceof Mob mob) ((MobAccess) mob).avatarbending$updateControlFlags();

		BY_USER.put(user.getUUID(), p);
		BY_TARGET.put(target.getUUID(), p);
		Fx.send(level, "blood.seize", at.add(0, target.getBbHeight() * 0.5, 0), Vec3.ZERO,
				Math.max(target.getBbWidth(), target.getBbHeight()), target.getId());
		BendingSounds.play(level, at, "blood.possess", 1f);
		if (target instanceof ServerPlayer t) t.sendOverlayMessage(Component.translatable("message.avatarbending.possessed", user.getName()));
		return true;
	}

	/** A camera needs a player who is really in the world (the CI test's fake players are not). */
	private static boolean inLevel(ServerPlayer p) {
		return p.level().getPlayerByUUID(p.getUUID()) == p;
	}

	/** The bloodbender's own body stays where they stood: a mannequin with their skin, clothes and the bloodbending pose. */
	private void spawnShell(ServerLevel level) {
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("mannequin"));
		if (!(type.create(level, EntitySpawnReason.TRIGGERED) instanceof Mannequin m)) return;
		MannequinAccess access = (MannequinAccess) m;
		access.avatarbending$setProfile(ResolvableProfile.createResolved(user.getGameProfile()));
		access.avatarbending$setImmovable(true);
		access.avatarbending$setHideDescription(true);
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
				EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			m.setItemSlot(slot, user.getItemBySlot(slot).copy());
		}
		m.setCustomName(user.getName());
		m.setCustomNameVisible(true);
		m.addTag(SHELL_TAG);
		m.snapTo(user.getX(), user.getY(), user.getZ(), user.getYRot(), 0f);
		m.setYHeadRot(user.getYHeadRot());
		m.yBodyRot = user.getYRot();
		// known before it is added: adding it fires ENTITY_LOAD, whose leftover cleanup would remove an unknown shell
		BY_SHELL.put(m.getUUID(), this);
		if (!level.addFreshEntity(m) || m.isRemoved()) {
			BY_SHELL.remove(m.getUUID());
			m.discard();
			return;
		}
		shell = m;
		AnimationSync.play(m, "blood/puppet_master_start");
		Scheduler.later(10, () -> {
			if (!m.isRemoved()) AnimationSync.play(m, "blood/puppet_master_loop");
		});
	}

	/**
	 * What a mob really carries: its hands and armour, a quiver for a bow or crossbow ({@code possessArrows}; tipped
	 * the way strays, bogged and parched shoot), and the inventory of villagers, traders, piglins and pillagers.
	 */
	private void mobInventory(ConfigTree.Section c) {
		Inventory inv = user.getInventory();
		inv.clearContent();
		inv.setItem(inv.getSelectedSlot(), target.getMainHandItem().copy());
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
				EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			user.setItemSlot(slot, target.getItemBySlot(slot).copy());
		}
		if (target instanceof InventoryCarrier carrier) {
			SimpleContainer own = carrier.getInventory();
			carrierSlots = Math.min(own.getContainerSize(), Inventory.INVENTORY_SIZE - 9);
			for (int k = 0; k < carrierSlots; k++) inv.setItem(9 + k, own.getItem(k).copy());
		}
		if (target.getMainHandItem().getItem() instanceof ProjectileWeaponItem && c.i("possessArrows") > 0) {
			String id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
			ItemStack arrows = switch (id) {
				case "stray" -> PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.SLOWNESS);
				case "bogged" -> PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
				case "parched" -> PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.WEAKNESS);
				default -> new ItemStack(Items.ARROW);
			};
			arrows.setCount(Math.min(c.i("possessArrows"), 64));
			ammo = arrows.copy();
			for (int k = 0; k < 9; k++) {
				if (inv.getItem(k).isEmpty()) {
					inv.setItem(k, arrows);
					return;
				}
			}
			inv.add(arrows);
		}
	}

	// ================================================================== while it lasts

	private void tick() {
		if (ended) return;
		age++;
		ConfigTree.Section c = BendingConfig.get().section(SECTION);
		ServerLevel level = user.level();
		boolean targetGone = !target.isAlive() || target.isRemoved() || target.level() != level
				|| (target instanceof ServerPlayer t && (t.hasDisconnected() || !t.isSpectator()));
		Vec3 home = own.pos();
		if (!user.isAlive() || user.isRemoved() || user.hasDisconnected() || targetGone || level.dimension() != own.dimension()
				|| (shell != null && shell.isRemoved()) || age > c.i("possessTicks")
				|| user.position().distanceTo(home) > c.d("possessMaxDistance")) {
			end(null, null);
			return;
		}
		Restraints.restrain(target, Restraints.Kind.PUPPETED, 10);
		if (target instanceof ServerPlayer t) {
			if (t.getCamera() != user && inLevel(t)) t.setCamera(user); // sneaking or clicking someone does not let them out
		} else {
			// the mob is the look of the body: it stands where the bloodbender stands, wearing what they wear
			target.snapTo(user.getX(), user.getY(), user.getZ(), user.getYRot(), user.getXRot());
			target.setYHeadRot(user.getYHeadRot());
			target.yBodyRot = user.yBodyRot;
			target.setDeltaMovement(Vec3.ZERO);
			target.resetFallDistance();
			target.clearFire();
			for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
					EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
				ItemStack worn = user.getItemBySlot(slot);
				if (!ItemStack.matches(worn, target.getItemBySlot(slot))) target.setItemSlot(slot, worn.copy());
			}
			if (target instanceof Mob mob) mob.setAggressive(user.isUsingItem()); // a skeleton draws its bow
		}
		if (age % 20 == 0) {
			int left = (c.i("possessTicks") - age + 19) / 20;
			user.sendOverlayMessage(Component.translatable("message.avatarbending.possessing", target.getName(), left));
		}
		if (age % 10 == 0 && shell != null) {
			Fx.send(level, "blood.pulse", shell.position().add(0, 1.0, 0), Vec3.ZERO, 1f, shell.getId());
		}
	}

	/** A hit on the bloodbender's own body: their own health (kept aside) takes it, softened. */
	private void hitShell(DamageSource source, float amount) {
		if (ended || shell == null || amount <= 0) return;
		long now = shell.level().getGameTime();
		if (now - lastShellHit < 10) return; // the usual moment of invulnerability after a hit
		lastShellHit = now;
		ownHealth -= amount * (1f - BendingConfig.get().f(SECTION + ".possessDamageReduction"));
		if (shell.level() instanceof ServerLevel level) {
			Fx.send(level, "blood.pulse", shell.position().add(0, 1.0, 0), Vec3.ZERO, 1.5f, shell.getId());
			BendingSounds.play(level, shell.position(), "npc.hurt", 1f);
		}
		if (ownHealth <= 0) end(null, source);
	}

	// ================================================================== ending

	/**
	 * Gives everything back. {@code bodyKilled}: the possessed body died (that damage), so the target dies once it is
	 * itself again. {@code ownKilled}: the bloodbender's own body was killed, so they die once they are back in it.
	 */
	private void end(DamageSource bodyKilled, DamageSource ownKilled) {
		if (ended) return;
		ended = true;
		BY_USER.remove(user.getUUID(), this);
		BY_TARGET.remove(target.getUUID(), this);
		if (shell != null) BY_SHELL.remove(shell.getUUID(), this);
		ServerLevel bodyLevel = user.level();
		Vec3 bodyPos = user.position();
		float yaw = user.getYRot(), pitch = user.getXRot();
		float bodyHealth = Math.max(1f, user.getHealth());
		user.closeContainer();

		// what the bloodbender did with the body stays with the body
		if (target instanceof ServerPlayer t) {
			PossessionData.paste(PossessionData.copy(user.getInventory()), t.getInventory());
			PossessionData.paste(PossessionData.copy(user.getEnderChestInventory()), t.getEnderChestInventory());
			PossessionData.setXp(t, user.experienceLevel, user.experienceProgress, user.totalExperience);
			t.getFoodData().setFoodLevel(user.getFoodData().getFoodLevel());
			t.getFoodData().setSaturation(user.getFoodData().getSaturationLevel());
			t.removeAttached(ModAttachments.POSSESSED_MODE);
			t.setGameMode(targetMode == null || targetMode == GameType.SPECTATOR ? GameType.SURVIVAL : targetMode);
			t.setCamera(t);
			t.teleport(new TeleportTransition(bodyLevel, bodyPos, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
			t.setHealth(Math.min(bodyHealth, t.getMaxHealth()));
			t.resetFallDistance();
		} else {
			giveBackToMob(bodyLevel, bodyPos, yaw, pitch);
			target.setHealth(Math.min(bodyHealth, target.getMaxHealth()));
		}
		Restraints.release(target, Restraints.Kind.PUPPETED);

		// and the bloodbender wakes up in their own body
		Attr.clear(user, Attributes.MAX_HEALTH, MAX_HEALTH);
		Attr.clear(user, Attributes.SCALE, SCALE);
		user.removeAttached(ModAttachments.DISGUISE);
		user.removeAttached(ModAttachments.POSSESSION_BACKUP);
		own.restore(user);
		user.setHealth(Math.max(1f, Math.min(ownHealth, user.getMaxHealth())));
		ServerLevel home = user.level().getServer().getLevel(own.dimension());
		if (home == null) home = bodyLevel;
		user.teleport(new TeleportTransition(home, own.pos(), Vec3.ZERO, own.yaw(), own.pitch(), TeleportTransition.DO_NOTHING));
		user.resetFallDistance();
		if (shell != null) shell.discard();
		AnimationSync.play(user, "blood/puppet_master_end");
		BendingSounds.play(home, own.pos(), "blood.release", 1f);
		Fx.send(bodyLevel, "blood.release", bodyPos.add(0, target.getBbHeight() * 0.5, 0), Vec3.ZERO, 1f, target.getId());

		PlayerBender bender = new PlayerBender(user);
		ConfigTree.Section c = BendingConfig.get().section(SECTION);
		if (!TestModes.noCooldowns(bender)) bender.runtime().startCooldown(Abilities.PUPPET_MASTER.id(), bender.now(), c.i("possessCooldown"));
		Bloodbending.burnOut(user, c.i("burnOutTicks"));

		if (bodyKilled != null && target.isAlive()) {
			// the body dies by the bloodbender's hand (kill credit, the evil meter), wherever it fell
			DamageSource blood = new DamageSource(bodyLevel.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
					.getOrThrow(BendingDamage.Kind.BLOOD.key()), user, user);
			target.hurtServer(bodyLevel, blood, Float.MAX_VALUE);
		}
		if (ownKilled != null && user.isAlive()) user.hurtServer(user.level(), ownKilled, Float.MAX_VALUE);
	}

	/** The mob gets back its body, what the bloodbender left in its hands and armour, and its own inventory; the rest drops. */
	private void giveBackToMob(ServerLevel level, Vec3 pos, float yaw, float pitch) {
		Inventory inv = user.getInventory();
		target.snapTo(pos.x, pos.y, pos.z, yaw, pitch);
		target.setYHeadRot(yaw);
		target.noPhysics = false;
		target.setNoGravity(false);
		target.removeTag(BODY_TAG);
		Benders.setPublic(target, Benders.publicState(target).withVisual(BODY_VISUAL, 0));
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
				EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			target.setItemSlot(slot, user.getItemBySlot(slot).copy());
		}
		if (target instanceof InventoryCarrier carrier) {
			SimpleContainer own = carrier.getInventory();
			for (int k = 0; k < own.getContainerSize(); k++) own.setItem(k, k < carrierSlots ? inv.getItem(9 + k).copy() : ItemStack.EMPTY);
		}
		// everything else the bloodbender picked up drops at the mob's feet, except the quiver it never really had
		int ammoLeft = ammo.getCount();
		Set<Integer> equipment = Inventory.EQUIPMENT_SLOT_MAPPING.keySet();
		for (int k = 0; k < inv.getContainerSize(); k++) {
			if (k == inv.getSelectedSlot() || equipment.contains(k) || (k >= 9 && k < 9 + carrierSlots)) continue;
			ItemStack stack = inv.getItem(k).copy();
			if (stack.isEmpty()) continue;
			if (ammoLeft > 0 && ItemStack.isSameItemSameComponents(stack, ammo)) {
				int used = Math.min(ammoLeft, stack.getCount());
				ammoLeft -= used;
				stack.shrink(used);
			}
			if (!stack.isEmpty()) target.spawnAtLocation(level, stack);
		}
		if (target instanceof Mob mob) {
			mob.setAggressive(false);
			((MobAccess) mob).avatarbending$updateControlFlags();
		}
	}
}
