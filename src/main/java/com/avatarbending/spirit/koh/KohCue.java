package com.avatarbending.spirit.koh;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import com.avatarbending.net.Payloads;

/**
 * Koh to one client (decision 128): {@code prompt} (a key to press: {@code id}, which key, the window in ticks),
 * {@code prompt_clear}, {@code scare} (his face is suddenly before theirs), {@code jumpscare} (which face, how long),
 * {@code talk} (he talks to them: 1, or stopped: 0) and {@code lair} (they are in his lair: 1, or left it: 0). A packet
 * of the spirit wilds' extension (decision 138).
 */
public record KohCue(String kind, int id, int key, int ticks) implements CustomPacketPayload {
	public static final Type<KohCue> TYPE = Payloads.newType("koh_cue");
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
