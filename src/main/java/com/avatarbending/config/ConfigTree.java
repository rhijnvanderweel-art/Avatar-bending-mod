package com.avatarbending.config;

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
