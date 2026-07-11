package net.mcreator.jujutsucraft.addon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class CeDebugCommands {
    private CeDebugCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jjkbrp_ce")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> show(ctx, self(ctx)))
                .then(Commands.literal("get")
                        .executes(ctx -> show(ctx, self(ctx)))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> show(ctx, EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("set")
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.0D))
                                .executes(ctx -> setCurrent(ctx, self(ctx), DoubleArgumentType.getDouble(ctx, "amount")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> setCurrent(ctx, EntityArgument.getPlayer(ctx, "target"), DoubleArgumentType.getDouble(ctx, "amount"))))))
                .then(Commands.literal("add")
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg())
                                .executes(ctx -> addCurrent(ctx, self(ctx), DoubleArgumentType.getDouble(ctx, "amount")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> addCurrent(ctx, EntityArgument.getPlayer(ctx, "target"), DoubleArgumentType.getDouble(ctx, "amount"))))))
                .then(Commands.literal("fill")
                        .executes(ctx -> fill(ctx, self(ctx)))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> fill(ctx, EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("clear")
                        .executes(ctx -> setCurrent(ctx, self(ctx), 0.0D))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> setCurrent(ctx, EntityArgument.getPlayer(ctx, "target"), 0.0D))))
                .then(Commands.literal("setmax")
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.0D))
                                .executes(ctx -> setMax(ctx, self(ctx), DoubleArgumentType.getDouble(ctx, "amount")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> setMax(ctx, EntityArgument.getPlayer(ctx, "target"), DoubleArgumentType.getDouble(ctx, "amount"))))))
                .then(Commands.literal("setchange")
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg())
                                .executes(ctx -> setChange(ctx, self(ctx), DoubleArgumentType.getDouble(ctx, "amount")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> setChange(ctx, EntityArgument.getPlayer(ctx, "target"), DoubleArgumentType.getDouble(ctx, "amount")))))));
    }

    private static ServerPlayer self(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getSource().getPlayerOrException();
    }

    private static int show(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        JujutsucraftModVariables.PlayerVariables vars = vars(player);
        ctx.getSource().sendSuccess(() -> status("CE", player, vars).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int setCurrent(CommandContext<CommandSourceStack> ctx, ServerPlayer player, double amount) {
        return mutate(ctx, player, "Set CE", vars -> vars.PlayerCursePower = Math.max(0.0D, amount));
    }

    private static int addCurrent(CommandContext<CommandSourceStack> ctx, ServerPlayer player, double amount) {
        return mutate(ctx, player, "Added CE", vars -> vars.PlayerCursePower = Math.max(0.0D, vars.PlayerCursePower + amount));
    }

    private static int fill(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        return mutate(ctx, player, "Filled CE", vars -> vars.PlayerCursePower = Math.max(0.0D, vars.PlayerCursePowerMAX));
    }

    private static int setMax(CommandContext<CommandSourceStack> ctx, ServerPlayer player, double amount) {
        return mutate(ctx, player, "Set max CE", vars -> vars.PlayerCursePowerMAX = Math.max(0.0D, amount));
    }

    private static int setChange(CommandContext<CommandSourceStack> ctx, ServerPlayer player, double amount) {
        return mutate(ctx, player, "Set CE change", vars -> vars.PlayerCursePowerChange = amount);
    }

    private static int mutate(CommandContext<CommandSourceStack> ctx, ServerPlayer player, String action, CeMutation mutation) {
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("No target player."));
            return 0;
        }
        boolean[] changed = new boolean[1];
        Component[] output = new Component[1];
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(vars -> {
            mutation.apply(vars);
            vars.syncPlayerVariables((Entity)player);
            output[0] = status(action, player, vars).withStyle(ChatFormatting.GREEN);
            changed[0] = true;
        });
        if (!changed[0]) {
            ctx.getSource().sendFailure(Component.literal("Could not access CE capability for " + player.getGameProfile().getName() + "."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> output[0], true);
        return 1;
    }

    private static JujutsucraftModVariables.PlayerVariables vars(ServerPlayer player) {
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                .orElse(new JujutsucraftModVariables.PlayerVariables());
    }

    private static MutableComponent status(String prefix, ServerPlayer player, JujutsucraftModVariables.PlayerVariables vars) {
        return Component.literal(prefix + " [" + player.getGameProfile().getName() + "]: current="
                + fmt(vars.PlayerCursePower)
                + " max=" + fmt(vars.PlayerCursePowerMAX)
                + " change=" + fmt(vars.PlayerCursePowerChange));
    }

    private static String fmt(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.001D) {
            return Integer.toString((int)rounded);
        }
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    @FunctionalInterface
    private interface CeMutation {
        void apply(JujutsucraftModVariables.PlayerVariables vars);
    }
}
