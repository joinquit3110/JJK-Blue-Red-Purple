package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Consistent action-bar feedback for Ten Shadows commands and costs. */
public final class TenShadowsMessages {
    private TenShadowsMessages() {
    }

    public static void info(Entity entity, String text) {
        send(entity, text, "\u25c7", ChatFormatting.AQUA);
    }

    public static void success(Entity entity, String text) {
        send(entity, text, "\u2714", ChatFormatting.GREEN);
    }

    public static void warning(Entity entity, String text) {
        send(entity, text, "\u26a0", ChatFormatting.GOLD);
    }

    public static void error(Entity entity, String text) {
        send(entity, text, "\u2716", ChatFormatting.RED);
    }

    public static void stance(Entity entity, boolean offensive) {
        send(entity, offensive ? "Offensive stance engaged" : "Defensive stance engaged", "\u25c6",
                offensive ? ChatFormatting.RED : ChatFormatting.BLUE);
    }

    private static void send(Entity entity, String text, String icon, ChatFormatting color) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        MutableComponent message = Component.literal(icon + " ").withStyle(color, ChatFormatting.BOLD)
                .append(Component.literal("[TEN SHADOWS]").withStyle(ChatFormatting.DARK_AQUA,
                        ChatFormatting.BOLD))
                .append(Component.literal("  |  ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(text).withStyle(color));
        player.displayClientMessage(message, true);
    }
}
