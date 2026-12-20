package com.avatarbending.ability.koizilla;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import com.avatarbending.net.Payloads;

/**
 * A Koizilla's domain (decision 126), sent to everyone near it when it rises, once a second while it stands and when it
 * falls: the ring of water round ({@code x}, {@code y}, {@code z}), {@code radius} out, {@code height} high and
 * {@code depth} deep below that point, sloping down outwards over {@code slope} (decision 127); {@code age} and
 * {@code life} in ticks; {@code closing} the ticks since the wall began to fall (-1 while it stands). A packet of the
 * Koizilla's extension (decision 138).
 */
public record KoiDomain(int id, double x, double y, double z, float radius, float height, float depth, float slope, int age, int life,
		int closing) implements CustomPacketPayload {
	public static final Type<KoiDomain> TYPE = Payloads.newType("koi_domain");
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
