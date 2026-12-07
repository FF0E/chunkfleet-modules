package com.example.creatures;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/**
 * Builds the {@code /creature} command tree (all of it needs creatures.admin):
 * <pre>
 *   /creature spawn TYPE [COUNT]   spawn where you stand
 *   /creature come                 every creature walks to you
 *   /creature clear                remove every creature
 *   /creature reload               re-read config.yml
 * </pre>
 */
public final class CreatureCommand {

    public static final String ADMIN_PERMISSION = "creatures.admin";

    private CreatureCommand() {
    }

    public static LiteralCommandNode<CommandSourceStack> create(CreaturesPlugin plugin) {
        return Commands.literal("creature")
                .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                .then(Commands.literal("spawn")
                        .then(type(plugin)
                                .executes(ctx -> spawn(ctx, plugin, 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 100))
                                        .executes(ctx -> spawn(ctx, plugin, IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(Commands.literal("come").executes(ctx -> come(ctx, plugin)))
                .then(Commands.literal("clear").executes(ctx -> {
                    reply(ctx, "Removed " + plugin.clear() + " creatures.", NamedTextColor.YELLOW);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("reload").executes(ctx -> {
                    plugin.reload();
                    reply(ctx, "Reloaded. Types: " + String.join(", ", plugin.types().keySet()), NamedTextColor.GREEN);
                    return Command.SINGLE_SUCCESS;
                }))
                .build();
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> type(CreaturesPlugin plugin) {
        return Commands.argument("type", StringArgumentType.word()).suggests((ctx, builder) -> {
            plugin.types().keySet().forEach(builder::suggest);
            return builder.buildFuture();
        });
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, CreaturesPlugin plugin, int count) {
        CreatureType type = type(ctx, plugin);
        if (type == null) return 0;
        Location here = ctx.getSource().getLocation();
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count, radius = count > 1 ? 3 : 0;
            plugin.spawn(type, here.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
        }
        reply(ctx, "Spawned " + count + " " + type.name() + ".", NamedTextColor.GREEN);
        return Command.SINGLE_SUCCESS;
    }

    private static int come(CommandContext<CommandSourceStack> ctx, CreaturesPlugin plugin) {
        Entity executor = ctx.getSource().getExecutor();
        if (executor == null) {
            reply(ctx, "Run this as a player.", NamedTextColor.RED);
            return 0;
        }
        for (Creature creature : plugin.creatures()) creature.walkTo(executor.getLocation());
        return Command.SINGLE_SUCCESS;
    }

    private static CreatureType type(CommandContext<CommandSourceStack> ctx, CreaturesPlugin plugin) {
        String name = StringArgumentType.getString(ctx, "type");
        CreatureType type = plugin.types().get(name);
        if (type == null) reply(ctx, "Unknown type " + name + ". Types: " + String.join(", ", plugin.types().keySet()), NamedTextColor.RED);
        return type;
    }

    private static void reply(CommandContext<CommandSourceStack> ctx, String text, NamedTextColor color) {
        ctx.getSource().getSender().sendMessage(Component.text(text, color));
    }
}
