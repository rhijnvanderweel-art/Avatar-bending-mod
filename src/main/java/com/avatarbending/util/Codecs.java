package com.avatarbending.util;

import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Codec helpers shared by saved data and network sync. */
public final class Codecs {
	private Codecs() {
	}

	/** A network codec that sends a value as NBT produced by its persistent {@link Codec}. */
	public static <T> StreamCodec<RegistryFriendlyByteBuf, T> viaNbt(Codec<T> codec) {
		return StreamCodec.of(
				(buf, value) -> {
					Tag tag = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow();
					ByteBufCodecs.COMPOUND_TAG.encode(buf, (CompoundTag) tag);
				},
				buf -> codec.parse(NbtOps.INSTANCE, ByteBufCodecs.COMPOUND_TAG.decode(buf)).getOrThrow());
	}
}
