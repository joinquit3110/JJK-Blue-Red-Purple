package net.mcreator.jujutsucraft.addon.piercingblood;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class PiercingBloodDebugCommands {
    private static final double DEFAULT_DISTANCE = 3.0D;
    private static final int DEFAULT_SECONDS = 30;

    private PiercingBloodDebugCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jjkbrp_pb_debug")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("arrow")
                        .executes(ctx -> spawnArrow(ctx, DEFAULT_DISTANCE, DEFAULT_SECONDS))
                        .then(Commands.argument("distance", DoubleArgumentType.doubleArg(0.5D, 16.0D))
                                .executes(ctx -> spawnArrow(ctx,
                                        DoubleArgumentType.getDouble(ctx, "distance"), DEFAULT_SECONDS))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 120))
                                        .executes(ctx -> spawnArrow(ctx,
                                                DoubleArgumentType.getDouble(ctx, "distance"),
                                                IntegerArgumentType.getInteger(ctx, "seconds")))))));
    }

    private static int spawnArrow(CommandContext<CommandSourceStack> ctx, double distance, int seconds)
            throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() <= 1.0E-8D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        }
        look = look.normalize();

        Vec3 origin = player.position()
                .add(0.0D, player.getBbHeight() * 0.72D, 0.0D)
                .add(look.scale(distance));
        int ticks = Math.max(1, seconds * 20);
        BloodShardEntity shard = BloodShardEntity.spawnDebugStill(level, player, origin, look, ticks);
        if (shard == null) {
            ctx.getSource().sendFailure(Component.literal("Could not spawn Piercing Blood debug arrow."));
            return 0;
        }

        ctx.getSource().sendSuccess(() -> Component.literal("Spawned stationary Piercing Blood arrow for "
                + seconds + "s at distance " + format(distance) + ".").withStyle(ChatFormatting.RED), true);
        return 1;
    }

    private static String format(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.001D) {
            return Integer.toString((int) rounded);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
