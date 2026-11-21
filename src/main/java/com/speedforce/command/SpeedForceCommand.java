package com.speedforce.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.speedforce.power.SpeedLevels;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedPowerHandler;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Arrays;
import java.util.Collection;

/**
 * {@code /speedforce give <player|@s> [colour]}, {@code /speedforce color <colour> [targets]}, {@code /speedforce level <1-44> [targets]} and
 * {@code /speedforce revoke [targets]} (operators only). Handy for
 * testing different lightning colours and re-testing the Philosopher's Stone without a fresh world.
 */
public final class SpeedForceCommand {
    private static final DynamicCommandExceptionType UNKNOWN_COLOR =
            new DynamicCommandExceptionType(name -> Component.translatable("commands.speedforce.color.unknown", name));
    private static final DynamicCommandExceptionType SELECTOR_NOT_ALLOWED =
            new DynamicCommandExceptionType(sel -> Component.translatable("commands.speedforce.give.selector", sel));
    private static final DynamicCommandExceptionType ALREADY_SPEEDSTER =
            new DynamicCommandExceptionType(who -> Component.translatable("commands.speedforce.give.already", who));

    public static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("speedforce")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("give")
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> give(ctx, LightningColor.WHITE))
                                .then(Commands.argument("color", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                Arrays.stream(LightningColor.values()).map(LightningColor::getSerializedName), builder))
                                        .executes(ctx -> give(ctx, parseColor(StringArgumentType.getString(ctx, "color")))))))
                .then(Commands.literal("color")
                        .then(Commands.argument("color", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(LightningColor.values()).map(LightningColor::getSerializedName), builder))
                                .executes(ctx -> color(ctx.getSource(), StringArgumentType.getString(ctx, "color"),
                                        java.util.List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> color(ctx.getSource(), StringArgumentType.getString(ctx, "color"),
                                                EntityArgument.getPlayers(ctx, "targets"))))))
                .then(Commands.literal("level")
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, SpeedLevels.MAX_LEVEL))
                                .executes(ctx -> level(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"),
                                        java.util.List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> level(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"),
                                                EntityArgument.getPlayers(ctx, "targets"))))))
                .then(Commands.literal("revoke")
                        .executes(ctx -> revoke(ctx.getSource(), java.util.List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> revoke(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"))))));
    }

    private static int color(CommandSourceStack source, String name, Collection<ServerPlayer> targets) throws CommandSyntaxException {
        LightningColor color = parseColor(name);
        for (ServerPlayer player : targets) SpeedPowerHandler.setColor(player, color);
        source.sendSuccess(() -> Component.translatable("commands.speedforce.color.success", name, targets.size()), true);
        return targets.size();
    }

    private static LightningColor parseColor(String name) throws CommandSyntaxException {
        return Arrays.stream(LightningColor.values())
                .filter(c -> c.getSerializedName().equals(name))
                .findFirst()
                .orElseThrow(() -> UNKNOWN_COLOR.create(name));
    }

    /**
     * Grants speed powers to exactly one player. The target must be a player name or {@code @s}: other selectors
     * ({@code @a}, {@code @e}, {@code @p}, {@code @r}, and {@code @s[...]} with arguments) are refused, so the command
     * can never hand powers out en masse or to whoever happens to be nearest.
     */
    private static int give(CommandContext<CommandSourceStack> ctx, LightningColor color) throws CommandSyntaxException {
        String raw = rawArgument(ctx, "target");
        if (raw.startsWith("@") && !raw.equals("@s")) throw SELECTOR_NOT_ALLOWED.create(raw);
        ServerPlayer player = EntityArgument.getPlayer(ctx, "target");
        if (!SpeedPowerHandler.grantPowers(player, color)) throw ALREADY_SPEEDSTER.create(player.getDisplayName());
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.speedforce.give.success",
                player.getDisplayName(), color.getSerializedName()), true);
        return 1;
    }

    /** The text the user typed for an argument (selectors resolve to entities, so this is the only way to see it). */
    private static String rawArgument(CommandContext<CommandSourceStack> ctx, String name) {
        for (ParsedCommandNode<CommandSourceStack> node : ctx.getNodes()) {
            if (node.getNode().getName().equals(name)) return node.getRange().get(ctx.getInput()).trim();
        }
        throw new IllegalStateException("No argument " + name);
    }

    private static int level(CommandSourceStack source, int level, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) SpeedPowerHandler.setLevel(player, level);
        source.sendSuccess(() -> Component.translatable("commands.speedforce.level.success", level, targets.size()), true);
        return targets.size();
    }

    private static int revoke(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) SpeedPowerHandler.revoke(player);
        source.sendSuccess(() -> Component.translatable("commands.speedforce.revoke.success", targets.size()), true);
        return targets.size();
    }

    private SpeedForceCommand() {}
}
