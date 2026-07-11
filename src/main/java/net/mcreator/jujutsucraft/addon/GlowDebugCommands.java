package net.mcreator.jujutsucraft.addon;

import java.util.Locale;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GlowDebugCommands {
    private static final String KEY_ACTIVE = "jjkbrp_glow_debug_active";
    private static final String KEY_PREVIOUS_TEAM = "jjkbrp_glow_debug_previous_team";
    private static final String KEY_UNTIL = "jjkbrp_glow_debug_until";
    private static final String TEAM_PREFIX = "jjkg_";
    private static final ChatFormatting DEFAULT_COLOR = ChatFormatting.LIGHT_PURPLE;
    private static final int DEFAULT_SECONDS = 10;
    private static final String[] COLOR_NAMES = {
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
            "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
            "yellow", "white"
    };

    private GlowDebugCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jjkbrp_glow")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("self")
                        .executes(ctx -> glowSelf(ctx, DEFAULT_COLOR, DEFAULT_SECONDS))
                        .then(Commands.argument("color", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(COLOR_NAMES, builder))
                                .executes(ctx -> glowSelf(ctx, color(ctx), DEFAULT_SECONDS))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600))
                                        .executes(ctx -> glowSelf(ctx, color(ctx), IntegerArgumentType.getInteger(ctx, "seconds"))))))
                .then(Commands.literal("npcs")
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.5D, 256.0D))
                                .executes(ctx -> glowNpcs(ctx, DoubleArgumentType.getDouble(ctx, "radius"), DEFAULT_COLOR, DEFAULT_SECONDS))
                                .then(Commands.argument("color", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(COLOR_NAMES, builder))
                                        .executes(ctx -> glowNpcs(ctx, DoubleArgumentType.getDouble(ctx, "radius"), color(ctx), DEFAULT_SECONDS))
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 600))
                                                .executes(ctx -> glowNpcs(ctx, DoubleArgumentType.getDouble(ctx, "radius"), color(ctx), IntegerArgumentType.getInteger(ctx, "seconds")))))))
                .then(Commands.literal("clear")
                        .then(Commands.literal("self")
                                .executes(ctx -> clearSelf(ctx)))
                        .then(Commands.literal("npcs")
                                .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.5D, 256.0D))
                                        .executes(ctx -> clearNpcs(ctx, DoubleArgumentType.getDouble(ctx, "radius")))))));
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living == null || living.level().isClientSide()) {
            return;
        }
        CompoundTag data = living.getPersistentData();
        if (!data.getBoolean(KEY_ACTIVE)) {
            return;
        }
        long until = data.getLong(KEY_UNTIL);
        if (until > 0L && ((ServerLevel)living.level()).getGameTime() >= until) {
            restoreTeam(living, false);
        }
    }

    private static int glowSelf(CommandContext<CommandSourceStack> ctx, ChatFormatting color, int seconds) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        applyGlow(player, color, seconds);
        ctx.getSource().sendSuccess(() -> Component.literal("Applied " + color.getName() + " glow to yourself for "
                + seconds + "s.").withStyle(color), true);
        return 1;
    }

    private static int glowNpcs(CommandContext<CommandSourceStack> ctx, double radius, ChatFormatting color, int seconds) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        AABB box = player.getBoundingBox().inflate(Math.max(0.5D, radius));
        int count = 0;
        for (LivingEntity living : player.serverLevel().getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (living instanceof Player) {
                continue;
            }
            applyGlow(living, color, seconds);
            count++;
        }
        int applied = count;
        ctx.getSource().sendSuccess(() -> Component.literal("Applied " + color.getName() + " glow to " + applied
                + " NPC/mob(s) within " + fmt(radius) + " blocks for " + seconds + "s.").withStyle(color), true);
        return count;
    }

    private static int clearSelf(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        restoreTeam(player, true);
        ctx.getSource().sendSuccess(() -> Component.literal("Cleared debug glow from yourself.").withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int clearNpcs(CommandContext<CommandSourceStack> ctx, double radius) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        AABB box = player.getBoundingBox().inflate(Math.max(0.5D, radius));
        int count = 0;
        for (LivingEntity living : player.serverLevel().getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (living instanceof Player) {
                continue;
            }
            if (living.getPersistentData().getBoolean(KEY_ACTIVE) || living.hasEffect(MobEffects.GLOWING)) {
                restoreTeam(living, true);
                count++;
            }
        }
        int cleared = count;
        ctx.getSource().sendSuccess(() -> Component.literal("Cleared debug glow from " + cleared + " NPC/mob(s) within "
                + fmt(radius) + " blocks.").withStyle(ChatFormatting.YELLOW), true);
        return count;
    }

    private static void applyGlow(LivingEntity living, ChatFormatting color, int seconds) {
        if (living == null || !(living.level() instanceof ServerLevel level)) {
            return;
        }
        Scoreboard scoreboard = level.getScoreboard();
        String scoreName = living.getScoreboardName();
        PlayerTeam current = scoreboard.getPlayersTeam(scoreName);
        CompoundTag data = living.getPersistentData();
        if (!data.getBoolean(KEY_ACTIVE) || current == null || !current.getName().startsWith(TEAM_PREFIX)) {
            data.putString(KEY_PREVIOUS_TEAM, current == null ? "" : current.getName());
        }
        PlayerTeam glowTeam = ensureTeam(scoreboard, color);
        scoreboard.addPlayerToTeam(scoreName, glowTeam);
        int ticks = Math.max(1, seconds) * 20;
        living.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false));
        data.putBoolean(KEY_ACTIVE, true);
        data.putLong(KEY_UNTIL, level.getGameTime() + ticks);
    }

    private static void restoreTeam(LivingEntity living, boolean removeEffect) {
        if (living == null || !(living.level() instanceof ServerLevel level)) {
            return;
        }
        Scoreboard scoreboard = level.getScoreboard();
        String scoreName = living.getScoreboardName();
        CompoundTag data = living.getPersistentData();
        PlayerTeam current = scoreboard.getPlayersTeam(scoreName);
        if (current != null && current.getName().startsWith(TEAM_PREFIX)) {
            scoreboard.removePlayerFromTeam(scoreName, current);
        }
        String previous = data.getString(KEY_PREVIOUS_TEAM);
        if (!previous.isBlank()) {
            PlayerTeam previousTeam = scoreboard.getPlayerTeam(previous);
            if (previousTeam != null) {
                scoreboard.addPlayerToTeam(scoreName, previousTeam);
            }
        }
        if (removeEffect) {
            living.removeEffect(MobEffects.GLOWING);
        }
        data.remove(KEY_ACTIVE);
        data.remove(KEY_PREVIOUS_TEAM);
        data.remove(KEY_UNTIL);
    }

    private static PlayerTeam ensureTeam(Scoreboard scoreboard, ChatFormatting color) {
        String name = teamName(color);
        PlayerTeam team = scoreboard.getPlayerTeam(name);
        if (team == null) {
            team = scoreboard.addPlayerTeam(name);
        }
        team.setColor(color);
        return team;
    }

    private static ChatFormatting color(CommandContext<CommandSourceStack> ctx) {
        String raw = StringArgumentType.getString(ctx, "color").toLowerCase(Locale.ROOT);
        ChatFormatting color = ChatFormatting.getByName(raw);
        if (color == null || color.getColor() == null) {
            return DEFAULT_COLOR;
        }
        return color;
    }

    private static String teamName(ChatFormatting color) {
        return switch (color) {
            case BLACK -> TEAM_PREFIX + "black";
            case DARK_BLUE -> TEAM_PREFIX + "dblue";
            case DARK_GREEN -> TEAM_PREFIX + "dgreen";
            case DARK_AQUA -> TEAM_PREFIX + "daqua";
            case DARK_RED -> TEAM_PREFIX + "dred";
            case DARK_PURPLE -> TEAM_PREFIX + "dpurple";
            case GOLD -> TEAM_PREFIX + "gold";
            case GRAY -> TEAM_PREFIX + "gray";
            case DARK_GRAY -> TEAM_PREFIX + "dgray";
            case BLUE -> TEAM_PREFIX + "blue";
            case GREEN -> TEAM_PREFIX + "green";
            case AQUA -> TEAM_PREFIX + "aqua";
            case RED -> TEAM_PREFIX + "red";
            case LIGHT_PURPLE -> TEAM_PREFIX + "lpurple";
            case YELLOW -> TEAM_PREFIX + "yellow";
            case WHITE -> TEAM_PREFIX + "white";
            default -> TEAM_PREFIX + "lpurple";
        };
    }

    private static String fmt(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.001D) {
            return Integer.toString((int)rounded);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
