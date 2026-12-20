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
 * the user's file (so new versions add their new keys) and keys of the player's own are kept; keys an earlier jar's
 * defaults had and this one's do not are taken out (decision 138). The {@code client} section is
 * always the local one; every other section comes from the server while connected to one (see {@link #applyServer}).
 *
 * <p>Decision 125: the file follows the defaults. Until then a value written into the file once stayed for ever, so
 * when a later version changed a default (a wider tsunami, a bigger crater) a player with an older file never saw it.
 * Now the mod keeps {@code config/avatarbending.defaults.json} next to the file: the defaults the file was last
 * brought up to date with. On load, every value the player never changed (it still equals that old default) takes its
 * new default; values they set themselves stay. A file from before this (no such record) is brought up to date once
 * with the bundled {@code avatarbending_old_defaults.json}, the list of every value each default has had in earlier
 * versions (made by {@code tools/gen_config_history.py}). The comments in the file are always refreshed.
 */
public final class BendingConfig {
	public static final String FILE_NAME = "avatarbending.json";
	/** The defaults the user's file was last brought up to date with (written by the mod, next to the file). */
	public static final String SEEN_DEFAULTS_FILE_NAME = "avatarbending.defaults.json";
	public static final String DEFAULTS_RESOURCE = "/avatarbending_defaults.json";
	/** Every value each default has had in earlier versions, by dotted path (for files older than decision 125). */
	public static final String OLD_DEFAULTS_RESOURCE = "/avatarbending_old_defaults.json";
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
		load(configDir, logger, msg -> { });
	}

	/** The same, with somewhere to say what was done ({@code info}: not a problem, unlike {@code logger}). */
	public static synchronized void load(Path configDir, Consumer<String> logger, Consumer<String> info) {
		log = logger;
		defaults = readDefaults();
		file = configDir.resolve(FILE_NAME);
		Path seenFile = configDir.resolve(SEEN_DEFAULTS_FILE_NAME);
		JsonObject user = new JsonObject();
		boolean existed = Files.exists(file);
		boolean readable = false;
		if (existed) {
			try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				user = JsonParser.parseReader(r).getAsJsonObject();
				readable = true;
			} catch (Exception e) {
				log.accept("Could not read " + file + " (" + e.getMessage() + "), using defaults. Fix or delete the file.");
				user = defaults.deepCopy();
			}
		}
		int followed = 0;
		int dropped = 0;
		boolean comments = false;
		if (readable) {
			// values the player never changed follow their new defaults (decision 125)
			JsonObject seen = readJson(seenFile);
			followed = seen != null ? ConfigTree.followDefaults(user, seen, defaults) : ConfigTree.followHistory(user, defaults, readOldDefaults(), "");
			// settings this jar does not have go (decision 138: another edition's jar or an older version wrote them)
			if (seen != null) dropped = ConfigTree.dropRetired(user, seen, defaults);
			comments = ConfigTree.refreshComments(user, defaults);
			if (followed > 0) {
				info.accept("Config: " + followed + " values you had not changed were brought up to date with this version's defaults"
						+ " (your own changes in " + FILE_NAME + " are kept).");
			}
			if (dropped > 0) info.accept("Config: " + dropped + " settings this version does not have were taken out of " + FILE_NAME + ".");
		}
		boolean added = ConfigTree.fillMissing(user, defaults);
		if (readable || !existed) {
			try {
				Files.createDirectories(configDir);
				if (added || followed > 0 || dropped > 0 || comments || !existed) Files.writeString(file, pretty(user), StandardCharsets.UTF_8);
				JsonObject seenNow = defaults.deepCopy();
				seenNow.addProperty("_about", "Written by Avatar Bending, do not edit: the default values your " + FILE_NAME
						+ " was last brought up to date with. It lets a new version update every value you never changed and keep"
						+ " the ones you did. To reset everything, delete " + FILE_NAME + ".");
				String text = pretty(seenNow);
				if (!Files.exists(seenFile) || !Files.readString(seenFile, StandardCharsets.UTF_8).equals(text)) {
					Files.writeString(seenFile, text, StandardCharsets.UTF_8);
				}
			} catch (IOException e) {
				log.accept("Could not write " + file + ": " + e.getMessage());
			}
		}
		local = new ConfigTree(user, defaults, BendingConfig::reportMissing);
		active = local;
	}

	/** A JSON object from a file, or null if there is none or it cannot be read. */
	private static JsonObject readJson(Path path) {
		if (!Files.exists(path)) return null;
		try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(r).getAsJsonObject();
		} catch (Exception e) {
			return null;
		}
	}

	private static JsonObject readOldDefaults() {
		try (InputStream in = BendingConfig.class.getResourceAsStream(OLD_DEFAULTS_RESOURCE)) {
			if (in == null) return new JsonObject();
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			return new JsonObject();
		}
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
