package com.avatarbending.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/**
 * Read access to a JSON config tree by dotted path ("stamina.max", "abilities.air.gust.damage").
 * Values missing from the user's tree fall back to the bundled defaults; a key missing from both is a bug,
 * reported once in the log and answered with a neutral value.
 */
public final class ConfigTree {
	private final JsonObject root;
	private final JsonObject defaults;
	private final Set<String> reportedMissing = new HashSet<>();
	private final MissingKeyReporter reporter;
	/**
	 * Resolved paths (values are read every tick and every frame; splitting the path and walking the JSON each time
	 * adds up). Cleared by {@link #invalidate} when the tree is edited in place.
	 */
	private final Map<String, JsonElement> cache = new ConcurrentHashMap<>();
	private static final JsonElement MISSING = JsonNull.INSTANCE;

	public interface MissingKeyReporter {
		void missing(String path);
	}

	public ConfigTree(JsonObject root, JsonObject defaults, MissingKeyReporter reporter) {
		this.root = root;
		this.defaults = defaults;
		this.reporter = reporter;
	}

	public JsonObject root() {
		return root;
	}

	public double d(String path) {
		JsonElement e = find(path);
		return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0.0;
	}

	public float f(String path) {
		return (float) d(path);
	}

	public int i(String path) {
		JsonElement e = find(path);
		return e != null && e.isJsonPrimitive() ? (int) Math.round(e.getAsDouble()) : 0;
	}

	public long l(String path) {
		JsonElement e = find(path);
		return e != null && e.isJsonPrimitive() ? Math.round(e.getAsDouble()) : 0L;
	}

	public boolean b(String path) {
		JsonElement e = find(path);
		return e != null && e.isJsonPrimitive() && e.getAsBoolean();
	}

	public String s(String path) {
		JsonElement e = find(path);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	public int[] ints(String path) {
		JsonElement e = find(path);
		if (e == null || !e.isJsonArray()) return new int[0];
		JsonArray a = e.getAsJsonArray();
		int[] out = new int[a.size()];
		for (int k = 0; k < out.length; k++) out[k] = (int) Math.round(a.get(k).getAsDouble());
		return out;
	}

	public String[] strings(String path) {
		JsonElement e = find(path);
		if (e == null || !e.isJsonArray()) return new String[0];
		JsonArray a = e.getAsJsonArray();
		String[] out = new String[a.size()];
		for (int k = 0; k < out.length; k++) out[k] = a.get(k).getAsString();
		return out;
	}

	public boolean has(String path) {
		return resolve(path) != null;
	}

	/** Forget resolved paths (after a value of this tree was changed in place). */
	public void invalidate() {
		cache.clear();
	}

	/** A view rooted at {@code prefix}; used for per-ability parameter sections. */
	public Section section(String prefix) {
		return new Section(this, prefix, null);
	}

	JsonElement find(String path) {
		JsonElement e = resolve(path);
		if (e == null && reportedMissing.add(path)) reporter.missing(path);
		return e;
	}

	private JsonElement resolve(String path) {
		JsonElement e = cache.get(path);
		if (e == null) {
			e = lookup(root, path);
			if (e == null) e = lookup(defaults, path);
			cache.put(path, e == null ? MISSING : e);
		}
		return e == MISSING ? null : e;
	}

	static JsonElement lookup(JsonObject obj, String path) {
		JsonElement cur = obj;
		for (String part : path.split("\\.")) {
			if (cur == null || !cur.isJsonObject()) return null;
			cur = cur.getAsJsonObject().get(part);
		}
		return cur;
	}

	/** Deep merge: values in {@code user} win, keys only in {@code defaults} are added. Returns true if anything was added. */
	public static boolean fillMissing(JsonObject user, JsonObject defaults) {
		boolean changed = false;
		for (Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
			JsonElement mine = user.get(entry.getKey());
			if (mine == null) {
				user.add(entry.getKey(), entry.getValue().deepCopy());
				changed = true;
			} else if (mine.isJsonObject() && entry.getValue().isJsonObject()) {
				changed |= fillMissing(mine.getAsJsonObject(), entry.getValue().getAsJsonObject());
			}
		}
		return changed;
	}

	/**
	 * Decision 125: a value the user never changed follows its default when a new version changes that default. For
	 * every value in {@code now} (the new defaults) that differs from {@code before} (the defaults the user's file was
	 * last brought up to date with): if the user's value still equals the old default, it becomes the new one. A value
	 * the user set to something else stays. Returns how many values followed.
	 */
	public static int followDefaults(JsonObject user, JsonObject before, JsonObject now) {
		int changed = 0;
		for (Map.Entry<String, JsonElement> entry : now.entrySet()) {
			String key = entry.getKey();
			JsonElement mine = user.get(key), old = before.get(key), fresh = entry.getValue();
			if (mine == null || old == null || key.startsWith("_comment")) continue;
			if (fresh.isJsonObject()) {
				if (mine.isJsonObject() && old.isJsonObject()) changed += followDefaults(mine.getAsJsonObject(), old.getAsJsonObject(), fresh.getAsJsonObject());
			} else if (!fresh.equals(old) && mine.equals(old)) {
				user.add(key, fresh.deepCopy());
				changed++;
			}
		}
		return changed;
	}

	/**
	 * Decision 138: removes from the user's tree every key that the defaults it was last brought up to date with had
	 * ({@code before}) and the bundled ones ({@code now}) do not: the settings of something this jar does not hold
	 * (another edition's jar wrote them) or that a later version took out. A key the user added themselves (in
	 * neither) stays. Returns how many keys were removed.
	 */
	public static int dropRetired(JsonObject user, JsonObject before, JsonObject now) {
		int dropped = 0;
		for (String key : new ArrayList<>(user.keySet())) {
			JsonElement mine = user.get(key), old = before.get(key), fresh = now.get(key);
			if (old == null) continue;
			if (fresh == null) {
				user.remove(key);
				dropped++;
			} else if (mine.isJsonObject() && old.isJsonObject() && fresh.isJsonObject()) {
				dropped += dropRetired(mine.getAsJsonObject(), old.getAsJsonObject(), fresh.getAsJsonObject());
			}
		}
		return dropped;
	}

	/**
	 * The same for a file from before the mod kept track (it has no record of the defaults it was written from):
	 * {@code history} lists, by dotted path, every value a default has had in earlier versions. A user's value that is
	 * one of those, and not today's default, was never changed by them and becomes today's default. Returns how many.
	 */
	public static int followHistory(JsonObject user, JsonObject now, JsonObject history, String prefix) {
		int changed = 0;
		for (Map.Entry<String, JsonElement> entry : now.entrySet()) {
			String key = entry.getKey();
			JsonElement mine = user.get(key), fresh = entry.getValue();
			if (mine == null || key.startsWith("_comment")) continue;
			String path = prefix.isEmpty() ? key : prefix + "." + key;
			if (fresh.isJsonObject()) {
				if (mine.isJsonObject()) changed += followHistory(mine.getAsJsonObject(), fresh.getAsJsonObject(), history, path);
				continue;
			}
			JsonElement olds = history.get(path);
			if (olds == null || !olds.isJsonArray() || mine.equals(fresh)) continue;
			for (JsonElement old : olds.getAsJsonArray()) {
				if (mine.equals(old)) {
					user.add(key, fresh.deepCopy());
					changed++;
					break;
				}
			}
		}
		return changed;
	}

	/** The {@code _comment} texts are the documentation of the values: they always become the current ones. Returns true if any changed. */
	public static boolean refreshComments(JsonObject user, JsonObject now) {
		boolean changed = false;
		for (Map.Entry<String, JsonElement> entry : now.entrySet()) {
			String key = entry.getKey();
			JsonElement mine = user.get(key), fresh = entry.getValue();
			if (mine == null) continue;
			if (fresh.isJsonObject()) {
				if (mine.isJsonObject()) changed |= refreshComments(mine.getAsJsonObject(), fresh.getAsJsonObject());
			} else if (key.startsWith("_comment") && !fresh.equals(mine)) {
				user.add(key, fresh.deepCopy());
				changed = true;
			}
		}
		return changed;
	}

	/**
	 * Parameters of one ability (or any sub-section). A variant ("fullMoon", "noon", "staff") is a sub-object whose
	 * values override the base values; anything the variant does not set falls back to the base section.
	 */
	public static final class Section {
		private final ConfigTree tree;
		private final String prefix;
		private final String variant;

		Section(ConfigTree tree, String prefix, String variant) {
			this.tree = tree;
			this.prefix = prefix;
			this.variant = variant;
		}

		public Section variant(String name) {
			return new Section(tree, prefix, name);
		}

		public Section sub(String name) {
			return new Section(tree, prefix + "." + name, variant);
		}

		private String path(String key) {
			if (variant != null) {
				String v = prefix + "." + variant + "." + key;
				if (tree.has(v)) return v;
			}
			return prefix + "." + key;
		}

		public double d(String key) {
			return tree.d(path(key));
		}

		public float f(String key) {
			return tree.f(path(key));
		}

		public int i(String key) {
			return tree.i(path(key));
		}

		public boolean b(String key) {
			return tree.b(path(key));
		}

		public String s(String key) {
			return tree.s(path(key));
		}

		public boolean has(String key) {
			return tree.has(path(key));
		}

		public String prefix() {
			return prefix;
		}
	}
}
