package net.mcreator.jujutsucraft.addon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.mcreator.jujutsucraft.addon.combat.CombatTrainingHandler;
import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.ComboState;
import net.mcreator.jujutsucraft.addon.combat.CombatFeelConfig;
import net.mcreator.jujutsucraft.addon.combat.GuardSystem;
import net.mcreator.jujutsucraft.addon.combat.MartialSkills;
import net.mcreator.jujutsucraft.addon.combat.MartialTransientState;
import net.mcreator.jujutsucraft.addon.combat.MartialTrainingDummy;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;

public final class MartialTrainingCommands {
    private MartialTrainingCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("martialtraining")
                .requires(src -> src.hasPermission(0))
                .executes(MartialTrainingCommands::open)
                .then(Commands.literal("info").executes(MartialTrainingCommands::info))
                .then(Commands.literal("debug").requires(src -> src.hasPermission(0)).executes(MartialTrainingCommands::debug)
                        .then(Commands.literal("reset").requires(src -> src.hasPermission(2)).executes(MartialTrainingCommands::debugReset)))
                .then(Commands.literal("testhit").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, ComboConstants.COMBO_HIT_MAX))
                                .executes(ctx -> testHit(ctx, IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("testconfirm").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, ComboConstants.COMBO_HIT_MAX))
                                .executes(ctx -> testConfirm(ctx, IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("testhud").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("hits", IntegerArgumentType.integer(0, ComboConstants.COMBO_HIT_MAX))
                                .executes(ctx -> testHud(ctx, IntegerArgumentType.getInteger(ctx, "hits")))))
                .then(Commands.literal("setcombo").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("hits", IntegerArgumentType.integer(0, ComboConstants.COMBO_HIT_MAX))
                                .executes(ctx -> setCombo(ctx, IntegerArgumentType.getInteger(ctx, "hits")))))
                .then(Commands.literal("unlockcombo").requires(src -> src.hasPermission(2))
                        .executes(MartialTrainingCommands::unlockCombo))
                .then(Commands.literal("dummy").requires(src -> src.hasPermission(2))
                        .then(Commands.literal("melee").executes(ctx -> spawnDummy(ctx, MartialTrainingDummy.MODE_MELEE)))
                        .then(Commands.literal("ranged").executes(ctx -> spawnDummy(ctx, MartialTrainingDummy.MODE_RANGED)))
                        .then(Commands.literal("clear").executes(MartialTrainingCommands::clearDummies)))
                .then(Commands.literal("reset").requires(src -> src.hasPermission(2)).executes(MartialTrainingCommands::reset))
                .then(Commands.literal("addxp").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg())
                                .executes(ctx -> addXp(ctx, DoubleArgumentType.getDouble(ctx, "amount")))))
                .then(Commands.literal("addpoints").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                .executes(ctx -> addPoints(ctx, IntegerArgumentType.getInteger(ctx, "amount")))))
                .then(Commands.literal("setskill").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("skill", StringArgumentType.word()).suggests((ctx, builder) -> {
                            for (MartialSkills.Skill skill : MartialSkills.Skill.values()) {
                                builder.suggest(skill.id());
                            }
                            return builder.buildFuture();
                        }).then(Commands.argument("level", IntegerArgumentType.integer(0, MartialSkills.MAX_LEVEL))
                                .executes(ctx -> setSkill(ctx, StringArgumentType.getString(ctx, "skill"), IntegerArgumentType.getInteger(ctx, "level"))))));
        dispatcher.register(root);
    }

    private static int open(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        ModNetworking.openMartialTraining(player);
        return 1;
    }

    private static int debug(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        var data = player.getPersistentData();
        ComboState state = ComboHandler.getState(data);
        int comboPool = data.contains(ComboConstants.KEY_COMBO_COUNT)
                ? data.getInt(ComboConstants.KEY_COMBO_COUNT)
                : data.getInt(ComboConstants.KEY_HIT_COUNT);
        ctx.getSource().sendSuccess(() -> Component.literal("Martial debug: state=" + state
                + " hits=" + data.getInt(ComboConstants.KEY_HIT_COUNT)
                + " pool=" + comboPool
                + " pending=" + data.getBoolean(ComboConstants.KEY_PENDING_PHYSICAL_ATTACK)
                + " lock=" + data.getBoolean(ComboConstants.KEY_COMBO_TEST_LOCK)
                + " grabStart=" + data.getInt(ComboConstants.KEY_GRAB_START_HITS)
                + " consumed=" + data.getBoolean(ComboConstants.KEY_PENDING_PHYSICAL_CONSUMED)
                + " recent=" + ComboHandler.isRecentPhysicalAttack(player)
                + " until=" + data.getLong(ComboConstants.KEY_PENDING_PHYSICAL_VALID_UNTIL)
                + " attack=" + data.getBoolean("attack")
                + " effect=" + data.getDouble("effect")
                + " projectile=" + data.getDouble("projectile_type")).withStyle(ChatFormatting.AQUA), false);
        ctx.getSource().sendSuccess(() -> Component.literal("starts=" + data.getInt(ComboConstants.KEY_DEBUG_ATTACK_STARTS)
                + " rangeHits=" + data.getInt(ComboConstants.KEY_DEBUG_RANGE_HITS)
                + " confirmed=" + data.getInt(ComboConstants.KEY_DEBUG_CONFIRMED_HITS)
                + " lastTick=" + data.getLong(ComboConstants.KEY_DEBUG_LAST_TICK)
                + " target=" + data.getString(ComboConstants.KEY_DEBUG_LAST_TARGET)
                + " reason=" + data.getString(ComboConstants.KEY_DEBUG_LAST_REASON)).withStyle(ChatFormatting.GRAY), false);
        ctx.getSource().sendSuccess(() -> Component.literal("shape=" + data.getString(ComboConstants.KEY_DEBUG_LAST_SHAPE)).withStyle(ChatFormatting.DARK_AQUA), false);
        int guardRef = MartialSkills.getLevel(player, MartialSkills.Skill.GUARD_REFINEMENT);
        int dodgeRef = MartialSkills.getLevel(player, MartialSkills.Skill.DODGE_REFLEX);
        long iframeLeft = Math.max(0L, data.getLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL) - player.tickCount);
        boolean activeDodgeIframe = net.mcreator.jujutsucraft.addon.combat.DodgeSystem.hasActiveDodgeIframe(player);
        long guardStart = data.getLong(ComboConstants.KEY_GUARD_START_TICK);
        long guardDelta = guardStart > 0L ? Math.max(0L, player.tickCount - guardStart) : -1L;
        GuardSystem.GuardOutcome liveGuardOutcome = liveGuardOutcome(player, guardDelta);
        boolean addonDeflectEligible = GuardSystem.hasDeflectCounterCombo(player)
                && GuardSystem.canDeflectFromDefenseState(liveGuardOutcome, activeDodgeIframe, guardRef);
        ctx.getSource().sendSuccess(() -> Component.literal("defense: guardRef=" + guardRef
                + " parryUnlocked=" + MartialSkills.parryUnlocked(guardRef)
                + " iframeDeflect=" + (guardRef >= MartialSkills.MAX_LEVEL)
                + " dodgeRef=" + dodgeRef
                + " iframeActive=" + activeDodgeIframe
                + " rawIframeLeft=" + iframeLeft
                + " guarding=" + isGuarding(player)
                + " guardDelta=" + guardDelta
                + " addonGuardOutcome=" + liveGuardOutcome
                + " addonDeflectEligible=" + addonDeflectEligible
                + " autoCounter=" + data.getBoolean(ComboConstants.KEY_AUTO_COUNTER_ACTIVE)
                + " counterLeft=" + data.getInt(ComboConstants.KEY_AUTO_COUNTER_LEFT)).withStyle(ChatFormatting.YELLOW), false);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int debugReset(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        var data = player.getPersistentData();
        data.putInt(ComboConstants.KEY_DEBUG_ATTACK_STARTS, 0);
        data.putInt(ComboConstants.KEY_DEBUG_RANGE_HITS, 0);
        data.putInt(ComboConstants.KEY_DEBUG_CONFIRMED_HITS, 0);
        data.putLong(ComboConstants.KEY_DEBUG_LAST_TICK, 0L);
        data.putString(ComboConstants.KEY_DEBUG_LAST_TARGET, "");
        data.putString(ComboConstants.KEY_DEBUG_LAST_REASON, "debug_reset");
        data.putString(ComboConstants.KEY_DEBUG_LAST_SHAPE, "");
        ctx.getSource().sendSuccess(() -> Component.literal("Martial debug counters reset.").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int testHit(CommandContext<CommandSourceStack> ctx, int count) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        for (int i = 0; i < count; i++) {
            ComboHandler.onPhysicalHitLanded(player.level(), player, player.getX(), player.getY(), player.getZ());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Simulated " + count + " martial hit(s). Check Combo HUD xN.").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int testConfirm(CommandContext<CommandSourceStack> ctx, int count) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        var data = player.getPersistentData();
        boolean oldAttack = data.getBoolean("attack");
        boolean oldDomainAttack = data.getBoolean("DomainAttack");
        double oldEffect = data.getDouble("effect");
        double oldProjectile = data.getDouble("projectile_type");
        try {
            for (int i = 0; i < count; i++) {
                ComboHandler.markPhysicalAttackStart(player.level(), player);
                data.putBoolean("attack", true);
                data.putBoolean("DomainAttack", false);
                data.putDouble("effect", 5.0);
                data.putDouble("projectile_type", 1.0);
                ComboHandler.onRangeAttackConnected(player.level(), player, player, 1.0f);
                ComboHandler.markPhysicalAttackEnd(player);
            }
        } finally {
            data.putBoolean("attack", oldAttack);
            data.putBoolean("DomainAttack", oldDomainAttack);
            data.putDouble("effect", oldEffect);
            data.putDouble("projectile_type", oldProjectile);
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Confirmed " + count + " synthetic physical hit(s) through marker pipeline.").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int testHud(CommandContext<CommandSourceStack> ctx, int hits) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        var data = player.getPersistentData();
        data.putInt(ComboConstants.KEY_STATE, hits > 0 ? ComboState.LIGHT_CHAIN.ordinal() : ComboState.IDLE.ordinal());
        data.putInt(ComboConstants.KEY_HIT_COUNT, hits);
        data.putInt(ComboConstants.KEY_COMBO_COUNT, hits);
        data.putInt(ComboConstants.KEY_DECAY_TIMER, 0);
        data.putInt(ComboConstants.KEY_COMBO_BEST, Math.max(data.getInt(ComboConstants.KEY_COMBO_BEST), hits));
        ctx.getSource().sendSuccess(() -> Component.literal("Forced Martial HUD combo x" + hits + ".").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int setCombo(CommandContext<CommandSourceStack> ctx, int hits) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        ComboHandler.resetCombo(player);
        var data = player.getPersistentData();
        data.putBoolean(ComboConstants.KEY_COMBO_TEST_LOCK, true);
        data.putInt(ComboConstants.KEY_STATE, hits > 0 ? ComboState.LIGHT_CHAIN.ordinal() : ComboState.IDLE.ordinal());
        data.putInt(ComboConstants.KEY_HIT_COUNT, hits);
        data.putInt(ComboConstants.KEY_COMBO_COUNT, hits);
        data.putInt(ComboConstants.KEY_DECAY_TIMER, 0);
        data.putInt(ComboConstants.KEY_TIMER, 0);
        data.putInt(ComboConstants.KEY_RECOVERY_TIMER, 0);
        data.putInt(ComboConstants.KEY_GRAB_TICKS, 0);
        data.putInt(ComboConstants.KEY_BEATDOWN_HITS, 0);
        data.putInt(ComboConstants.KEY_BEATDOWN_MAX, 0);
        data.putInt(ComboConstants.KEY_COMBO_BEST, Math.max(data.getInt(ComboConstants.KEY_COMBO_BEST), hits));
        data.remove(ComboConstants.KEY_TARGET_UUID);
        data.remove(ComboConstants.KEY_GRAB_HAND);
        data.remove(ComboConstants.KEY_GRAB_START_HITS);
        ctx.getSource().sendSuccess(() -> Component.literal("Set and locked Martial combo x" + hits + ". Use /martialtraining unlockcombo to restore decay.").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int unlockCombo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        player.getPersistentData().putBoolean(ComboConstants.KEY_COMBO_TEST_LOCK, false);
        ctx.getSource().sendSuccess(() -> Component.literal("Martial combo test lock disabled.").withStyle(ChatFormatting.AQUA), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int spawnDummy(CommandContext<CommandSourceStack> ctx, String mode) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        if (MartialTrainingDummy.spawn(player, mode) == null) {
            ctx.getSource().sendFailure(Component.literal("Failed to spawn training dummy."));
            return 0;
        }
        boolean ranged = MartialTrainingDummy.MODE_RANGED.equals(mode);
        ctx.getSource().sendSuccess(() -> Component.literal("Spawned " + (ranged ? "ranged" : "melee")
                + " training dummy. " + (ranged
                        ? "It fires arrows on a timer \u2014 time a Parry (Guard Ref Lv3+) to deflect."
                        : "It throws telegraphed bursts \u2014 test guard / perfect-guard / parry+counter / dodge.")
                + " Use /martialtraining dummy clear to remove.").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int clearDummies(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        int removed = MartialTrainingDummy.clear(player);
        ctx.getSource().sendSuccess(() -> Component.literal("Removed " + removed + " training dummy(ies).").withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        StringBuilder skills = new StringBuilder();
        for (MartialSkills.Skill skill : MartialSkills.Skill.values()) {
            if (skills.length() > 0) skills.append(", ");
            skills.append(skill.id()).append("=").append(MartialSkills.getLevel(player, skill));
        }
        int xpRequired = AddonGameRules.positiveInt(player, AddonGameRules.MARTIAL_XP_CONVERSION_THRESHOLD,
                (int) ComboConstants.XP_PER_TRAINING_POINT);
        ctx.getSource().sendSuccess(() -> Component.literal("Martial XP " + (int)CombatTrainingHandler.getCombatXp(player)
                + "/" + xpRequired
                + " | TP " + CombatTrainingHandler.getTrainingPoints(player)
                + " | Best x" + CombatTrainingHandler.getBestComboChain(player)).withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> Component.literal(skills.toString()).withStyle(ChatFormatting.GRAY), false);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int addXp(CommandContext<CommandSourceStack> ctx, double amount) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        CombatTrainingHandler.grantXp(player, amount);
        ctx.getSource().sendSuccess(() -> Component.literal("Added " + (int)amount + " martial XP.").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int addPoints(CommandContext<CommandSourceStack> ctx, int amount) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        int next = Math.max(0, player.getPersistentData().getInt(ComboConstants.KEY_TRAINING_POINTS) + amount);
        player.getPersistentData().putInt(ComboConstants.KEY_TRAINING_POINTS, next);
        ctx.getSource().sendSuccess(() -> Component.literal("Martial training points set to " + next + ".").withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        int refund = MartialSkills.reset(player);
        MartialTransientState.clearAfterTrainingReset(player);
        ctx.getSource().sendSuccess(() -> Component.literal("Reset Martial Training, refunded " + refund + " TP.").withStyle(ChatFormatting.AQUA), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static int setSkill(CommandContext<CommandSourceStack> ctx, String skillName, int level) {
        ServerPlayer player = getPlayer(ctx);
        if (player == null) return 0;
        MartialSkills.Skill skill = MartialSkills.Skill.byId(skillName);
        if (skill == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown martial skill: " + skillName));
            return 0;
        }
        int clamped = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, level));
        player.getPersistentData().putInt(skill.nbtKey(), clamped);
        boolean clearedTransient = MartialTransientState.clearForSkillLevel(player, skill, clamped);
        ctx.getSource().sendSuccess(() -> Component.literal(skill.displayName() + " set to Lv " + clamped
                + (clearedTransient ? " (cleared transient martial state)." : ".")).withStyle(ChatFormatting.GREEN), true);
        ModNetworking.sendMartialSync(player);
        return 1;
    }

    private static boolean isGuarding(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        MobEffect guard = (MobEffect) JujutsucraftModMobEffects.GUARD.get();
        return player.getPersistentData().getBoolean("guard")
                || (guard != null && player.hasEffect(guard));
    }

    private static GuardSystem.GuardOutcome liveGuardOutcome(ServerPlayer player, long guardDelta) {
        if (player == null || !isGuarding(player)) {
            return GuardSystem.GuardOutcome.NONE;
        }
        if (guardDelta < 0L) {
            return GuardSystem.GuardOutcome.NORMAL_BLOCK;
        }
        CombatFeelConfig.Guard guardConfig = CombatFeelConfig.snapshot(player.level()).guard();
        var profile = GuardSystem.guardProfile(player, guardConfig);
        GuardSystem.GuardOutcome outcome = GuardSystem.classify(true, (int)Math.min(Integer.MAX_VALUE, guardDelta),
                profile.perfectWindowTicks(), profile.parryWindowTicks(), guardConfig.perfectBlockEnabled(),
                guardConfig.parryEnabled(), profile.parryUnlocked(), false);
        if ((outcome == GuardSystem.GuardOutcome.PERFECT_BLOCK || outcome == GuardSystem.GuardOutcome.PARRY)
                && player.getPersistentData().getInt(ComboConstants.KEY_HIT_COUNT) < 1) {
            return GuardSystem.GuardOutcome.NORMAL_BLOCK;
        }
        return outcome;
    }

    private static ServerPlayer getPlayer(CommandContext<CommandSourceStack> ctx) {
        try {
            return ctx.getSource().getPlayerOrException();
        } catch (Exception ignored) {
            ctx.getSource().sendFailure(Component.literal("This command must be run by a player."));
            return null;
        }
    }
}
