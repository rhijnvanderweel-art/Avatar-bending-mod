package com.avatarbending.net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import com.avatarbending.AvatarBending;

/**
 * Every custom packet of the mod. Client to server packets only carry intent (which slot, which click); the server
 * validates everything. Server to client packets carry state for the HUD and small animation/effect triggers.
 */
public final class Payloads {
	private Payloads() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> newType(String name) {
		return new CustomPacketPayload.Type<>(AvatarBending.id(name));
	}

	// ================================================================== client -> server

	/** The meditation mini-game ended: three hits in a row, or a miss / the screen was closed. */
	public record MinigameResult(boolean success) implements CustomPacketPayload {
		public static final Type<MinigameResult> TYPE = newType("minigame_result");
		public static final StreamCodec<RegistryFriendlyByteBuf, MinigameResult> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeBoolean(p.success), buf -> new MinigameResult(buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** An option picked in Iroh's dialogue: {@code tea}, {@code lightning} or {@code close}. */
	public record IrohChoice(String choice) implements CustomPacketPayload {
		public static final Type<IrohChoice> TYPE = newType("iroh_choice");
		public static final StreamCodec<RegistryFriendlyByteBuf, IrohChoice> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeUtf(p.choice, 32), buf -> new IrohChoice(buf.readUtf(32)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** An option picked in the spirit dialogue: {@code trade}, {@code leave} or {@code close}. */
	/**
	 * Koh to one client (decision 128): {@code prompt} (a key to press: {@code id}, which key, the window in ticks),
	 * {@code prompt_clear}, {@code scare} (his face is suddenly before theirs), {@code jumpscare} (which face, how long),
	 * {@code talk} (he talks to them: 1, or stopped: 0) and {@code lair} (they are in his lair: 1, or left it: 0).
	 */
	public record KohCue(String kind, int id, int key, int ticks) implements CustomPacketPayload {
		public static final Type<KohCue> TYPE = newType("koh_cue");
		public static final StreamCodec<RegistryFriendlyByteBuf, KohCue> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.kind, 16);
					buf.writeVarInt(p.id);
					buf.writeVarInt(p.key);
					buf.writeVarInt(p.ticks);
				}, buf -> new KohCue(buf.readUtf(16), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** A client's answer to one of Koh's keys: pressed in time, or missed / the wrong key. */
	public record KohAnswer(int id, boolean hit) implements CustomPacketPayload {
		public static final Type<KohAnswer> TYPE = newType("koh_answer");
		public static final StreamCodec<RegistryFriendlyByteBuf, KohAnswer> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.id);
					buf.writeBoolean(p.hit);
				}, buf -> new KohAnswer(buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** An answer in a conversation with a spirit of the spirit wilds (decision 128): who it was said to, and what. */
	public record TalkChoice(String speaker, String choice) implements CustomPacketPayload {
		public static final Type<TalkChoice> TYPE = newType("talk_choice");
		public static final StreamCodec<RegistryFriendlyByteBuf, TalkChoice> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.speaker, 32);
					buf.writeUtf(p.choice, 32);
				}, buf -> new TalkChoice(buf.readUtf(32), buf.readUtf(32)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record SpiritChoice(String choice) implements CustomPacketPayload {
		public static final Type<SpiritChoice> TYPE = newType("spirit_choice");
		public static final StreamCodec<RegistryFriendlyByteBuf, SpiritChoice> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeUtf(p.choice, 32), buf -> new SpiritChoice(buf.readUtf(32)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * A per-player setting from the settings tab or the element screen (decision 115): {@code refuse_blue_fire}
	 * (value ignored; permanent) or {@code hotbar_scheme} ({@code keys} or {@code scroll}).
	 */
	public record PlayerSetting(String key, String value) implements CustomPacketPayload {
		public static final Type<PlayerSetting> TYPE = newType("player_setting");
		public static final StreamCodec<RegistryFriendlyByteBuf, PlayerSetting> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.key, 32);
					buf.writeUtf(p.value, 64);
				}, buf -> new PlayerSetting(buf.readUtf(32), buf.readUtf(64)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Earth's seismic sense (decision 115): the creatures the player feels through the ground right now (empty = none). */
	public record SeismicTargets(int[] ids) implements CustomPacketPayload {
		public static final Type<SeismicTargets> TYPE = newType("seismic_targets");
		public static final StreamCodec<RegistryFriendlyByteBuf, SeismicTargets> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeVarIntArray(p.ids), buf -> new SeismicTargets(buf.readVarIntArray()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** A press of the jump key during a beam clash (decision 115); the server counts it, a few per tick at most. */
	public record ClashPush() implements CustomPacketPayload {
		public static final Type<ClashPush> TYPE = newType("clash_push");
		public static final StreamCodec<RegistryFriendlyByteBuf, ClashPush> CODEC = StreamCodec.of((buf, p) -> {
		}, buf -> new ClashPush());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * A boost while gliding on the wind staff (decision 121): {@code charge} below 0 is a tap, 0..1 the charged boost's
	 * meter. The server checks the glide and the cooldowns.
	 */
	public record GlideBoost(float charge) implements CustomPacketPayload {
		public static final Type<GlideBoost> TYPE = newType("glide_boost");
		public static final StreamCodec<RegistryFriendlyByteBuf, GlideBoost> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeFloat(p.charge), buf -> new GlideBoost(buf.readFloat()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Element chosen in the element selection screen. */
	public record ChooseElement(String element) implements CustomPacketPayload {
		public static final Type<ChooseElement> TYPE = newType("choose_element");
		public static final StreamCodec<RegistryFriendlyByteBuf, ChooseElement> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeUtf(p.element), buf -> new ChooseElement(buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record FightingMode(boolean on) implements CustomPacketPayload {
		public static final Type<FightingMode> TYPE = newType("fighting_mode");
		public static final StreamCodec<RegistryFriendlyByteBuf, FightingMode> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeBoolean(p.on), buf -> new FightingMode(buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Selected fighting slot (0-6) and whether the 2-slot sub-element hotbar is active (then slot is 0-1). */
	public record SelectSlot(boolean sub, int slot) implements CustomPacketPayload {
		public static final Type<SelectSlot> TYPE = newType("select_slot");
		public static final StreamCodec<RegistryFriendlyByteBuf, SelectSlot> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeBoolean(p.sub);
					buf.writeVarInt(p.slot);
				}, buf -> new SelectSlot(buf.readBoolean(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** A click or key event while in fighting mode; see {@link com.avatarbending.ability.InputAction}. */
	public record AbilityInput(int action, boolean sub, int slot, boolean sneaking) implements CustomPacketPayload {
		public static final Type<AbilityInput> TYPE = newType("ability_input");
		public static final StreamCodec<RegistryFriendlyByteBuf, AbilityInput> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.action);
					buf.writeBoolean(p.sub);
					buf.writeVarInt(p.slot);
					buf.writeBoolean(p.sneaking);
				}, buf -> new AbilityInput(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Put an unlocked ability into fighting slot 1-6 (0 is the fixed base slot); empty id clears the slot. */
	public record SetLayout(int slot, String abilityId) implements CustomPacketPayload {
		public static final Type<SetLayout> TYPE = newType("set_layout");
		public static final StreamCodec<RegistryFriendlyByteBuf, SetLayout> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.slot);
					buf.writeUtf(p.abilityId);
				}, buf -> new SetLayout(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Avatar skill tree choice: slot 1 = element id, slots 2-7 = ability id. */
	public record AvatarChoose(int slot, String choice) implements CustomPacketPayload {
		public static final Type<AvatarChoose> TYPE = newType("avatar_choose");
		public static final StreamCodec<RegistryFriendlyByteBuf, AvatarChoose> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.slot);
					buf.writeUtf(p.choice);
				}, buf -> new AvatarChoose(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ================================================================== server -> client

	public record Stamina(float stamina, float max) implements CustomPacketPayload {
		public static final Type<Stamina> TYPE = newType("stamina");
		public static final StreamCodec<RegistryFriendlyByteBuf, Stamina> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeFloat(p.stamina);
					buf.writeFloat(p.max);
				}, buf -> new Stamina(buf.readFloat(), buf.readFloat()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** All running cooldowns: ability id -> [start, end] in server game time, plus the server's current time. */
	public record Cooldowns(long now, Map<String, long[]> cooldowns) implements CustomPacketPayload {
		public static final Type<Cooldowns> TYPE = newType("cooldowns");
		public static final StreamCodec<RegistryFriendlyByteBuf, Cooldowns> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarLong(p.now);
					buf.writeVarInt(p.cooldowns.size());
					p.cooldowns.forEach((id, se) -> {
						buf.writeUtf(id);
						buf.writeVarLong(se[0]);
						buf.writeVarLong(se[1]);
					});
				}, buf -> {
					long now = buf.readVarLong();
					int n = buf.readVarInt();
					Map<String, long[]> map = new HashMap<>();
					for (int k = 0; k < n; k++) map.put(buf.readUtf(), new long[] {buf.readVarLong(), buf.readVarLong()});
					return new Cooldowns(now, map);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server-confirmed fighting mode and selection (the client predicts it; this corrects it). */
	public record Mode(boolean fighting, int slot, boolean subActive, int subSlot) implements CustomPacketPayload {
		public static final Type<Mode> TYPE = newType("mode");
		public static final StreamCodec<RegistryFriendlyByteBuf, Mode> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeBoolean(p.fighting);
					buf.writeVarInt(p.slot);
					buf.writeBoolean(p.subActive);
					buf.writeVarInt(p.subSlot);
				}, buf -> new Mode(buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Why an ability did not fire; the client shows a short hint and plays the matching failure sound. */
	public record Fail(String reason, String abilityId) implements CustomPacketPayload {
		public static final Type<Fail> TYPE = newType("fail");
		public static final StreamCodec<RegistryFriendlyByteBuf, Fail> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.reason);
					buf.writeUtf(p.abilityId);
				}, buf -> new Fail(buf.readUtf(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Progress notification: an ability was unlocked ({@code kind = "ability"}), an avatar slot became available
	 * ({@code kind = "avatar_slot"}, id = slot number) or a sub-element/advantage was learned.
	 */
	public record Unlock(String kind, String id) implements CustomPacketPayload {
		public static final Type<Unlock> TYPE = newType("unlock");
		public static final StreamCodec<RegistryFriendlyByteBuf, Unlock> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.kind);
					buf.writeUtf(p.id);
				}, buf -> new Unlock(buf.readUtf(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Start an animation on an entity. Every client computes the pose itself from the shared definition. */
	public record AnimPlay(int entityId, String animId, long startTick, int seed, int targetId) implements CustomPacketPayload {
		public static final Type<AnimPlay> TYPE = newType("anim_play");
		public static final StreamCodec<RegistryFriendlyByteBuf, AnimPlay> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeUtf(p.animId);
					buf.writeVarLong(p.startTick);
					buf.writeInt(p.seed);
					buf.writeVarInt(p.targetId);
				}, buf -> new AnimPlay(buf.readVarInt(), buf.readUtf(), buf.readVarLong(), buf.readInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Stop the animation in a channel (blends out), e.g. when a held ability is interrupted. */
	public record AnimStop(int entityId, String channel) implements CustomPacketPayload {
		public static final Type<AnimStop> TYPE = newType("anim_stop");
		public static final StreamCodec<RegistryFriendlyByteBuf, AnimStop> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeUtf(p.channel);
				}, buf -> new AnimStop(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** All animation definitions (raw JSON), sent on join and after /reload so clients time animations like the server. */
	public record AnimDefs(Map<String, String> defs) implements CustomPacketPayload {
		public static final Type<AnimDefs> TYPE = newType("anim_defs");
		public static final StreamCodec<RegistryFriendlyByteBuf, AnimDefs> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.defs.size());
					p.defs.forEach((id, json) -> {
						buf.writeUtf(id);
						buf.writeUtf(json, 1 << 20);
					});
				}, buf -> {
					int n = buf.readVarInt();
					Map<String, String> map = new HashMap<>();
					for (int k = 0; k < n; k++) map.put(buf.readUtf(), buf.readUtf(1 << 20));
					return new AnimDefs(map);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** The server's gameplay config (everything except the client section). */
	public record Config(String json) implements CustomPacketPayload {
		public static final Type<Config> TYPE = newType("config");
		public static final StreamCodec<RegistryFriendlyByteBuf, Config> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeUtf(p.json, 1 << 22), buf -> new Config(buf.readUtf(1 << 22)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Ask the client to open one of the mod's screens ({@code element_select}, {@code skill_tree} ...). */
	public record OpenScreen(String screen, List<String> args) implements CustomPacketPayload {
		public static final Type<OpenScreen> TYPE = newType("open_screen");
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreen> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.screen);
					buf.writeVarInt(p.args.size());
					p.args.forEach(buf::writeUtf);
				}, buf -> {
					String screen = buf.readUtf();
					int n = buf.readVarInt();
					List<String> args = new ArrayList<>();
					for (int k = 0; k < n; k++) args.add(buf.readUtf());
					return new OpenScreen(screen, args);
				});

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Puppet Master: the bloodbender's movement keys for the player they control, sent every tick while it lasts.
	 * {@code keys} packs forward/back/left/right/jump bits; {@code yaw} is where the controller looks.
	 */
	public record Puppet(boolean active, float yaw, int keys) implements CustomPacketPayload {
		public static final Type<Puppet> TYPE = newType("puppet");
		public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, JUMP = 16;
		public static final StreamCodec<RegistryFriendlyByteBuf, Puppet> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeBoolean(p.active);
					buf.writeFloat(p.yaw);
					buf.writeByte(p.keys);
				}, buf -> new Puppet(buf.readBoolean(), buf.readFloat(), buf.readByte()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * A visual effect burst for every nearby client: particles and short-lived visuals that are not entities.
	 * Each client scales it by its own effect-quality setting.
	 */
	public record Fx(String fxId, double x, double y, double z, float dx, float dy, float dz, float scale, int color,
			int seed) implements CustomPacketPayload {
		public static final Type<Fx> TYPE = newType("fx");
		public static final StreamCodec<RegistryFriendlyByteBuf, Fx> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.fxId);
					buf.writeDouble(p.x);
					buf.writeDouble(p.y);
					buf.writeDouble(p.z);
					buf.writeFloat(p.dx);
					buf.writeFloat(p.dy);
					buf.writeFloat(p.dz);
					buf.writeFloat(p.scale);
					buf.writeInt(p.color);
					buf.writeInt(p.seed);
				}, buf -> new Fx(buf.readUtf(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
						buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * A beam clash for the clients around it (decision 115): the two benders, the look of each beam ({@code air},
	 * {@code fire}, {@code blue_fire}, {@code water}, "+" when empowered), how strong each blast is (decision 125: 1 is
	 * an ordinary beam; the stronger one is drawn bigger and the HUD says who has it), the meter (-1 = b wins .. +1 = a
	 * wins), and once it ends {@code active} false with the winner (1 = a, 2 = b, 0 = draw).
	 */
	public record Clash(int id, int userA, int userB, String kindA, String kindB, float strengthA, float strengthB, float progress,
			boolean active, int winner) implements CustomPacketPayload {
		public static final Type<Clash> TYPE = newType("clash");
		public static final StreamCodec<RegistryFriendlyByteBuf, Clash> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeVarInt(p.id);
			buf.writeVarInt(p.userA);
			buf.writeVarInt(p.userB);
			buf.writeUtf(p.kindA, 16);
			buf.writeUtf(p.kindB, 16);
			buf.writeFloat(p.strengthA);
			buf.writeFloat(p.strengthB);
			buf.writeFloat(p.progress);
			buf.writeBoolean(p.active);
			buf.writeVarInt(p.winner);
		}, buf -> new Clash(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(16), buf.readUtf(16), buf.readFloat(),
				buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Ocean's Wrath's tsunami for every client within the wave's sync radius (decision 122), sent every tick: the wave is
	 * hundreds of blocks across, far more than vanilla tracks an entity, so the clients draw it from these instead of from
	 * the entity (which would vanish once its centre left a player's view distance). {@code power} holds each column's
	 * strength (0-255); {@code alive} false means it is gone.
	 */
	public record Tsunami(int id, double x, double y, double z, float yaw, float width, float size, int life, int age, byte[] power,
			boolean alive) implements CustomPacketPayload {
		public static final Type<Tsunami> TYPE = newType("tsunami");
		public static final StreamCodec<RegistryFriendlyByteBuf, Tsunami> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeVarInt(p.id);
			buf.writeDouble(p.x);
			buf.writeDouble(p.y);
			buf.writeDouble(p.z);
			buf.writeFloat(p.yaw);
			buf.writeFloat(p.width);
			buf.writeFloat(p.size);
			buf.writeVarInt(p.life);
			buf.writeVarInt(p.age);
			buf.writeByteArray(p.power);
			buf.writeBoolean(p.alive);
		}, buf -> new Tsunami(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
				buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(1024), buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * A Koizilla's domain (decision 126), sent to everyone near it when it rises, once a second while it stands and when
	 * it falls: the ring of water round ({@code x}, {@code y}, {@code z}), {@code radius} out, {@code height} high and
	 * {@code depth} deep below that point, sloping down outwards over {@code slope} (decision 127); {@code age} and
	 * {@code life} in ticks; {@code closing} the ticks since the wall began to fall (-1 while it stands).
	 */
	public record KoiDomain(int id, double x, double y, double z, float radius, float height, float depth, float slope, int age, int life,
			int closing) implements CustomPacketPayload {
		public static final Type<KoiDomain> TYPE = newType("koi_domain");
		public static final StreamCodec<RegistryFriendlyByteBuf, KoiDomain> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeVarInt(p.id);
			buf.writeDouble(p.x);
			buf.writeDouble(p.y);
			buf.writeDouble(p.z);
			buf.writeFloat(p.radius);
			buf.writeFloat(p.height);
			buf.writeFloat(p.depth);
			buf.writeFloat(p.slope);
			buf.writeVarInt(p.age);
			buf.writeVarInt(p.life);
			buf.writeInt(p.closing);
		}, buf -> new KoiDomain(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
				buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Progress of a meditation (kind: Meditation.TEMPLE, OASIS, MOON, WAKE; NONE hides the ring). */
	public record MeditationProgress(int kind, float progress) implements CustomPacketPayload {
		public static final Type<MeditationProgress> TYPE = newType("meditation_progress");
		public static final StreamCodec<RegistryFriendlyByteBuf, MeditationProgress> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.kind);
					buf.writeFloat(p.progress);
				}, buf -> new MeditationProgress(buf.readVarInt(), buf.readFloat()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
