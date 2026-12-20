package com.avatarbending.talk;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import com.avatarbending.net.Payloads;

/** An answer in a conversation ({@link Talk}): who it was said to, and what. */
public record TalkChoice(String speaker, String choice) implements CustomPacketPayload {
	public static final Type<TalkChoice> TYPE = Payloads.newType("talk_choice");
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
