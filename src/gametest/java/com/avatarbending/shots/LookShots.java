package com.avatarbending.shots;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.Passives;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.Stamina;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TimeConditions;

/**
 * Every basic bending move as a strip of pictures (decision 139): a motionless dummy does it for real against an iron
 * golem and is photographed from beside it at a few exact ticks, or the player does it in their own view. Pictures are
 * named {@code k<nn>-<name>-<tick>}; the shots job puts those of one strip on one sheet. The environment variable
 * {@code SHOTS_TAKES} (a regular expression over the names) picks a few of them.
 */
public class LookShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;

	/** One input to the running move, a number of ticks after its start. */
	private record Input(int tick, InputAction action) {
	}

	/** One strip: who does what, seen from where, photographed when. Places are seen from the bender's feet, ahead is +z. */
	private static final class Take {
		final String name;
		final AbilityDef def;
		final List<Input> inputs = new ArrayList<>();
		Vec3 eye = new Vec3(4, 2.4, 1), aim = new Vec3(0, 1.2, 3);
		int[] at = {4, 8, 12, 16, 24, 32};
		int fov = 60, off;
		boolean own, behind, moon, noon, night, wet, inFire;
		float pitch = 4f;
		double target = 8, up;
		String ground;
		boolean pool;
		int gapFrom, gapTo;
		/** Who stands against them, how far ahead, and when that one lets the button go. */
		AbilityDef other;
		double otherAhead;
		int otherGo;

		Take(String name, AbilityDef def) {
			this.name = name;
			this.def = def;
		}

		Take see(double x, double y, double z, double ax, double ay, double az, int fov) {
			eye = new Vec3(x, y, z);
			aim = new Vec3(ax, ay, az);
			this.fov = fov;
			return this;
		}

		Take at(int... ticks) {
			at = ticks;
			return this;
		}

		/** The player does it, in their own view. */
		Take own() {
			own = true;
			fov = 70;
			return this;
		}

		/** The player does it, seen from behind. */
		Take behind() {
			behind = true;
			return own();
		}

		Take moon() {
			moon = true;
			night = true;
			return this;
		}

		Take noon() {
			noon = true;
			return this;
		}

		Take night() {
			night = true;
			return this;
		}

		Take left(int... ticks) {
			for (int t : ticks) {
				inputs.add(new Input(t, InputAction.LEFT_PRESS));
				inputs.add(new Input(t, InputAction.LEFT_RELEASE));
			}
			return this;
		}

		Take right(int... ticks) {
			for (int t : ticks) inputs.add(new Input(t, InputAction.RIGHT_PRESS));
			return this;
		}

		/** Lets the right button go. */
		Take go(int tick) {
			inputs.add(new Input(tick, InputAction.RIGHT_RELEASE));
			return this;
		}

		/** Puts a toggle away. */
		Take off(int tick) {
			off = tick;
			return this;
		}

		/** Looks up or down by this much (down is positive). */
		Take pitch(double degrees) {
			pitch = (float) degrees;
			return this;
		}

		/** The golem stands this far ahead (0: there is none). */
		Take golem(double ahead) {
			target = ahead;
			return this;
		}

		/** The golem is soaked, so it can be frozen. */
		Take wet() {
			wet = true;
			return this;
		}

		/** The ground is made of this block. */
		Take on(String block) {
			ground = block;
			return this;
		}

		/** It stands in a pool of water. */
		Take pool() {
			pool = true;
			return this;
		}

		/** The ground is gone from here to there, three blocks deep. */
		Take gap(int from, int to) {
			gapFrom = from;
			gapTo = to;
			return this;
		}

		/** Ember Skin: nothing is bent, the firebender only stands in fire. */
		Take inFire() {
			inFire = true;
			target = 0;
			return this;
		}

		/**
		 * A second bender this far ahead faces the first with a blast of their own, letting go of the button at {@code
		 * letGo} (0: never): the two beams clash. {@link #off} is then when the second one gives in.
		 */
		Take against(AbilityDef def, double ahead, int letGo) {
			other = def;
			target = 0;
			otherAhead = ahead;
			otherGo = letGo;
			return this;
		}

		/** It starts this far above the ground. */
		Take up(double y) {
			up = y;
			return this;
		}
	}

	private static Take take(String name, AbilityDef def) {
		return new Take(name, def);
	}

	private static final List<Take> TAKES = List.of(
			// air
			take("gust", Abilities.GUST).see(6.5, 2.8, 3.4, 0, 1.2, 4.2, 65).at(4, 6, 8, 10, 12, 15),
			take("gust-own", Abilities.GUST).own().at(3, 5, 6, 8, 10, 13),
			take("vortex_beam", Abilities.VORTEX_BEAM).see(7, 3.0, 3.4, 0, 1.3, 4.2, 65).go(40).at(7, 10, 16, 28, 41, 46),
			take("vortex_beam-own", Abilities.VORTEX_BEAM).own().go(40).at(6, 9, 14, 24, 36, 43),
			take("air_scooter", Abilities.AIR_SCOOTER).see(3.4, 1.9, 2.4, 0, 0.9, -0.3, 60).golem(0).off(34).at(4, 8, 14, 24, 35, 39),
			take("air_scooter-own", Abilities.AIR_SCOOTER).behind().golem(0).off(34).at(6, 14, 24),
			take("gale_slash", Abilities.GALE_SLASH).see(6.5, 2.8, 2.6, 0, 1.2, 3.8, 65).go(24).at(10, 23, 27, 29, 31, 35),
			take("gale_slash-own", Abilities.GALE_SLASH).own().go(24).at(10, 23, 26, 28, 30, 33),
			take("stomp_burst", Abilities.STOMP_BURST).see(8.5, 5.2, 8.5, 0, 0.8, 0, 62).golem(4).go(24).at(20, 27, 29, 32, 44, 80),
			take("stomp_burst-own", Abilities.STOMP_BURST).own().golem(4).go(24).at(20, 28, 34),
			take("twister", Abilities.TWISTER).see(9, 3.6, -3, 0, 3.0, 5, 65).at(8, 11, 16, 26, 45, 70),
			take("wind_sphere", Abilities.WIND_SPHERE).see(3.6, 2.4, 3.6, 0, 1.0, 0, 60).golem(0).at(5, 8, 12, 20, 32, 44).off(42),
			take("wind_sphere-own", Abilities.WIND_SPHERE).own().golem(0).at(6, 12, 24),
			take("sky_tempest", Abilities.SKY_TEMPEST).see(7.5, 3.0, 7.5, 0, 3.4, 0, 66).golem(5).at(3, 6, 12, 24, 36, 50),
			take("staff_slash", Abilities.STAFF_SLASH).see(6, 2.6, 2.4, 0, 1.2, 3.4, 65).at(3, 5, 6, 8, 10, 13),
			// water
			take("water_whip", Abilities.WATER_WHIP).see(6, 2.8, 1.2, 0, 1.3, 3.2, 62).golem(5.5).left(20, 32).at(6, 13, 23, 25, 27, 37),
			take("water_whip-own", Abilities.WATER_WHIP).own().golem(5.5).left(20, 32).at(8, 16, 23, 25, 28, 37),
			take("water_whip-moon", Abilities.WATER_WHIP).moon().see(-9, 4.8, -4.5, 0, 1.6, 4.5, 64).golem(6).left(22, 36, 50, 66).at(16, 27, 41, 57, 74, 78),
			take("water_whip-moon-own", Abilities.WATER_WHIP).moon().own().golem(6).left(22, 36, 50, 66).at(16, 27, 41, 57, 74, 78),
			take("tide_shield", Abilities.TIDE_SHIELD).see(3.4, 2.3, 5.2, 0, 1.3, 0.9, 55).golem(0).go(40).at(4, 8, 14, 26, 41, 46),
			take("tide_shield-own", Abilities.TIDE_SHIELD).own().go(40).at(4, 8, 14, 26, 41, 46),
			take("tide_shield-moon", Abilities.TIDE_SHIELD).moon().see(4.4, 2.6, 6.8, 0, 1.4, 0.9, 58).golem(0).go(40).at(6, 14, 30),
			take("deep_freeze", Abilities.DEEP_FREEZE).wet().see(-5.5, 2.8, 1.6, 0, 1.0, 5.0, 62).golem(6).at(7, 10, 13, 18, 28, 60),
			take("deep_freeze-own", Abilities.DEEP_FREEZE).wet().own().golem(6).at(7, 10, 14),
			take("deep_freeze-moon", Abilities.DEEP_FREEZE).wet().moon().see(-7, 4.2, 0, 0, 1.0, 5.5, 64).golem(6).at(8, 12, 20),
			take("crashing_wave", Abilities.CRASHING_WAVE).see(-8, 3.6, 4.5, 0, 1.0, 4.0, 64).go(40).at(14, 38, 47, 51, 55, 62),
			take("crashing_wave-own", Abilities.CRASHING_WAVE).own().go(40).at(14, 38, 47, 51, 55, 62),
			take("crashing_wave-ride", Abilities.CRASHING_WAVE).behind().golem(0).go(40).at(47, 52, 60),
			take("crashing_wave-moon", Abilities.CRASHING_WAVE).moon().see(-17, 8, 9, 0, 2.4, 5, 64).go(40).at(20, 48, 56),
			take("icefall", Abilities.ICEFALL).see(-9, 4.2, 2.0, 0, 3.4, 6.5, 70).at(6, 14, 22, 28, 32, 40),
			take("icefall-own", Abilities.ICEFALL).own().at(6, 16, 26, 30, 36, 44),
			take("frost_barrage", Abilities.FROST_BARRAGE).see(5.6, 2.6, 2.4, 0, 1.3, 3.0, 65).right(24, 34).at(8, 18, 25, 27, 29, 37),
			take("frost_barrage-own", Abilities.FROST_BARRAGE).own().right(24, 34).at(10, 20, 25, 27, 30, 37),
			take("frost_barrage-moon", Abilities.FROST_BARRAGE).moon().see(3.2, 2.3, 4.6, 0, 1.3, 0.4, 62).right(28).at(12, 24, 30),
			take("water_cannon", Abilities.WATER_CANNON).see(-7.5, 3.4, 2.0, 0, 1.3, 4.4, 64).go(40).at(14, 36, 43, 46, 52, 60),
			take("water_cannon-charge", Abilities.WATER_CANNON).see(2.4, 2.1, 3.0, 0, 1.2, 0.5, 50).go(40).at(8, 20, 36),
			take("water_cannon-own", Abilities.WATER_CANNON).own().go(40).at(14, 36, 43, 46, 52, 60),
			take("water_cannon-moon", Abilities.WATER_CANNON).moon().see(-9, 4.2, 2, 0, 1.4, 5.4, 64).go(40).at(36, 46, 54),
			take("water_spout", Abilities.WATER_SPOUT).see(5.6, 4.6, 6.6, 0, 3.0, 0, 62).golem(0).pool().at(4, 8, 12, 18),
			take("water_spout-behind", Abilities.WATER_SPOUT).behind().golem(0).pool().at(6, 14),
			// fire
			take("fireball", Abilities.FIREBALL).see(7, 3.0, 2.8, 0, 1.2, 4.2, 65).at(3, 5, 7, 9, 12, 16),
			take("fireball-own", Abilities.FIREBALL).own().at(3, 5, 7, 9, 12, 16),
			take("fireball-up", Abilities.FIREBALL).pitch(-38).see(5.6, 2.2, 1.6, 0, 2.2, 1.6, 62).at(4, 6, 8),
			take("fireball-night", Abilities.FIREBALL).night().see(5, 2.6, 0.4, 0, 1.2, 3.2, 62).at(4, 6, 10),
			take("flame_stream", Abilities.FLAME_STREAM).see(6.5, 3.4, -0.6, 0, 1.1, 3.8, 62).golem(5).go(36).at(5, 8, 14, 24, 37, 42),
			take("flame_stream-own", Abilities.FLAME_STREAM).own().golem(5).go(36).at(5, 8, 14, 24, 37, 42),
			take("flame_stream-ice", Abilities.FLAME_STREAM).see(5.0, 5.4, -1.6, 0, 0.6, 4.2, 62).golem(6).on("ice").pitch(12).go(36).at(12, 24, 40),
			take("flame_stream-night", Abilities.FLAME_STREAM).night().see(6.5, 3.4, -0.6, 0, 1.1, 3.8, 62).golem(5).go(36).at(12, 24),
			take("fire_jet", Abilities.FIRE_JET).see(4.4, 6.0, 4.0, 0, 5.4, 0, 60).up(4).golem(0).at(6, 14, 24),
			take("fire_jet-behind", Abilities.FIRE_JET).behind().up(4).golem(0).pitch(-12).at(6, 14, 24),
			take("flame_guard", Abilities.FLAME_GUARD).see(2.8, 2.2, 4.2, 0, 1.15, 0.4, 58).golem(0).at(2, 4, 6, 9, 13, 17),
			take("flame_guard-own", Abilities.FLAME_GUARD).own().at(2, 4, 6, 9, 13, 17),
			take("fire_bow", Abilities.FIRE_BOW).see(2.0, 1.9, 2.0, 0, 1.4, 0.2, 58).right(20).go(44).at(8, 16, 24, 40, 44, 46),
			take("fire_bow-shot", Abilities.FIRE_BOW).see(8, 3.4, 1, 0, 1.4, 5, 64).right(20).go(44).at(44, 46, 48, 50, 52, 56),
			take("fire_bow-own", Abilities.FIRE_BOW).own().right(20).go(44).at(8, 16, 24, 40, 46, 52),
			take("fire_slam", Abilities.FIRE_SLAM).see(9.5, 5.2, -6, 0, 1.6, 2.8, 62).golem(4).at(6, 12, 15, 17, 21, 30),
			take("fire_slam-near", Abilities.FIRE_SLAM).see(4.6, 2.4, 2.6, 0, 1.3, 0.8, 58).golem(4).at(5, 9, 13, 14, 16, 18),
			take("fire_slam-ice", Abilities.FIRE_SLAM).see(9.5, 5.2, -6, 0, 1.6, 2.8, 62).golem(4).on("ice").at(12, 18, 21),
			take("fire_slam-own", Abilities.FIRE_SLAM).own().golem(4).at(6, 12, 15, 17, 21, 30),
			take("fire_daggers", Abilities.FIRE_DAGGERS).see(2.4, 1.9, 2.6, 0, 1.2, 0.5, 55).golem(3).left(16, 25, 35, 47).at(6, 12, 19, 28, 40, 53),
			take("fire_daggers-own", Abilities.FIRE_DAGGERS).own().golem(3).left(16, 25, 35, 47).at(6, 12, 19, 28, 40, 53),
			take("inferno_blast", Abilities.INFERNO_BLAST).see(11, 5.8, -2, 0, 1.4, 6, 62).golem(9).go(40).at(9, 12, 16, 28, 41, 46),
			take("inferno_blast-own", Abilities.INFERNO_BLAST).own().golem(9).go(40).at(9, 12, 16, 28, 41, 46),
			take("ember_skin", Abilities.FIREBALL).inFire().see(2.4, 2.0, 2.8, 0, 1.0, 0, 55).at(4, 12, 20),
			take("ember_skin-own", Abilities.FIREBALL).inFire().own().at(12, 20),
			take("inferno_blast-noon", Abilities.INFERNO_BLAST).noon().see(30, 18, -16, 0, 4, 18, 62).golem(12).go(44).at(17, 22, 34),
			// earth
			take("stone_wall", Abilities.STONE_WALL).see(6.5, 3.6, -2.6, 0, 1.4, 3.4, 65).left(30).go(48).at(4, 7, 12, 26, 32, 38),
			take("stone_wall-own", Abilities.STONE_WALL).own().left(30).go(48).at(5, 9, 16, 32, 38),
			take("stone_wall-sand", Abilities.STONE_WALL).see(-5, 2.8, 9, 0, 1.4, 2.4, 62).golem(0).on("sand").go(30).at(6, 10, 24),
			take("boulder_throw", Abilities.BOULDER_THROW).see(6.6, 3.2, 1.0, 0, 1.4, 4.0, 65).left(24).at(8, 14, 22, 27, 30, 34),
			take("boulder_throw-own", Abilities.BOULDER_THROW).own().left(24).at(8, 14, 22, 27, 30, 34),
			take("rising_pillar", Abilities.RISING_PILLAR).see(8, 6.4, -9, 0, 5, 0, 65).golem(0).pitch(80).go(34).at(5, 8, 12, 18, 26, 36),
			take("rising_pillar-bridge", Abilities.RISING_PILLAR).see(8, 5.0, -3.5, 0, 0, 7, 66).golem(0).pitch(0).gap(2, 16).at(14, 20, 23, 26, 32, 48),
			take("stone_armor", Abilities.STONE_ARMOR).see(1.8, 1.8, 3.6, 0, 1.0, 0, 50).golem(0).off(34).at(5, 9, 13, 24, 36, 40),
			take("stone_armor-own", Abilities.STONE_ARMOR).own().golem(0).at(9, 24),
			take("stone_fists", Abilities.STONE_FISTS).see(2.4, 1.9, 3.0, 0, 1.1, 0.5, 55).golem(2.6).left(16, 26, 36).at(5, 10, 20, 30, 42, 52),
			take("stone_fists-own", Abilities.STONE_FISTS).own().golem(2.6).left(16, 26, 36).at(6, 12, 20, 30, 42, 52),
			take("dust_veil", Abilities.DUST_VEIL).see(23, 11, 23, 0, 3.0, 0, 60).golem(0).at(7, 9, 12, 20, 40, 60),
			take("dust_veil-own", Abilities.DUST_VEIL).own().at(7, 12, 30),
			take("earth_lift", Abilities.EARTH_LIFT).see(8.5, 4.4, -2.5, 0, 1.8, 5.5, 64).golem(0).pitch(16).go(36).right(70).at(8, 28, 40, 50, 74, 80),
			take("earth_lift-own", Abilities.EARTH_LIFT).own().golem(0).pitch(16).go(36).right(70).at(8, 28, 40, 50, 74, 80),
			take("earth_wave", Abilities.EARTH_WAVE).see(6.5, 3.6, 5.5, 0, 1.0, 0.6, 62).golem(0).off(40).at(6, 10, 16, 26, 36, 43),
			take("earth_wave-own", Abilities.EARTH_WAVE).behind().golem(0).off(40).at(10, 20, 34),
			take("earth_wave-ride", Abilities.EARTH_WAVE).own().golem(0).off(40).at(6, 14, 24, 36),
			take("earth_wave-snow", Abilities.EARTH_WAVE).see(6.5, 3.6, 5.5, 0, 1.0, 0.6, 62).golem(0).on("snow_block").off(40).at(12, 24),
			// two beams meeting: seen from the side as the two benders see it, close by, and won
			take("clash", Abilities.INFERNO_BLAST).see(-12, 4.4, 8, 0, 1.2, 8, 66).against(Abilities.WATER_CANNON, 16, 24).off(60).at(28, 32, 44, 58, 63, 70),
			take("clash-close", Abilities.INFERNO_BLAST).see(-5, 2.8, 8.5, 0, 1.5, 8, 62).against(Abilities.WATER_CANNON, 16, 24).off(60).at(30, 40, 50),
			take("clash-night", Abilities.WATER_CANNON).moon().see(-12, 4.4, 8, 0, 1.2, 8, 66).go(24).against(Abilities.WATER_CANNON, 16, 24).off(50).at(34, 46, 56));

	@Override
	public void runTest(ClientGameTestContext context) {
		String wanted = System.getenv("SHOTS_TAKES");
		Pattern only = wanted == null || wanted.isBlank() ? null : Pattern.compile(wanted);
		// waiting for the chunks gives up after a while, so it waits for few and more come after (as in AbilityShots)
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(8);
				mc.options.chatVisibility().set(ChatVisiblity.HIDDEN);
			});
			TestServerContext server = world.getServer();
			server.runCommand("weather clear");
			// fire stays where a move leaves it, and a stage is put back before the next move
			server.runCommand("gamerule fire_spread_radius_around_player 0");
			server.runCommand("gamerule random_tick_speed 0");
			server.runCommand("gamemode creative @a");
			BlockPos home = server.computeOnServer(srv -> player(srv.getPlayerList().getPlayers()).blockPosition());
			// four stages, so what one move leaves in the air is not in the next one's pictures; two trees behind each
			for (int i = 0; i <= FAR; i++) {
				BlockPos s = stage(home, i);
				server.runCommand(String.format("place feature minecraft:oak %d %d %d", s.getX() - 7, s.getY(), s.getZ() + 16));
				server.runCommand(String.format("place feature minecraft:oak %d %d %d", s.getX() + 9, s.getY(), s.getZ() + 19));
			}
			context.waitTicks(100);
			Element[] is = {null};
			for (int n = 0; n < TAKES.size(); n++) {
				Take t = TAKES.get(n);
				if (only != null && !only.matcher(t.name).find()) continue;
				try {
					shoot(context, server, t, n + 1, stage(home, t.noon ? FAR : n % FAR), is);
				} catch (RuntimeException e) {
					AvatarBending.LOGGER.error("Shots: {} could not be shown", t.name, e);
				}
			}
			server.runOnServer(srv -> {
				TimeConditions.setMoon(TimeConditions.Override.AUTO);
				TimeConditions.setNoon(TimeConditions.Override.AUTO);
			});
		}
	}

	/** The stage of the moves that reach furthest: nothing stands where they go. */
	private static final int FAR = 4;

	private static BlockPos stage(BlockPos home, int i) {
		return i == FAR ? home.offset(-85, 0, 0) : home.offset(i % 2 * 40, 0, i / 2 * 40);
	}

	/** A stage as it was: flat ground, nothing on it but its trees. */
	private static void restore(ServerLevel level, BlockPos s) {
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
		for (int x = -20; x < 20; x++) {
			for (int z = -20; z < 20; z++) {
				for (int y = -3; y < 34; y++) {
					at.set(s.getX() + x, s.getY() + y, s.getZ() + z);
					BlockState is = level.getBlockState(at), should = y >= 0 ? air : y == -1 ? grass : dirt;
					String name = BuiltInRegistries.BLOCK.getKey(is.getBlock()).getPath();
					if (is != should && !(y >= 0 && name.startsWith("oak_"))) level.setBlock(at, should, 2 | 16);
				}
			}
		}
	}

	private static ServerPlayer player(List<ServerPlayer> all) {
		return all.get(0);
	}

	private static void shoot(ClientGameTestContext context, TestServerContext server, Take t, int n, BlockPos s, Element[] is) {
		Element element = t.def.element();
		Vec3 feet = new Vec3(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
		if (t.pool) feet = feet.add(0, -0.2, 0);
		Vec3 start = feet.add(0, t.up, 0);
		server.runCommand("time set " + (t.night ? 18000 : t.noon ? 6000 : 4000));
		server.runCommand("gamemode " + (t.own ? "creative" : "spectator") + " @a");
		Vec3 eye = feet.add(t.eye), way = t.aim.subtract(t.eye);
		float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90f, pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z)));
		boolean becomes = t.own && is[0] != element;
		if (t.own) is[0] = element;
		server.runOnServer(srv -> {
			restore(player(srv.getPlayerList().getPlayers()).level(), s);
		});
		if (t.ground != null) fill(server, s, 12, -2, -1, t.ground);
		if (t.pool) fill(server, s, 4, -2, -1, "water");
		if (t.gapTo > 0) server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:air", s.getX() - 9, s.getY() - 3, s.getZ() + t.gapFrom, s.getX() + 9, s.getY() - 1, s.getZ() + t.gapTo));
		server.runOnServer(srv -> {
			TimeConditions.setMoon(t.moon ? TimeConditions.Override.FORCE : TimeConditions.Override.AUTO);
			TimeConditions.setNoon(t.noon ? TimeConditions.Override.FORCE : TimeConditions.Override.AUTO);
			ServerPlayer p = player(srv.getPlayerList().getPlayers());
			if (becomes) {
				ElementService.assign(p, element);
				ElementService.max(p);
			}
			// a player only bends in fighting mode
			if (t.own) ServerNetworking.setFighting(p, true);
			Stamina.refill(new PlayerBender(p));
			if (!t.own) p.teleport(new TeleportTransition(p.level(), eye.add(0, -1.62, 0), Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
			else p.teleport(new TeleportTransition(p.level(), start, Vec3.ZERO, 0f, t.pitch, TeleportTransition.DO_NOTHING));
			if (t.target > 0) golem(p.level(), start.add(0, -t.up, t.target), t.wet);
		});
		context.waitTicks(4);
		context.setScreen(() -> null);
		context.runOnClient(mc -> {
			mc.options.fov().set(t.fov);
			mc.options.setCameraType(t.behind ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
		});
		context.waitTicks(4);
		ActiveAbility[] running = {null};
		server.runOnServer(srv -> {
			ServerPlayer p = player(srv.getPlayerList().getPlayers());
			BenderNpc npc = t.own ? null : dummy(p.level(), element, start, 0f, t.pitch);
			// what the full moon does to a waterbender's looks goes by a flag that only players get in the game
			if (npc != null && t.moon) flag(npc, Passives.MOONLIT);
			if (t.inFire) {
				if (npc != null) flag(npc, Passives.EMBER_SKIN);
				p.level().setBlockAndUpdate(BlockPos.containing(start), Blocks.FIRE.defaultBlockState());
				return;
			}
			ActiveAbility a = AbilityRunner.forceStart(npc == null ? new PlayerBender(p) : npc.bender(), t.def, false, t.moon, t.noon);
			running[0] = a;
			if (a == null) {
				AvatarBending.LOGGER.info("Shots: {} did not start", t.name);
				return;
			}
			for (Input i : t.inputs) Scheduler.later(i.tick(), () -> {
				if (!a.ended()) AbilityRunner.debugInput(a, i.action());
			});
			if (t.other != null) {
				ActiveAbility b = AbilityRunner.forceStart(dummy(p.level(), t.other.element(), start.add(0, 0, t.otherAhead), 180f, 0f).bender(), t.other, false, false, false);
				if (b == null) throw new IllegalStateException(t.other.id() + " did not start");
				if (t.otherGo > 0) Scheduler.later(t.otherGo, () -> {
					if (!b.ended()) AbilityRunner.debugInput(b, InputAction.RIGHT_RELEASE);
				});
				if (t.off > 0) Scheduler.later(t.off, () -> {
					if (!b.ended()) b.finish(EndReason.DEBUG);
				});
			} else if (t.off > 0) Scheduler.later(t.off, () -> {
				if (!a.ended()) AbilityRunner.debugToggleOff(a);
			});
		});
		int now = 0;
		for (int tick : t.at) {
			if (tick > now) context.waitTicks(tick - now);
			now = Math.max(now, tick);
			String name = String.format(Locale.ROOT, "k%02d-%s-%03d", n, t.name, tick);
			context.runOnClient(mc -> {
				mc.gui.toastManager().clear();
				// "Press Left Shift to dismount" stays up long after the ride
				if (mc.player != null) mc.player.sendOverlayMessage(Component.empty());
			});
			context.takeScreenshot(TestScreenshotOptions.of(name).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		}
		int seen = now;
		server.runOnServer(srv -> {
			ActiveAbility a = running[0];
			AvatarBending.LOGGER.info("Shots: k{} {} ({} after {} ticks)", n, t.name, a == null ? "never started" : a.ended() ? "ended: " + a.endReason() : "running", seen);
			if (a != null && !a.ended()) a.finish(EndReason.DEBUG);
			player(srv.getPlayerList().getPlayers()).stopRiding();
		});
		context.waitTicks(3);
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(4);
	}

	private static void fill(TestServerContext server, BlockPos s, int half, int from, int to, String block) {
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:%s", s.getX() - half, s.getY() + from, s.getZ() - half, s.getX() + half, s.getY() + to, s.getZ() + half, block));
	}

	private static BenderNpc dummy(ServerLevel level, Element element, Vec3 at, float yaw, float pitch) {
		NpcVariant who = switch (element) {
			case WATER -> NpcVariant.TRIBE;
			case FIRE -> NpcVariant.FIRE;
			case EARTH -> NpcVariant.EARTH;
			default -> NpcVariant.AIR_NOMAD;
		};
		BenderNpc npc = Npcs.TYPES.get(who).create(level, EntitySpawnReason.COMMAND);
		if (npc == null) throw new IllegalStateException("could not create " + who);
		npc.snapTo(at.x, at.y, at.z, yaw, pitch);
		npc.setYHeadRot(yaw);
		npc.setYBodyRot(yaw);
		npc.setNoAi(true);
		npc.setPersistenceRequired();
		level.addFreshEntity(npc);
		Stamina.refill(npc.bender());
		return npc;
	}

	private static void flag(LivingEntity e, String visual) {
		Benders.setPublic(e, Benders.publicState(e).withVisual(visual, 1));
	}

	private static void golem(ServerLevel level, Vec3 at, boolean wet) {
		Entity made = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("iron_golem")).create(level, EntitySpawnReason.COMMAND);
		if (!(made instanceof Mob golem)) throw new IllegalStateException("could not create an iron golem");
		golem.snapTo(at.x, at.y, at.z, 180f, 0f);
		golem.setYHeadRot(180f);
		golem.setYBodyRot(180f);
		golem.setNoAi(true);
		golem.setPersistenceRequired();
		sturdy(golem);
		level.addFreshEntity(golem);
		if (wet) WaterCombat.soak(golem, 30f, false);
	}

	private static void sturdy(LivingEntity e) {
		AttributeInstance max = e.getAttribute(Attributes.MAX_HEALTH);
		if (max != null) max.setBaseValue(1000);
		e.setHealth(1000);
	}
}
