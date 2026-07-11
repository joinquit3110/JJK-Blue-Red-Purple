package net.mcreator.jujutsucraft.addon.tenshadows;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class TenShadowsCosts {
    private static final double EPSILON = 1.0E-6D;
    private static final int EMPTY_MESSAGE_INTERVAL = 20;
    private static final String KEY_BASE_COOLDOWN_UNTIL = "jjkbrp_ts_base_cooldown_until";
    private static final String KEY_ORIGINAL_CAST_REFUND_TICK = "jjkbrp_ts_original_cast_refund_tick";
    private static final String KEY_CHANNEL_EMPTY_MESSAGE_TICK = "jjkbrp_ts_channel_empty_message_tick";
    private static final String KEY_NPC_RAW_CE_SPENT = "jjkbrp_ts_npc_raw_ce_spent";
    private static final String KEY_REPLACEMENT_CAST_FREE = "jjkbrp_ts_replacement_cast_free";
    private static final String KEY_ACTIVATION_PAYMENT = "jjkbrp_ts_activation_payment";
    public static final String KEY_ORIGINAL_CAST_COST_CHARGED = "jjkbrp_ts_original_cast_cost_charged";

    private TenShadowsCosts() {
    }

    public static boolean tryStart(Entity caster, TenShadowsMove move) {
        return tryStart(caster, move, false);
    }

    /**
     * Starts a Shift variant reached through JujutsuCraft's normal technique pipeline.
     * The original procedure has already validated the pre-existing cooldown and then
     * applies a fresh cooldown before it invokes the summon procedure we intercept.
     */
    public static boolean tryStartFromOriginalCast(Entity caster, TenShadowsMove move) {
        refundOriginalCastCost(caster);
        boolean started = tryStart(caster, move, true);
        if (caster != null) {
            caster.getPersistentData().remove(KEY_REPLACEMENT_CAST_FREE);
        }
        return started;
    }

    /** Records whether the base pipeline actually charged CE before a summon interception. */
    public static void recordOriginalCastPayment(Entity caster, boolean costWasCharged) {
        if (caster != null) {
            caster.getPersistentData().putBoolean(KEY_ORIGINAL_CAST_COST_CHARGED, costWasCharged);
        }
    }

    /** Replaces JJC's already-spent base summon cost with the configured variant cost. */
    public static void refundOriginalCastCost(Entity caster) {
        if (!(caster instanceof Player player) || player.isCreative()) {
            return;
        }
        CompoundTag data = caster.getPersistentData();
        boolean refundAllowed = !data.contains(KEY_ORIGINAL_CAST_COST_CHARGED)
                || data.getBoolean(KEY_ORIGINAL_CAST_COST_CHARGED);
        data.remove(KEY_ORIGINAL_CAST_COST_CHARGED);
        if (!refundAllowed) {
            data.putBoolean(KEY_REPLACEMENT_CAST_FREE, true);
            return;
        }
        long now = caster.level().getGameTime();
        if (data.contains(KEY_ORIGINAL_CAST_REFUND_TICK)
                && data.getLong(KEY_ORIGINAL_CAST_REFUND_TICK) == now) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null) {
            return;
        }
        double baseCost = Math.max(0.0D, vars.PlayerSelectCurseTechniqueCost);
        vars.PlayerCursePower = Math.min(vars.PlayerCursePowerMAX,
                vars.PlayerCursePower + baseCost);
        vars.syncPlayerVariables(player);
        data.putLong(KEY_ORIGINAL_CAST_REFUND_TICK, now);
    }

    private static boolean tryStart(Entity caster, TenShadowsMove move, boolean originalCastAlreadyValidated) {
        if (caster == null || move == null) {
            notifyFailure(caster, "Unavailable");
            return false;
        }
        // Cooldown feedback is rendered by the base HUD and wheel; avoid a duplicate actionbar message.
        if (cooldownBlocked(caster, move, originalCastAlreadyValidated)) {
            return false;
        }
        if (!isTamed(caster, move)) {
            notifyFailure(caster, "This shikigami is not tamed yet");
            return false;
        }
        int rawCe = TenShadowsRules.ce(caster, move);
        if (!spendActivation(caster, rawCe)) {
            notifyFailure(caster, "Not enough cursed energy");
            return false;
        }
        if (move != TenShadowsMove.RABBIT_SURF && move != TenShadowsMove.PIERCING_WATER
                && move != TenShadowsMove.OROCHI_GRAB && move != TenShadowsMove.OX_RIDE) {
            startCooldown(caster, move);
        }
        return true;
    }

    public static boolean spend(Entity caster, double amount) {
        if (amount <= EPSILON || caster == null) {
            return true;
        }
        if (!(caster instanceof Player player)) {
            recordNpcRawSpend(caster, amount);
            return true;
        }
        if (player.isCreative()) {
            return true;
        }
        double effective = effectiveContinuousCost(caster, amount);
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null || vars.PlayerCursePower + EPSILON < effective) {
            notifyChannelEmpty(caster);
            return false;
        }
        vars.PlayerCursePower = Math.max(0.0D, vars.PlayerCursePower - effective);
        vars.syncPlayerVariables(player);
        return true;
    }

    public static boolean drainPerSecond(Entity caster, int cePerSecond) {
        return spend(caster, Math.max(0, cePerSecond) / 20.0D);
    }

    /** TechniqueDecide-compatible cost shown by the original HUD for an addon activation. */
    public static double effectiveActivationCost(Entity caster, double rawAmount) {
        if (rawAmount <= EPSILON || caster instanceof Player player && player.isCreative()) {
            return 0.0D;
        }
        if (!(caster instanceof LivingEntity living)) {
            return Math.max(0.0D, rawAmount);
        }
        boolean sukuna = living.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get());
        MobEffectInstance sixEyes = living.getEffect(JujutsucraftModMobEffects.SIX_EYES.get());
        boolean loudspeakerFree = hasUnusedLoudspeaker(living)
                || selectedActivationWasLoudspeakerFree(caster, rawAmount);
        return effectiveActivationCost(rawAmount, sukuna,
                sixEyes == null ? -1 : sixEyes.getAmplifier(), loudspeakerFree);
    }

    static double effectiveActivationCost(double rawAmount, boolean sukuna,
                                          int sixEyesAmplifier, boolean loudspeakerFree) {
        double cost = Math.max(0.0D, rawAmount);
        if (sukuna) {
            cost = Math.round(cost * 0.5D);
        }
        if (sixEyesAmplifier >= 0) {
            cost = Math.round(cost * Math.pow(0.1D, sixEyesAmplifier + 1));
        }
        return loudspeakerFree ? 0.0D : cost;
    }

    static double effectiveContinuousCost(double rawAmount, boolean sukuna,
                                          int sixEyesAmplifier) {
        double cost = Math.max(0.0D, rawAmount);
        if (sukuna) {
            cost *= 0.5D;
        }
        if (sixEyesAmplifier >= 0) {
            cost *= 0.1D / (sixEyesAmplifier + 1.0D);
        }
        return cost;
    }

    public static boolean onCooldown(Entity caster, TenShadowsMove move) {
        return cooldownBlocked(caster, move, false);
    }

    private static boolean cooldownBlocked(Entity caster, TenShadowsMove move,
                                           boolean originalCastAlreadyValidated) {
        return cooldownBlocks(remaining(caster, move), originalCooldownRemaining(caster),
                originalCastAlreadyValidated);
    }

    static boolean cooldownBlocks(long variantRemaining, int originalRemaining,
                                  boolean originalCastAlreadyValidated) {
        return variantRemaining > 0L || !originalCastAlreadyValidated && originalRemaining > 0;
    }

    /** Blocks the original summon on the same wheel slot while an addon variant is cooling down. */
    public static boolean selectedBaseSlotOnCooldown(Player player) {
        if (player == null) {
            return false;
        }
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null) {
            return false;
        }
        double active = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        int selectId = (int)Math.round(vars.PlayerSelectCurseTechnique);
        return Math.round(active) == 6L && remainingForSelect(player, selectId) > 0L;
    }

    public static long remaining(Entity caster, TenShadowsMove move) {
        if (caster == null || move == null) {
            return 0L;
        }
        long remaining = rawRemaining(caster, move);
        if (move.selectId() >= 0) {
            for (TenShadowsMove sibling : TenShadowsMove.values()) {
                if (move.sharesBaseSlot(sibling)) {
                    remaining = Math.max(remaining, rawRemaining(caster, sibling));
                }
            }
        }
        return remaining;
    }

    public static long remainingForSelect(Entity caster, int selectId) {
        long remaining = 0L;
        for (TenShadowsMove move : TenShadowsMove.values()) {
            if (move.appliesToSelect(selectId)) {
                remaining = Math.max(remaining, rawRemaining(caster, move));
            }
        }
        return remaining;
    }

    public static int maximumForSelect(Entity caster, int selectId) {
        if (caster == null || selectId < 0 || remainingForSelect(caster, selectId) <= 0L) {
            return 0;
        }
        return Math.max(0, caster.getPersistentData().getInt(slotMaximumKey(selectId)));
    }

    public static void startCooldown(Entity caster, TenShadowsMove move) {
        startCooldown(caster, move, TenShadowsRules.cooldown(caster, move));
    }

    public static void startCooldown(Entity caster, TenShadowsMove move, int ticks) {
        if (caster != null && move != null) {
            int duration = Math.max(0, ticks);
            caster.getPersistentData().putLong(move.cooldownKey(), caster.level().getGameTime() + duration);
            for (int selectId = 0; selectId <= 21; selectId++) {
                if (move.appliesToSelect(selectId)) {
                    caster.getPersistentData().putInt(slotMaximumKey(selectId), duration);
                }
            }
            startOriginalCooldown(caster, duration);
            if (caster instanceof ServerPlayer player) {
                TenShadowsEvents.syncNow(player);
            }
        }
    }

    /** Restores an activation that failed before its summon/controller became active. */
    public static void rollbackStart(Entity caster, TenShadowsMove move) {
        if (caster == null || move == null) {
            return;
        }
        double paidCe = caster.getPersistentData().getDouble(KEY_ACTIVATION_PAYMENT);
        caster.getPersistentData().remove(KEY_ACTIVATION_PAYMENT);
        if (paidCe > EPSILON && caster instanceof Player player && !player.isCreative()) {
            JujutsucraftModVariables.PlayerVariables vars = player
                    .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            if (vars != null) {
                vars.PlayerCursePower = Math.min(vars.PlayerCursePowerMAX,
                        vars.PlayerCursePower + paidCe);
                vars.syncPlayerVariables(player);
            }
        }
        caster.getPersistentData().remove(move.cooldownKey());
        for (int selectId = 0; selectId <= 21; selectId++) {
            if (move.appliesToSelect(selectId)) {
                caster.getPersistentData().remove(slotMaximumKey(selectId));
            }
        }
        rollbackOriginalCooldown(caster);
        if (caster instanceof ServerPlayer player) {
            TenShadowsEvents.syncNow(player);
        }
    }

    public static boolean isTamed(Entity caster, TenShadowsMove move) {
        if (caster == null || move == null) {
            return false;
        }
        if (!(caster instanceof ServerPlayer player)) {
            return isNpcTechniqueTamed(caster.getPersistentData(), move);
        }
        if (move.advancement() == null) {
            return true;
        }
        Advancement advancement = player.server.getAdvancements().getAdvancement(new ResourceLocation(move.advancement()));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    public static boolean hasAdvancement(Entity caster, String id) {
        if (!(caster instanceof ServerPlayer player)) {
            return true;
        }
        Advancement advancement = player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static void notifyFailure(Entity caster, String text) {
        TenShadowsMessages.error(caster, text);
    }

    /** Removes only the short fresh base cooldown created by an intercepted Ten Shadows cast. */
    public static void rollbackOriginalCastCooldown(Entity caster) {
        if (!(caster instanceof LivingEntity living)) {
            return;
        }
        MobEffect effect = JujutsucraftModMobEffects.COOLDOWN_TIME.get();
        MobEffectInstance active = living.getEffect(effect);
        if (active != null && active.getAmplifier() == 0 && active.getDuration() <= 21) {
            living.removeEffect(effect);
        }
    }

    static boolean isNpcTechniqueTamed(CompoundTag data, TenShadowsMove move) {
        if (data == null || move == null) {
            return false;
        }
        int slot = switch (move) {
            case SHADOW_HOUNDS -> 2; // The variant is specifically Divine Dog Black.
            case REVEAL -> 0;
            case FALL_COVER -> -1;
            case ELEPHANT_CATCH, ELEPHANT_STOMP, PIERCING_WATER -> 7;
            case RABBIT_SURF -> 8;
            case OROCHI_GRAB -> 5;
            case TOAD_TRAP -> 6;
            case OX_CHARGE, OX_RIDE -> 10;
        };
        if (slot > 0) {
            return data.getDouble("TenShadowsTechnique" + slot) > 0.0D;
        }
        if (slot == -1) {
            return data.getDouble("TenShadowsTechnique4") > 0.0D
                    || data.getDouble("TenShadowsTechnique8") > 0.0D;
        }
        return data.getDouble("TenShadowsTechnique1") > 0.0D
                || data.getDouble("TenShadowsTechnique2") > 0.0D
                || data.getDouble("TenShadowsTechnique3") > 0.0D;
    }

    private static long rawRemaining(Entity caster, TenShadowsMove move) {
        return Math.max(0L, caster.getPersistentData().getLong(move.cooldownKey()) - caster.level().getGameTime());
    }

    private static boolean spendActivation(Entity caster, double rawAmount) {
        if (caster == null) {
            return true;
        }
        CompoundTag data = caster.getPersistentData();
        data.remove(KEY_ACTIVATION_PAYMENT);
        if (rawAmount <= EPSILON) {
            data.remove(KEY_REPLACEMENT_CAST_FREE);
            return true;
        }
        if (!(caster instanceof Player player)) {
            recordNpcRawSpend(caster, rawAmount);
            return true;
        }
        if (player.isCreative()) {
            return true;
        }
        boolean freeReplacement = data.getBoolean(KEY_REPLACEMENT_CAST_FREE);
        data.remove(KEY_REPLACEMENT_CAST_FREE);
        double effective = freeReplacement ? 0.0D : effectiveActivationCost(caster, rawAmount);
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null || vars.PlayerCursePower + EPSILON < effective) {
            return false;
        }
        vars.PlayerCursePower = Math.max(0.0D, vars.PlayerCursePower - effective);
        data.putDouble(KEY_ACTIVATION_PAYMENT, effective);
        vars.syncPlayerVariables(player);
        return true;
    }

    private static double effectiveContinuousCost(Entity caster, double rawAmount) {
        if (!(caster instanceof LivingEntity living)) {
            return Math.max(0.0D, rawAmount);
        }
        MobEffectInstance sixEyes = living.getEffect(JujutsucraftModMobEffects.SIX_EYES.get());
        return effectiveContinuousCost(rawAmount,
                living.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get()),
                sixEyes == null ? -1 : sixEyes.getAmplifier());
    }

    private static boolean hasUnusedLoudspeaker(LivingEntity living) {
        return living.getMainHandItem().is(JujutsucraftModItems.LOUDSPEAKER.get())
                && !living.getMainHandItem().getOrCreateTag().getBoolean("Used");
    }

    private static boolean selectedActivationWasLoudspeakerFree(Entity caster, double rawAmount) {
        if (!(caster instanceof Player player)
                || !player.getMainHandItem().is(JujutsucraftModItems.LOUDSPEAKER.get())) {
            return false;
        }
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        return vars != null && Math.abs(vars.PlayerSelectCurseTechniqueCostOrgin - rawAmount) <= EPSILON
                && vars.PlayerSelectCurseTechniqueCost <= EPSILON;
    }

    private static void notifyChannelEmpty(Entity caster) {
        CompoundTag data = caster.getPersistentData();
        long now = caster.level().getGameTime();
        if (!data.contains(KEY_CHANNEL_EMPTY_MESSAGE_TICK)
                || now - data.getLong(KEY_CHANNEL_EMPTY_MESSAGE_TICK) >= EMPTY_MESSAGE_INTERVAL) {
            data.putLong(KEY_CHANNEL_EMPTY_MESSAGE_TICK, now);
            notifyFailure(caster, "Not enough cursed energy");
        }
    }

    private static void recordNpcRawSpend(Entity caster, double rawAmount) {
        CompoundTag data = caster.getPersistentData();
        data.putDouble(KEY_NPC_RAW_CE_SPENT,
                data.getDouble(KEY_NPC_RAW_CE_SPENT) + Math.max(0.0D, rawAmount));
    }

    private static int originalCooldownRemaining(Entity caster) {
        if (!(caster instanceof LivingEntity living)) {
            return 0;
        }
        MobEffect effect = JujutsucraftModMobEffects.COOLDOWN_TIME.get();
        MobEffectInstance active = living.getEffect(effect);
        return active == null ? 0 : Math.max(0, active.getDuration());
    }

    /** Uses JujutsuCraft's real technique cooldown so its HUD, input gate and wheel stay authoritative. */
    private static void startOriginalCooldown(Entity caster, int ticks) {
        if (!(caster instanceof LivingEntity living) || living.level().isClientSide || ticks <= 0) {
            return;
        }
        MobEffect effect = JujutsucraftModMobEffects.COOLDOWN_TIME.get();
        MobEffectInstance active = living.getEffect(effect);
        if (active == null || active.getDuration() < ticks) {
            living.addEffect(new MobEffectInstance(effect, ticks, 0, false, false));
        }
        caster.getPersistentData().putLong(KEY_BASE_COOLDOWN_UNTIL,
                caster.level().getGameTime() + ticks);
    }

    private static void rollbackOriginalCooldown(Entity caster) {
        if (!(caster instanceof LivingEntity living)) {
            return;
        }
        CompoundTag data = caster.getPersistentData();
        long expectedUntil = data.getLong(KEY_BASE_COOLDOWN_UNTIL);
        data.remove(KEY_BASE_COOLDOWN_UNTIL);
        if (expectedUntil <= 0L) {
            return;
        }
        MobEffect effect = JujutsucraftModMobEffects.COOLDOWN_TIME.get();
        MobEffectInstance active = living.getEffect(effect);
        long expectedRemaining = Math.max(0L, expectedUntil - caster.level().getGameTime());
        if (active != null && active.getDuration() <= expectedRemaining + 1L) {
            living.removeEffect(effect);
        }
    }

    private static String slotMaximumKey(int selectId) {
        return "jjkbrp_ts_cd_slot_max_" + selectId;
    }
}
