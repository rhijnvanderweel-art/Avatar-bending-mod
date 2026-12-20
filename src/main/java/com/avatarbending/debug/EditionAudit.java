package com.avatarbending.debug;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;

import com.mojang.brigadier.tree.CommandNode;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import com.avatarbending.AvatarBending;

/**
 * Decision 138: what a running jar holds, written down for CI to check (only when the environment variable
 * {@code AVATARBENDING_AUDIT_FILE} names a file). The file lists every entry of the mod's namespace in every registry
 * (blocks, items, entity types, effects, potions, sound events, biomes, structures, dimensions, damage types, ...),
 * every advancement of the mod and every path of every command. Those are what commands such as {@code /summon},
 * {@code /give}, {@code /effect}, {@code /locate} or {@code /bending} offer. {@code tools/ci/check_edition.py} fails the
 * build when anything in it belongs to what the jar's edition leaves out.
 */
public final class EditionAudit {
	/** A guard against a command tree that loops (brigadier redirects are not children, so none should). */
	private static final int MAX_LINES = 200_000;

	private EditionAudit() {
	}

	public static void write(MinecraftServer server, List<String> problems) {
		String target = System.getenv("AVATARBENDING_AUDIT_FILE");
		if (target == null || target.isBlank()) return;
		TreeSet<String> lines = new TreeSet<>();
		server.registryAccess().registries().forEach(entry -> add(lines, entry.key().identifier(), entry.value()));
		for (Registry<?> registry : BuiltInRegistries.REGISTRY) add(lines, registry.key().identifier(), registry);
		for (var holder : server.getAdvancements().getAllAdvancements()) {
			if (holder.id().getNamespace().equals(AvatarBending.MOD_ID)) lines.add("advancement " + holder.id());
		}
		for (CommandNode<CommandSourceStack> node : server.getCommands().getDispatcher().getRoot().getChildren()) {
			commands(lines, node, "/" + node.getName(), 0);
		}
		try {
			Path file = Path.of(target);
			if (file.getParent() != null) Files.createDirectories(file.getParent());
			Files.write(file, lines, StandardCharsets.UTF_8);
			AvatarBending.LOGGER.info("Edition audit: {} lines written to {}", lines.size(), file.toAbsolutePath());
		} catch (IOException e) {
			problems.add("the edition audit could not be written to " + target + ": " + e.getMessage());
		}
	}

	private static void add(TreeSet<String> lines, Identifier registry, Registry<?> entries) {
		for (Identifier id : entries.keySet()) {
			if (id.getNamespace().equals(AvatarBending.MOD_ID)) lines.add("registry " + registry + " " + id);
		}
	}

	private static void commands(TreeSet<String> lines, CommandNode<CommandSourceStack> node, String path, int depth) {
		if (lines.size() >= MAX_LINES) return;
		lines.add("command " + path);
		if (depth >= 16) return;
		for (CommandNode<CommandSourceStack> child : node.getChildren()) commands(lines, child, path + " " + child.getName(), depth + 1);
	}
}
