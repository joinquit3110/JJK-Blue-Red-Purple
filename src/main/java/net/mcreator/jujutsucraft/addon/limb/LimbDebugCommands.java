package net.mcreator.jujutsucraft.addon.limb;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.List;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.mcreator.jujutsucraft.addon.limb.LimbData;
import net.mcreator.jujutsucraft.addon.limb.LimbGameplayHandler;
import net.mcreator.jujutsucraft.addon.limb.LimbParticles;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbSyncPacket;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Debug/test commands for the limb-loss and reverse cursed technique regrowth systems.
 *
 * <p>These commands let a developer sever, restore, or preview the regrowth of individual limbs on
 * themselves without needing to take real combat damage, which makes iterating on the regrowth
 * visuals practical. Registered under {@code /jjkbrp_limb}.</p>
 */
public final class LimbDebugCommands {
    private static final String KEY_CLOSE_CALL = "jjkbrp_rct_close_call";
    private static final double DEFAULT_NPC_RADIUS = 8.0D;
    private static final double MAX_NPC_RADIUS = 128.0D;

    /** Suggests the available limb names for tab-completion. */
    private static final SuggestionProvider<CommandSourceStack> LIMB_SUGGESTIONS = (ctx, builder) -> {
        for (LimbType type : LimbType.values()) {
            builder.suggest(type.getSerializedName());
        }
        return builder.buildFuture();
    };

    private LimbDebugCommands() {
    }

    /**
     * Registers the {@code /jjkbrp_limb} command tree.
     *
     * @param dispatcher server command dispatcher
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jjkbrp_limb").requires(src -> src.hasPermission(2))
            .then(Commands.literal("sever")
                .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                    .executes(ctx -> LimbDebugCommands.apply(ctx, LimbState.SEVERED, 0.0f))))
            .then(Commands.literal("reverse")
                .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                    .executes(ctx -> LimbDebugCommands.apply(ctx, LimbState.REVERSING, 0.0f))))
            .then(Commands.literal("progress")
                .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                    .then(Commands.argument("value", FloatArgumentType.floatArg(0.0f, 1.0f))
                        .executes(ctx -> LimbDebugCommands.apply(ctx, LimbState.REVERSING, FloatArgumentType.getFloat(ctx, "value"))))))
            .then(Commands.literal("restore")
                .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                    .executes(ctx -> LimbDebugCommands.apply(ctx, LimbState.INTACT, 0.0f))))
            .then(Commands.literal("status")
                .executes(LimbDebugCommands::showPlayerStatus))
            .then(Commands.literal("npc")
                .then(Commands.literal("sever")
                    .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                        .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.SEVERED, 0.0f, DEFAULT_NPC_RADIUS, true))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.1D, MAX_NPC_RADIUS))
                            .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.SEVERED, 0.0f, DoubleArgumentType.getDouble(ctx, "radius"), true)))))
                .then(Commands.literal("reverse")
                    .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                        .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.REVERSING, 0.0f, DEFAULT_NPC_RADIUS, false))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.1D, MAX_NPC_RADIUS))
                            .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.REVERSING, 0.0f, DoubleArgumentType.getDouble(ctx, "radius"), false)))))
                .then(Commands.literal("progress")
                    .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0.0f, 1.0f))
                            .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.REVERSING, FloatArgumentType.getFloat(ctx, "value"), DEFAULT_NPC_RADIUS, false))
                            .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.1D, MAX_NPC_RADIUS))
                                .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.REVERSING, FloatArgumentType.getFloat(ctx, "value"), DoubleArgumentType.getDouble(ctx, "radius"), false))))))
                .then(Commands.literal("restore")
                    .then(Commands.argument("limb", StringArgumentType.word()).suggests(LIMB_SUGGESTIONS)
                        .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.INTACT, 0.0f, DEFAULT_NPC_RADIUS, false))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.1D, MAX_NPC_RADIUS))
                            .executes(ctx -> LimbDebugCommands.applyNpcLimb(ctx, LimbState.INTACT, 0.0f, DoubleArgumentType.getDouble(ctx, "radius"), false)))))
                .then(Commands.literal("clear")
                    .executes(ctx -> LimbDebugCommands.clearNpc(ctx, DEFAULT_NPC_RADIUS))
                    .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.1D, MAX_NPC_RADIUS))
                        .executes(ctx -> LimbDebugCommands.clearNpc(ctx, DoubleArgumentType.getDouble(ctx, "radius")))))
                .then(Commands.literal("status")
                    .executes(ctx -> LimbDebugCommands.showNpcStatus(ctx, DEFAULT_NPC_RADIUS))
                    .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0.1D, MAX_NPC_RADIUS))
                        .executes(ctx -> LimbDebugCommands.showNpcStatus(ctx, DoubleArgumentType.getDouble(ctx, "radius"))))))
            .then(Commands.literal("clear")
                .executes(LimbDebugCommands::clearAll)));
        dispatcher.register(Commands.literal("jjkbrp_rct").requires(src -> src.hasPermission(2))
            .then(Commands.literal("closecalls")
                .executes(LimbDebugCommands::showCloseCalls)
                .then(Commands.literal("set")
                    .then(Commands.argument("count", IntegerArgumentType.integer(0))
                        .executes(ctx -> LimbDebugCommands.setCloseCalls(ctx, IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("add")
                    .then(Commands.argument("amount", IntegerArgumentType.integer())
                        .executes(ctx -> LimbDebugCommands.addCloseCalls(ctx, IntegerArgumentType.getInteger(ctx, "amount")))))
                .then(Commands.literal("reset")
                    .executes(ctx -> LimbDebugCommands.setCloseCalls(ctx, 0))))
            .then(Commands.literal("cutscene")
                .executes(LimbDebugCommands::playRctAwakeningCutscene)
                .then(Commands.literal("start")
                    .executes(LimbDebugCommands::playRctAwakeningCutscene))
                .then(Commands.literal("cancel")
                    .executes(LimbDebugCommands::cancelRctAwakeningCutscene))));
    }

    /**
     * Applies a state/progress change to a single limb on the executing player.
     *
     * @param ctx command context
     * @param state target limb state
     * @param progress regrowth progress to apply when reversing
     * @return command result count
     */
    private static int apply(CommandContext<CommandSourceStack> ctx, LimbState state, float progress) {
        ServerPlayer player;
        try {
            player = ctx.getSource().getPlayerOrException();
        }
        catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("This command must be run by a player."));
            return 0;
        }
        String name = StringArgumentType.getString(ctx, "limb");
        LimbType type = LimbType.fromName(name);
        if (type == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown limb: " + name));
            return 0;
        }
        ServerPlayer target = player;
        LimbCapabilityProvider.get((LivingEntity)player).ifPresent(data -> {
            data.setState(type, state);
            if (state == LimbState.REVERSING) {
                data.setRegenProgress(type, progress);
            }
            if (state == LimbState.SEVERED) {
                LimbParticles.spawnSeverBloodBurst((LivingEntity)target, type);
            }
            LimbDebugCommands.syncAndRefresh(target, (LimbData)data);
        });
        ctx.getSource().sendSuccess(() -> Component.literal("Set " + type.getSerializedName() + " -> " + state + (state == LimbState.REVERSING ? " (" + (int)(progress * 100.0f) + "%)" : "")), false);
        return 1;
    }

    /**
     * Restores every limb on the executing player to intact.
     *
     * @param ctx command context
     * @return command result count
     */
    private static int clearAll(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player;
        try {
            player = ctx.getSource().getPlayerOrException();
        }
        catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("This command must be run by a player."));
            return 0;
        }
        ServerPlayer target = player;
        LimbCapabilityProvider.get((LivingEntity)player).ifPresent(data -> {
            for (LimbType type : LimbType.values()) {
                data.setState(type, LimbState.INTACT);
                data.setRegenProgress(type, 0.0f);
            }
            LimbDebugCommands.syncAndRefresh(target, (LimbData)data);
        });
        ctx.getSource().sendSuccess(() -> Component.literal("All limbs restored."), false);
        return 1;
    }

    private static int applyNpcLimb(CommandContext<CommandSourceStack> ctx, LimbState state, float progress, double radius, boolean severPipeline) {
        LimbType type = parseLimb(ctx);
        if (type == null) {
            return 0;
        }
        List<LivingEntity> targets = nearbyNpcTargets(ctx, radius, true);
        if (targets.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No allowlisted JJC NPC targets within " + formatRadius(radius) + " blocks."));
            return 0;
        }
        int affected = 0;
        for (LivingEntity target : targets) {
            boolean changed = applyNpcLimbToTarget(target, type, state, progress, severPipeline);
            if (changed) {
                ++affected;
            }
        }
        if (affected <= 0) {
            ctx.getSource().sendFailure(Component.literal("No NPC limb data changed. Check limb gamerules and the JJC NPC limb allowlist."));
            return 0;
        }
        String suffix = state == LimbState.REVERSING ? " (" + (int)(progress * 100.0f) + "%)" : "";
        int affectedCount = affected;
        ctx.getSource().sendSuccess(() -> Component.literal("Set " + type.getSerializedName() + " -> " + state + suffix + " on " + affectedCount + " NPC(s) within " + formatRadius(radius) + " blocks."), false);
        return affected;
    }

    private static boolean applyNpcLimbToTarget(LivingEntity target, LimbType type, LimbState state, float progress, boolean severPipeline) {
        if (state != LimbState.INTACT && !JjcNpcLimbAllowlist.isAllowedNpc(target)) {
            return false;
        }
        final boolean[] changed = {false};
        LimbCapabilityProvider.get(target).ifPresent(data -> {
            LimbState before = data.getState(type);
            float beforeProgress = data.getRegenProgress(type);
            if (severPipeline) {
                LimbLossHandler.severLimb(target, data, type, null);
                changed[0] = data.getState(type) != before || data.getRegenProgress(type) != beforeProgress;
                return;
            }
            data.setState(type, state);
            if (state == LimbState.REVERSING) {
                data.setRegenProgress(type, progress);
                LimbParticles.spawnRegenParticles(target, type, progress);
            } else {
                data.setRegenProgress(type, 0.0f);
            }
            if (state == LimbState.SEVERED) {
                LimbParticles.spawnSeverBloodBurst(target, type);
            } else if (state == LimbState.INTACT && (before == LimbState.SEVERED || before == LimbState.REVERSING)) {
                LimbParticles.spawnRegenCompleteBurst(target, type);
            }
            LimbDebugCommands.syncAndRefresh(target, data);
            changed[0] = data.getState(type) != before || data.getRegenProgress(type) != beforeProgress;
        });
        return changed[0];
    }

    private static int clearNpc(CommandContext<CommandSourceStack> ctx, double radius) {
        List<LivingEntity> targets = nearbyNpcTargets(ctx, radius, false);
        if (targets.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No living NPC targets within " + formatRadius(radius) + " blocks."));
            return 0;
        }
        int affected = 0;
        for (LivingEntity target : targets) {
            final boolean[] changed = {false};
            LimbCapabilityProvider.get(target).ifPresent(data -> {
                for (LimbType type : LimbType.values()) {
                    if (data.getState(type) != LimbState.INTACT || data.getRegenProgress(type) != 0.0f) {
                        changed[0] = true;
                    }
                    data.setState(type, LimbState.INTACT);
                    data.setRegenProgress(type, 0.0f);
                }
                LimbDebugCommands.syncAndRefresh(target, data);
            });
            if (changed[0]) {
                ++affected;
            }
        }
        if (affected <= 0) {
            ctx.getSource().sendFailure(Component.literal("All NPC limbs were already intact within " + formatRadius(radius) + " blocks."));
            return 0;
        }
        int affectedCount = affected;
        ctx.getSource().sendSuccess(() -> Component.literal("Restored all limbs on " + affectedCount + " NPC(s) within " + formatRadius(radius) + " blocks."), false);
        return affected;
    }

    private static int showPlayerStatus(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getCommandPlayer(ctx);
        if (player == null) {
            return 0;
        }
        LimbCapabilityProvider.get((LivingEntity)player).ifPresent(data ->
                ctx.getSource().sendSuccess(() -> Component.literal("Player limbs: " + formatLimbState(data)), false));
        return 1;
    }

    private static int showNpcStatus(CommandContext<CommandSourceStack> ctx, double radius) {
        List<LivingEntity> targets = nearbyNpcTargets(ctx, radius, false);
        if (targets.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No living NPC targets within " + formatRadius(radius) + " blocks."));
            return 0;
        }
        int shown = 0;
        for (LivingEntity target : targets) {
            if (shown >= 8) {
                break;
            }
            final int index = ++shown;
            LimbCapabilityProvider.get(target).ifPresent(data -> {
                String id = String.valueOf(JjcNpcLimbAllowlist.getEntityTypeId(target));
                String flags = (JjcNpcLimbAllowlist.isAllowedNpc(target) ? "allow" : "blocked")
                        + (JjcNpcLimbAllowlist.isCurseLike(target) ? ",curse" : "")
                        + (LimbLossHandler.isHeavenlyRestriction(target) ? ",hr" : "");
                ctx.getSource().sendSuccess(() -> Component.literal("#" + index + " " + id + " hp="
                        + String.format(java.util.Locale.ROOT, "%.1f/%.1f", target.getHealth(), target.getMaxHealth())
                        + " [" + flags + "] " + formatLimbState(data)), false);
            });
        }
        int count = shown;
        ctx.getSource().sendSuccess(() -> Component.literal("Shown " + count + " NPC limb status record(s) within " + formatRadius(radius) + " blocks."), false);
        return shown;
    }

    private static String formatLimbState(LimbData data) {
        StringBuilder builder = new StringBuilder();
        for (LimbType type : LimbType.values()) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            LimbState state = data.getState(type);
            builder.append(type.getSerializedName()).append('=').append(state);
            if (state == LimbState.REVERSING) {
                builder.append('@').append((int)(data.getRegenProgress(type) * 100.0f)).append('%');
            }
        }
        return builder.toString();
    }

    private static LimbType parseLimb(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "limb");
        LimbType type = LimbType.fromName(name);
        if (type == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown limb: " + name));
        }
        return type;
    }

    private static List<LivingEntity> nearbyNpcTargets(CommandContext<CommandSourceStack> ctx, double radius, boolean requireAllowlisted) {
        ServerLevel level = ctx.getSource().getLevel();
        Vec3 center = ctx.getSource().getPosition();
        AABB bounds = new AABB(center, center).inflate(Math.max(0.1D, Math.min(radius, MAX_NPC_RADIUS)));
        return level.getEntitiesOfClass(LivingEntity.class, bounds, entity ->
                entity != null
                        && entity.isAlive()
                        && !entity.isRemoved()
                        && !(entity instanceof Player)
                        && !(entity instanceof ArmorStand)
                        && (!requireAllowlisted || JjcNpcLimbAllowlist.isAllowedNpc(entity))
                        && EntitySelector.NO_SPECTATORS.test((Entity)entity));
    }

    private static String formatRadius(double radius) {
        if (Math.abs(radius - Math.rint(radius)) < 0.001D) {
            return Integer.toString((int)Math.rint(radius));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", radius);
    }

    private static int showCloseCalls(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getCommandPlayer(ctx);
        if (player == null) {
            return 0;
        }
        int count = player.getPersistentData().getInt(KEY_CLOSE_CALL);
        int required = AddonGameRules.positiveInt(player, AddonGameRules.RCT_LEVEL3_CLOSE_CALLS_REQUIRED, 20);
        ctx.getSource().sendSuccess(() -> Component.literal("RCT close calls: " + count + "/" + required), false);
        return 1;
    }

    private static int addCloseCalls(CommandContext<CommandSourceStack> ctx, int amount) {
        ServerPlayer player = getCommandPlayer(ctx);
        if (player == null) {
            return 0;
        }
        int next = Math.max(0, player.getPersistentData().getInt(KEY_CLOSE_CALL) + amount);
        return setCloseCalls(ctx, next);
    }

    private static int setCloseCalls(CommandContext<CommandSourceStack> ctx, int count) {
        ServerPlayer player = getCommandPlayer(ctx);
        if (player == null) {
            return 0;
        }
        int value = Math.max(0, count);
        int required = AddonGameRules.positiveInt(player, AddonGameRules.RCT_LEVEL3_CLOSE_CALLS_REQUIRED, 20);
        player.getPersistentData().putInt(KEY_CLOSE_CALL, value);
        RCTLevel3Handler.notifyCloseCall(player, value);
        RCTLevel3Handler.checkAndGrantRCTLevel3(player);
        ctx.getSource().sendSuccess(() -> Component.literal("Set RCT close calls to " + value + "/" + required + "."), false);
        return 1;
    }

    private static int playRctAwakeningCutscene(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getCommandPlayer(ctx);
        if (player == null) {
            return 0;
        }
        if (!RctAwakeningCutscene.start(player)) {
            ctx.getSource().sendFailure(Component.literal("RCT awakening cutscene is disabled by gamerule."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Started RCT awakening cutscene."), false);
        return 1;
    }

    private static int cancelRctAwakeningCutscene(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getCommandPlayer(ctx);
        if (player == null) {
            return 0;
        }
        if (!RctAwakeningCutscene.cancel(player)) {
            ctx.getSource().sendFailure(Component.literal("No active RCT awakening cutscene to cancel."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Cancelled RCT awakening cutscene."), false);
        return 1;
    }

    private static ServerPlayer getCommandPlayer(CommandContext<CommandSourceStack> ctx) {
        try {
            return ctx.getSource().getPlayerOrException();
        }
        catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("This command must be run by a player."));
            return null;
        }
    }

    /**
     * Refreshes gameplay penalties and pushes the updated limb state to clients.
     *
     * @param player player whose limb state changed
     * @param data current limb data
     */
    private static void syncAndRefresh(ServerPlayer player, LimbData data) {
        LimbDebugCommands.syncAndRefresh((LivingEntity)player, data);
    }

    private static void syncAndRefresh(LivingEntity entity, LimbData data) {
        LimbGameplayHandler.refreshDebuffs(entity, data);
        LimbGameplayHandler.enforceEquipmentForMissingLimbs(entity, data);
        LimbSyncPacket.sendToTrackingPlayers(entity, data);
        if (entity instanceof ServerPlayer player) {
            LimbSyncPacket.sendToPlayer(player, entity, data);
        }
    }
}
