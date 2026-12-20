package com.avatarbending.spirit.koh;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import com.avatarbending.net.Payloads;

/**
 * A client's answer to one of Koh's keys (decision 128): pressed in time, or missed / the wrong key. A packet of the
 * spirit wilds' extension (decision 138).
 */
public record KohAnswer(int id, boolean hit) implements CustomPacketPayload {
	public static final Type<KohAnswer> TYPE = Payloads.newType("koh_answer");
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
