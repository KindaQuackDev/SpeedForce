package com.speedforce.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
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
 * {@code /speedforce color <colour> [targets]} and {@code /speedforce revoke [targets]} (operators only). Handy for
 * testing different lightning colours and re-testing the Philosopher's Stone without a fresh world.
 */
public final class SpeedForceCommand {
    private static final DynamicCommandExceptionType UNKNOWN_COLOR =
            new DynamicCommandExceptionType(name -> Component.translatable("commands.speedforce.color.unknown", name));

    public static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("speedforce")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("color")
                        .then(Commands.argument("color", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(LightningColor.values()).map(LightningColor::getSerializedName), builder))
                                .executes(ctx -> color(ctx.getSource(), StringArgumentType.getString(ctx, "color"),
                                        java.util.List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> color(ctx.getSource(), StringArgumentType.getString(ctx, "color"),
                                                EntityArgument.getPlayers(ctx, "targets"))))))
                .then(Commands.literal("revoke")
                        .executes(ctx -> revoke(ctx.getSource(), java.util.List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> revoke(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"))))));
    }

    private static int color(CommandSourceStack source, String name, Collection<ServerPlayer> targets) throws CommandSyntaxException {
        LightningColor color = Arrays.stream(LightningColor.values())
                .filter(c -> c.getSerializedName().equals(name))
                .findFirst()
                .orElseThrow(() -> UNKNOWN_COLOR.create(name));
        for (ServerPlayer player : targets) SpeedPowerHandler.setColor(player, color);
        source.sendSuccess(() -> Component.translatable("commands.speedforce.color.success", name, targets.size()), true);
        return targets.size();
    }

    private static int revoke(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) SpeedPowerHandler.revoke(player);
        source.sendSuccess(() -> Component.translatable("commands.speedforce.revoke.success", targets.size()), true);
        return targets.size();
    }

    private SpeedForceCommand() {}
}
