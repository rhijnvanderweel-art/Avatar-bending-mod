package com.avatarbending.advancement;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * One criterion trigger for every "Bending" achievement: {@code avatarbending:bending} with an {@code event} name and
 * an optional {@code min} value (for counters like distance ridden or pillar height). Fired from gameplay code via
 * {@link Achievements}.
 */
public class BendingTrigger extends SimpleCriterionTrigger<BendingTrigger.Instance> {
	@Override
	public Codec<Instance> codec() {
		return Instance.CODEC;
	}

	public void trigger(ServerPlayer player, String event, double value) {
		this.trigger(player, instance -> instance.event().equals(event) && value >= instance.min());
	}

	public record Instance(Optional<Holder<LootItemCondition>> player, String event, double min) implements SimpleInstance {
		public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
				LootItemCondition.CODEC.optionalFieldOf("player").forGetter(Instance::player),
				Codec.STRING.fieldOf("event").forGetter(Instance::event),
				Codec.DOUBLE.optionalFieldOf("min", 0.0).forGetter(Instance::min)
		).apply(i, Instance::new));
	}
}
