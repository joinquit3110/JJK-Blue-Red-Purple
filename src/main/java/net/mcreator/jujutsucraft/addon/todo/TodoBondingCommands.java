package net.mcreator.jujutsucraft.addon.todo;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.entity.TodoAoiEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TodoBondingCommands {
    private TodoBondingCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jjkbrp_todo_bonding")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("max")
                        .executes(ctx -> set(ctx, self(ctx), max(ctx), defaultRadius(ctx)))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.5D))
                                .executes(ctx -> set(ctx, self(ctx), max(ctx), DoubleArgumentType.getDouble(ctx, "radius")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> set(ctx, EntityArgument.getPlayer(ctx, "player"), max(ctx), DoubleArgumentType.getDouble(ctx, "radius"))))))
                .then(Commands.literal("set")
                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                .executes(ctx -> set(ctx, self(ctx), IntegerArgumentType.getInteger(ctx, "value"), defaultRadius(ctx)))
                                .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.5D))
                                        .executes(ctx -> set(ctx, self(ctx), IntegerArgumentType.getInteger(ctx, "value"), DoubleArgumentType.getDouble(ctx, "radius")))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> set(ctx, EntityArgument.getPlayer(ctx, "player"), IntegerArgumentType.getInteger(ctx, "value"), DoubleArgumentType.getDouble(ctx, "radius")))))))
                .then(Commands.literal("clear")
                        .executes(ctx -> clear(ctx, self(ctx), defaultRadius(ctx)))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.5D))
                                .executes(ctx -> clear(ctx, self(ctx), DoubleArgumentType.getDouble(ctx, "radius")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> clear(ctx, EntityArgument.getPlayer(ctx, "player"), DoubleArgumentType.getDouble(ctx, "radius"))))))
                .then(Commands.literal("info")
                        .executes(ctx -> info(ctx, self(ctx), defaultRadius(ctx)))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.5D))
                                .executes(ctx -> info(ctx, self(ctx), DoubleArgumentType.getDouble(ctx, "radius")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> info(ctx, EntityArgument.getPlayer(ctx, "player"), DoubleArgumentType.getDouble(ctx, "radius")))))));
    }

    private static ServerPlayer self(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getSource().getPlayerOrException();
    }

    private static int max(CommandContext<CommandSourceStack> ctx) {
        return AddonGameRules.positiveInt(ctx.getSource().getLevel(), AddonGameRules.TODO_BONDING_MAX, 100);
    }

    private static double defaultRadius(CommandContext<CommandSourceStack> ctx) {
        return AddonGameRules.positiveInt(ctx.getSource().getLevel(), AddonGameRules.TODO_BONDING_COMMAND_RADIUS_BLOCKS, 5);
    }

    private static int set(CommandContext<CommandSourceStack> ctx, ServerPlayer player, int value, double radius) {
        if (!AddonGameRules.todoBonding(player)) {
            ctx.getSource().sendFailure(Component.literal("Todo bonding debug system is disabled by gamerule."));
            return 0;
        }
        int max = AddonGameRules.positiveInt(player, AddonGameRules.TODO_BONDING_MAX, 100);
        int changed = TodoBondingSystem.setNearbyBonding(player, radius, value);
        int clamped = Math.max(0, Math.min(max, value));
        ctx.getSource().sendSuccess(() -> Component.literal("Set Todo bonding to " + clamped + "/" + max + " for "
                + changed + " Todo(s) within " + fmt(radius) + " blocks of " + player.getGameProfile().getName() + ".")
                .withStyle(ChatFormatting.AQUA), true);
        return changed;
    }

    private static int clear(CommandContext<CommandSourceStack> ctx, ServerPlayer player, double radius) {
        int changed = TodoBondingSystem.clearNearbyBonding(player, radius);
        ctx.getSource().sendSuccess(() -> Component.literal("Cleared Todo bonding for " + changed + " Todo(s) within "
                + fmt(radius) + " blocks of " + player.getGameProfile().getName() + ".").withStyle(ChatFormatting.YELLOW), true);
        return changed;
    }

    private static int info(CommandContext<CommandSourceStack> ctx, ServerPlayer player, double radius) {
        int max = AddonGameRules.positiveInt(player, AddonGameRules.TODO_BONDING_MAX, 100);
        int count = 0;
        StringBuilder details = new StringBuilder();
        for (TodoAoiEntity todo : TodoBondingSystem.nearbyTodos(player, radius)) {
            count++;
            if (details.length() > 0) {
                details.append("; ");
            }
            String owner = TodoBondingSystem.ownerName(todo);
            details.append("#").append(todo.getId()).append(" bond=").append(TodoBondingSystem.bonding(todo)).append("/").append(max);
            if (owner != null && !owner.isBlank()) {
                details.append(" owner=").append(owner);
            }
        }
        String output = count == 0 ? "No Todo found within " + fmt(radius) + " blocks."
                : "Todo bonding nearby: " + details;
        ctx.getSource().sendSuccess(() -> Component.literal(output).withStyle(ChatFormatting.GREEN), false);
        return Math.max(1, count);
    }

    private static String fmt(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.001D) {
            return Integer.toString((int)rounded);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
