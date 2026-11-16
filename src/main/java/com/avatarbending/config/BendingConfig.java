package com.avatarbending.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The single config file of the mod: {@code config/avatarbending.json}.
 *
 * <p>The bundled {@code avatarbending_defaults.json} holds every tunable number. On load, missing keys are added to
 * the user's file (so new versions add their new keys) and unknown keys are kept. The {@code client} section is
 * always the local one; every other section comes from the server while connected to one (see {@link #applyServer}).
 */
public final class BendingConfig {
	public static final String FILE_NAME = "avatarbending.json";
	public static final String DEFAULTS_RESOURCE = "/avatarbending_defaults.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private static ConfigTree local;
	private static ConfigTree active;
	private static JsonObject defaults;
	private static Path file;
	private static Consumer<String> log = msg -> { };
	private static boolean dirty;
	private static long lastChange;

	private BendingConfig() {
	}

	/** Loads (or creates) the config file. Call once at startup and again for {@code /bending debug config reload}. */
	public static synchronized void load(Path configDir, Consumer<String> logger) {
		log = logger;
		defaults = readDefaults();
		file = configDir.resolve(FILE_NAME);
		JsonObject user = new JsonObject();
		if (Files.exists(file)) {
			try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				user = JsonParser.parseReader(r).getAsJsonObject();
			} catch (Exception e) {
				log.accept("Could not read " + file + " (" + e.getMessage() + "), using defaults. Fix or delete the file.");
				user = defaults.deepCopy();
			}
		}
		boolean added = ConfigTree.fillMissing(user, defaults);
		if (added || !Files.exists(file)) {
			try {
				Files.createDirectories(configDir);
				Files.writeString(file, pretty(user), StandardCharsets.UTF_8);
			} catch (IOException e) {
				log.accept("Could not write " + file + ": " + e.getMessage());
			}
		}
		local = new ConfigTree(user, defaults, BendingConfig::reportMissing);
		active = local;
	}

	private static final java.util.regex.Pattern SCALAR_ARRAY = java.util.regex.Pattern.compile(
			"\\[\\s*\\n((?:\\s*(?:-?\\d[\\d.eE+-]*|\"[^\"\\n]*\"|true|false|null),?\\s*\\n)+)\\s*\\]");

	/** Pretty JSON with arrays of plain values kept on one line, so threshold lists stay easy to edit. */
	static String pretty(JsonObject obj) {
		String text = GSON.toJson(obj);
		java.util.regex.Matcher m = SCALAR_ARRAY.matcher(text);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			String[] items = m.group(1).trim().split("\\n");
			StringBuilder joined = new StringBuilder("[");
			for (int k = 0; k < items.length; k++) {
				String item = items[k].trim();
				if (item.endsWith(",")) item = item.substring(0, item.length() - 1);
				if (k > 0) joined.append(", ");
				joined.append(item);
			}
			m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(joined.append("]").toString()));
		}
		m.appendTail(out);
		return out.append('\n').toString();
	}

	private static void reportMissing(String path) {
		log.accept("Config key missing from both the config file and the defaults: " + path);
	}

	private static JsonObject readDefaults() {
		try (InputStream in = BendingConfig.class.getResourceAsStream(DEFAULTS_RESOURCE)) {
			if (in == null) throw new IllegalStateException("missing " + DEFAULTS_RESOURCE);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException e) {
			throw new IllegalStateException("Could not read " + DEFAULTS_RESOURCE, e);
		}
	}

	/** Shared (gameplay) values: the server's copy while connected to a server, otherwise the local file. */
	public static ConfigTree get() {
		return active;
	}

	/** Always the local file. Use for the {@code client} section (effect quality, volume, HUD). */
	public static ConfigTree local() {
		return local;
	}

	/** JSON sent to clients on join: everything except the client section. */
	public static String serverJson() {
		JsonObject copy = local.root().deepCopy();
		copy.remove("client");
		return GSON.toJson(copy);
	}

	/** Client side: use the server's gameplay values (cooldown lengths, stamina max ...) while connected. */
	public static synchronized void applyServer(String json) {
		JsonObject server = JsonParser.parseString(json).getAsJsonObject();
		server.add("client", local.root().get("client"));
		ConfigTree.fillMissing(server, defaults);
		active = new ConfigTree(server, defaults, BendingConfig::reportMissing);
	}

	/** Client side: back to the local file after leaving a server. */
	public static synchronized void resetToLocal() {
		active = local;
	}

	public static Path file() {
		return file;
	}

	/**
	 * Client side: changes one value of the local file (used by the settings tab and the volume slider). The change is
	 * live at once; the file is written by {@link #saveIfDirty()}, so dragging a slider does not write on every step.
	 */
	public static synchronized void setLocal(String path, JsonElement value) {
		JsonObject obj = local.root();
		String[] parts = path.split("\\.");
		for (int k = 0; k < parts.length - 1; k++) {
			JsonElement next = obj.get(parts[k]);
			if (next == null || !next.isJsonObject()) {
				JsonObject created = new JsonObject();
				obj.add(parts[k], created);
				next = created;
			}
			obj = next.getAsJsonObject();
		}
		obj.add(parts[parts.length - 1], value);
		// the server's tree shares the client section with the local one
		local.invalidate();
		active.invalidate();
		dirty = true;
		lastChange = System.currentTimeMillis();
	}

	/** Writes the local file if {@link #setLocal} changed it and nothing changed for half a second. */
	public static synchronized void saveIfDirty() {
		if (System.currentTimeMillis() - lastChange >= 500) saveNow();
	}

	/** Writes pending {@link #setLocal} changes right away (game closing). */
	public static synchronized void saveNow() {
		if (!dirty || file == null) return;
		dirty = false;
		try {
			Files.writeString(file, pretty(local.root()), StandardCharsets.UTF_8);
		} catch (IOException e) {
			log.accept("Could not write " + file + ": " + e.getMessage());
		}
	}
}
