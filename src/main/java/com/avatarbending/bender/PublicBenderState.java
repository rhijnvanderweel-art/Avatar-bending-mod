package com.avatarbending.bender;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What other clients need to draw a bender correctly: element, blue fire, fighting stance, avatar state glow, and
 * the visual state of running toggles (fire daggers on, stone fists on, number of ice spikes ...).
 * Not saved; rebuilt by the server and synced to everyone tracking the entity. Immutable: change it with the
 * {@code with...} methods and set the new instance, which triggers the sync.
 *
 * @param visuals ability id -> small integer the renderer understands (1 = on, or a count)
 */
public record PublicBenderState(Optional<Element> element, boolean blueFire, boolean fighting, boolean avatarState,
		Map<String, Integer> visuals) {

	public static final PublicBenderState EMPTY = new PublicBenderState(Optional.empty(), false, false, false, Map.of());

	public static final Codec<PublicBenderState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Element.CODEC.optionalFieldOf("element").forGetter(PublicBenderState::element),
			Codec.BOOL.optionalFieldOf("blue_fire", false).forGetter(PublicBenderState::blueFire),
			Codec.BOOL.optionalFieldOf("fighting", false).forGetter(PublicBenderState::fighting),
			Codec.BOOL.optionalFieldOf("avatar_state", false).forGetter(PublicBenderState::avatarState),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("visuals", Map.of()).forGetter(PublicBenderState::visuals)
	).apply(i, PublicBenderState::new));

	public PublicBenderState withElement(Element e, boolean blue) {
		return new PublicBenderState(Optional.ofNullable(e), blue, fighting, avatarState, visuals);
	}

	public PublicBenderState withFighting(boolean f) {
		return new PublicBenderState(element, blueFire, f, avatarState, visuals);
	}

	public PublicBenderState withAvatarState(boolean a) {
		return new PublicBenderState(element, blueFire, fighting, a, visuals);
	}

	public PublicBenderState withVisual(String abilityId, int value) {
		Map<String, Integer> v = new HashMap<>(visuals);
		if (value == 0) v.remove(abilityId);
		else v.put(abilityId, value);
		return new PublicBenderState(element, blueFire, fighting, avatarState, Map.copyOf(v));
	}

	public PublicBenderState clearVisuals() {
		return new PublicBenderState(element, blueFire, fighting, avatarState, Map.of());
	}

	public int visual(String abilityId) {
		return visuals.getOrDefault(abilityId, 0);
	}
}
