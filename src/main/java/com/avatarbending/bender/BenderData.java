package com.avatarbending.bender;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Everything a player has learned as a bender. Saved with the player (not the world), copied on death,
 * and synced only to that player.
 */
public final class BenderData {
	public static final int SLOTS = 7;
	public static final String BASE_SLOT = "base";

	public static final Codec<BenderData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Element.CODEC.optionalFieldOf("element").forGetter(d -> Optional.ofNullable(d.element)),
			Codec.BOOL.optionalFieldOf("blue_fire", false).forGetter(d -> d.blueFire),
			Codec.DOUBLE.optionalFieldOf("exp", 0.0).forGetter(d -> d.exp),
			Codec.STRING.listOf().optionalFieldOf("unlocked", List.of()).forGetter(d -> List.copyOf(d.unlocked)),
			Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("avatar_choices", Map.of()).forGetter(d -> d.avatarChoices),
			Codec.STRING.listOf().optionalFieldOf("layout", List.of()).forGetter(d -> d.layout),
			Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("keys", Map.of()).forGetter(d -> d.keys),
			Advantage.CODEC.listOf().optionalFieldOf("learned_advantages", List.of()).forGetter(d -> List.copyOf(d.learnedAdvantages)),
			SubElement.CODEC.listOf().optionalFieldOf("sub_elements", List.of()).forGetter(d -> List.copyOf(d.subElements)),
			Codec.LONG.optionalFieldOf("avatar_state_ready_at", 0L).forGetter(d -> d.avatarStateReadyAt),
			Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("stats", Map.of()).forGetter(d -> d.stats)
	).apply(i, BenderData::new));

	private Element element;
	private boolean blueFire;
	private double exp;
	private final Set<String> unlocked = new LinkedHashSet<>();
	private final Map<String, String> avatarChoices = new HashMap<>();
	private final List<String> layout = new ArrayList<>();
	private final Map<String, String> keys = new HashMap<>();
	private final Set<Advantage> learnedAdvantages = EnumSet.noneOf(Advantage.class);
	private final Set<SubElement> subElements = EnumSet.noneOf(SubElement.class);
	private long avatarStateReadyAt;
	private final Map<String, Double> stats = new HashMap<>();

	public BenderData() {
		resetLayout();
	}

	private BenderData(Optional<Element> element, boolean blueFire, double exp, List<String> unlocked,
			Map<String, String> avatarChoices, List<String> layout, Map<String, String> keys,
			List<Advantage> learned, List<SubElement> subs, long avatarStateReadyAt, Map<String, Double> stats) {
		this.element = element.orElse(null);
		this.blueFire = blueFire;
		this.exp = exp;
		// ids of replaced abilities move over to their successors (decision 121)
		for (String id : unlocked) this.unlocked.add(com.avatarbending.ability.Abilities.current(id));
		avatarChoices.forEach((k, v) -> this.avatarChoices.put(k, com.avatarbending.ability.Abilities.current(v)));
		for (String id : layout) this.layout.add(com.avatarbending.ability.Abilities.current(id));
		this.keys.putAll(keys);
		this.learnedAdvantages.addAll(learned);
		this.subElements.addAll(subs);
		this.avatarStateReadyAt = avatarStateReadyAt;
		this.stats.putAll(stats);
		if (this.layout.size() != SLOTS) resetLayout();
	}

	public BenderData copy() {
		return new BenderData(Optional.ofNullable(element), blueFire, exp, List.copyOf(unlocked), avatarChoices,
				List.copyOf(layout), keys, List.copyOf(learnedAdvantages), List.copyOf(subElements), avatarStateReadyAt, stats);
	}

	// ------------------------------------------------------------ element

	public Element element() {
		return element;
	}

	public boolean hasElement() {
		return element != null;
	}

	/** Sets a new element and wipes everything that belonged to the old one (unlocks, layout, avatar choices). */
	public void setElement(Element element) {
		this.element = element;
		this.unlocked.clear();
		this.avatarChoices.clear();
		this.learnedAdvantages.clear();
		this.subElements.clear();
		this.stats.remove(EXTRA_TRADED);
		this.blueFire = false;
		resetLayout();
	}

	public boolean blueFire() {
		return blueFire;
	}

	public void setBlueFire(boolean blueFire) {
		this.blueFire = blueFire;
	}

	// ------------------------------------------------------------ exp and unlocks

	public double exp() {
		return exp;
	}

	public void setExp(double exp) {
		this.exp = Math.max(0, exp);
	}

	public Set<String> unlocked() {
		return unlocked;
	}

	public boolean isUnlocked(String abilityId) {
		return unlocked.contains(abilityId);
	}

	// ------------------------------------------------------------ avatar

	/** Avatar choice for a slot (1-7): slot 1 holds an element id, slots 2-7 an ability id. */
	public String avatarChoice(int slot) {
		return avatarChoices.get(Integer.toString(slot));
	}

	public void setAvatarChoice(int slot, String value) {
		if (value == null) avatarChoices.remove(Integer.toString(slot));
		else avatarChoices.put(Integer.toString(slot), value);
	}

	public Map<String, String> avatarChoices() {
		return avatarChoices;
	}

	/** The avatar's main element (slot 1), or the element itself for everyone else. */
	public Element mainElement() {
		if (element != Element.AVATAR) return element;
		String main = avatarChoice(1);
		return main == null ? null : Element.byName(main);
	}

	public long avatarStateReadyAt() {
		return avatarStateReadyAt;
	}

	public void setAvatarStateReadyAt(long gameTime) {
		this.avatarStateReadyAt = gameTime;
	}

	// ------------------------------------------------------------ layout and keys

	/** Ability id per fighting slot (index 0 is always {@link #BASE_SLOT}); "" means empty. */
	public List<String> layout() {
		return layout;
	}

	public void setSlot(int index, String abilityId) {
		if (index <= 0 || index >= SLOTS) return;
		layout.set(index, abilityId == null ? "" : abilityId);
	}

	public void resetLayout() {
		layout.clear();
		layout.add(BASE_SLOT);
		for (int k = 1; k < SLOTS; k++) layout.add("");
	}

	/** Key name (e.g. {@code key.keyboard.1}) per binding id ({@code slot1}..{@code slot7}, {@code sub_up} ...). */
	public Map<String, String> keys() {
		return keys;
	}

	// ------------------------------------------------------------ advantages and sub-elements

	public Set<Advantage> learnedAdvantages() {
		return learnedAdvantages;
	}

	public Set<SubElement> subElements() {
		return subElements;
	}

	public boolean hasSub(SubElement sub) {
		return subElements.contains(sub);
	}

	/** Stat set once the extra advantage was traded to the spirits (bloodbending): it is never learned again. */
	public static final String EXTRA_TRADED = "extra_advantage_traded";

	/** Why the avatar cannot learn an extra advantage now ("one_extra", "traded"), or null if they can. */
	public String extraAdvantageBlock() {
		if (!learnedAdvantages.isEmpty()) return "one_extra";
		if (stat(EXTRA_TRADED) > 0) return "traded";
		return null;
	}

	/** Stat prefix: the Avatar State's full potential, learned per element at its shrine (decision 115). */
	public static final String FULL_POTENTIAL = "full_potential.";

	/** True if this avatar's Avatar State turns {@code element}'s abilities into its giant moves. */
	public boolean hasFullPotential(Element element) {
		return stat(FULL_POTENTIAL + element.id()) > 0;
	}

	public void setFullPotential(Element element, boolean learned) {
		if (learned) stats.put(FULL_POTENTIAL + element.id(), 1.0);
		else stats.remove(FULL_POTENTIAL + element.id());
	}

	// ------------------------------------------------------------ stats (achievement counters)

	public double stat(String key) {
		return stats.getOrDefault(key, 0.0);
	}

	public void setStat(String key, double value) {
		stats.put(key, value);
	}

	public double addStat(String key, double delta) {
		double v = stat(key) + delta;
		stats.put(key, v);
		return v;
	}
}
