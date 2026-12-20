package com.avatarbending.ability.koizilla;

import java.util.Collection;
import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.command.BendingCommands;

/**
 * {@code /bending creative koizilla [targets] [true|false]} (decision 126): gives (or takes) the power to become the
 * Koizilla; the Koizilla key then transforms. The Koizilla extension's own branch of {@code /bending} (decision 138), so
 * a jar without the Koizilla does not know the word.
 */
final class KoizillaCommands {
	private KoizillaCommands() {
	}

	static void register(CommandDispatcher<CommandSourceStack> d) {
		d.register(BendingCommands.root().then(Commands.literal("creative").then(Commands.literal("koizilla")
				.executes(c -> grant(c, List.of(c.getSource().getPlayerOrException()), true))
				.then(Commands.argument("targets", EntityArgument.players())
						.executes(c -> grant(c, EntityArgument.getPlayers(c, "targets"), true))
						.then(Commands.argument("on", BoolArgumentType.bool())
								.executes(c -> grant(c, EntityArgument.getPlayers(c, "targets"), BoolArgumentType.getBool(c, "on"))))))));
	}

	private static int grant(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets, boolean on) {
		for (ServerPlayer p : targets) {
			Koizilla.grant(p, on);
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.creative.koizilla." + on, p.getName()), true);
			if (on) p.sendSystemMessage(Component.translatable("message.avatarbending.koizilla.granted"));
		}
		return targets.size();
	}
}
