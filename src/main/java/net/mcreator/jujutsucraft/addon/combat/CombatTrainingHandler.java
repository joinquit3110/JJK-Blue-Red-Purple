package net.mcreator.jujutsucraft.addon.combat;

import java.util.ArrayList;
import java.util.List;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import static net.mcreator.jujutsucraft.addon.combat.ComboConstants.*;

/**
 * Handles combat XP accumulation and training point conversion.
 * Combat XP is earned through the combo system and converts into
 * training points that can be spent on physical combat upgrades.
 *
 * <p>XP is stored in PersistentData so it persists across sessions.
 * Training points integrate with the OG mod's PlayerLevel system
 * via the capability variables.</p>
 *
 * <p>The action-based {@link #grantXp(Entity, XpBalance.Action, String)} overload reads an
 * {@link XpBalance.XpConfig} from gamerules (rate %, conversion threshold, light-hit %, defense XP
 * values) with {@link ComboConstants} fallbacks, applies the {@link AntiFarmTracker} cooldown
 * per {@code (sourceId, action)} pair, scales by the {@code XP_Rate_Multiplier}, and converts XP to
 * training points using the configurable threshold.</p>
 */
public final class CombatTrainingHandler {

    private CombatTrainingHandler() {}

    /**
     * PersistentData key for the per-(source, action) last-grant tick map used by the
     * Anti_Farm_Cooldown. Stored as a {@link CompoundTag} of {@code trackerKey -> lastGrantTick};
     * expired entries are pruned on each successful grant to bound the NBT size.
     */
    private static final String KEY_XP_LASTGRANT = "jjkbrp_xp_lastgrant";

    /** Source id sentinel that bypasses the Anti_Farm_Cooldown (self / environmental grants). */
    private static final String SOURCE_SELF = "self";

    /**
     * Grants combat XP for a classified {@link XpBalance.Action} originating from {@code sourceId}.
     *
     * <p>Sequence (server side only): gamerule gating -> read {@link XpBalance.XpConfig} from
     * gamerules -> Anti_Farm_Cooldown check -> {@code XP_Rate_Multiplier} scaling -> add
     * XP and convert to training points using the configurable threshold -> record last-tick
     * (pruning expired entries) -> notify + sync.</p>
     *
     * <p>A {@code null}/blank {@code sourceId} (e.g. environmental damage) is treated as
     * {@value #SOURCE_SELF}, which bypasses the Anti_Farm_Cooldown and never blocks the grant.</p>
     *
     * @param entity   the entity earning XP
     * @param action   the XP action classification
     * @param sourceId the source identifier (target UUID for attacks, attacker UUID for defense);
     *                 {@code null}/blank or {@value #SOURCE_SELF} bypasses anti-farm
     */
    public static void grantXp(Entity entity, XpBalance.Action action, String sourceId) {
        if (entity == null || action == null || entity.level().isClientSide()) return;
        if (!(entity instanceof LivingEntity)) return;
        // progression disabled -> do not change XP.
        if (!AddonGameRules.addonEnabled(entity)) return;
        if (!AddonGameRules.enabled(entity, AddonGameRules.COMBAT_TRAINING_ENABLED)) return;

        XpBalance.XpConfig cfg = readConfig(entity);

        String src = (sourceId == null || sourceId.isEmpty()) ? SOURCE_SELF : sourceId;
        boolean bypassAntiFarm = SOURCE_SELF.equals(src);

        CompoundTag data = entity.getPersistentData();
        long now = entity.level().getGameTime();
        int cooldown = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_ANTI_FARM_COOLDOWN_TICKS, ANTI_FARM_COOLDOWN_TICKS);

        // Anti_Farm_Cooldown blocks repeated grants from the same source.
        if (!bypassAntiFarm) {
            String key = AntiFarmTracker.trackerKey(src, action);
            CompoundTag lastMap = data.getCompound(KEY_XP_LASTGRANT);
            long lastTick = lastMap.contains(key) ? lastMap.getLong(key) : -1L;
            if (!AntiFarmTracker.shouldGrant(lastTick, now, cooldown)) {
                return;
            }
        }

        // scale base-XP by the configurable XP_Rate_Multiplier.
        double amount = XpBalance.effectiveXp(XpBalance.baseXp(action, cfg), cfg.xpRateMultiplier());

        addXpAndConvert(entity, data, amount, cfg);

        // Record last-tick and prune expired entries to keep the map compact.
        if (!bypassAntiFarm) {
            recordLastGrant(data, AntiFarmTracker.trackerKey(src, action), now, cooldown);
        }

        if (entity instanceof ServerPlayer player) {
            ModNetworking.sendMartialSync(player);
        }
    }

    /**
     * Grants a raw amount of combat XP. Legacy overload kept for existing callers; delegates to the
     * shared pipeline with {@value #SOURCE_SELF} semantics (Anti_Farm_Cooldown bypassed) and the
     * configurable conversion threshold.
     */
    public static void grantXp(Entity entity, double amount) {
        if (entity == null || entity.level().isClientSide()) return;
        if (!(entity instanceof LivingEntity)) return;
        if (!AddonGameRules.addonEnabled(entity)) return;
        if (!AddonGameRules.enabled(entity, AddonGameRules.COMBAT_TRAINING_ENABLED)) return;

        XpBalance.XpConfig cfg = readConfig(entity);
        addXpAndConvert(entity, entity.getPersistentData(), amount, cfg);

        if (entity instanceof ServerPlayer player) {
            ModNetworking.sendMartialSync(player);
        }
    }

    /**
     * Builds the {@link XpBalance.XpConfig} for the entity by reading gamerule values, falling back
     * to {@link ComboConstants} defaults when a gamerule is unavailable.
     */
    private static XpBalance.XpConfig readConfig(Entity entity) {
        double lightHit = XP_PER_LIGHT_HIT
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_XP_LIGHT_HIT_PERCENT, 100);
        double justGuard = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_DEFENSE_XP_JUST_GUARD, (int) XP_PER_JUST_GUARD);
        double parry = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_DEFENSE_XP_PARRY, (int) XP_PER_PARRY);
        double perfectDodge = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_DEFENSE_XP_PERFECT_DODGE, (int) XP_PER_PERFECT_DODGE);

        // conversion threshold from gamerule; positiveInt guards against <= 0 (divide-by-zero).
        double conversionThreshold = AddonGameRules.positiveInt(entity, AddonGameRules.MARTIAL_XP_CONVERSION_THRESHOLD, (int) XP_PER_TRAINING_POINT);
        // rate multiplier as a fraction (100 percent == 1.0x).
        double xpRateMultiplier = AddonGameRules.percent(entity, AddonGameRules.MARTIAL_XP_RATE_PERCENT, XP_RATE_MULTIPLIER_PERCENT);

        return new XpBalance.XpConfig(
                lightHit,
                justGuard,
                parry,
                perfectDodge,
                XP_PER_HEAVY_FINISHER,
                XP_PER_GRAB,
                XP_PER_BEATDOWN_HIT,
                XP_PER_BEATDOWN_FINISHER,
                // Full-chain / beatdown bonuses have no dedicated gamerule yet; use design defaults.
                10.0,
                15.0,
                conversionThreshold,
                xpRateMultiplier);
    }

    /**
     * Adds {@code amount} XP and converts to training points using the configurable threshold.
     * Guards a non-positive threshold by falling back to the default to avoid divide-by-zero.
     */
    private static void addXpAndConvert(Entity entity, CompoundTag data, double amount, XpBalance.XpConfig cfg) {
        double threshold = cfg.conversionThreshold();
        if (threshold <= 0) {
            threshold = XP_PER_TRAINING_POINT;
        }

        double currentXp = data.getDouble(KEY_COMBAT_XP) + amount;
        int currentPoints = data.getInt(KEY_TRAINING_POINTS);

        while (currentXp >= threshold) {
            currentXp -= threshold;
            currentPoints++;

            if (entity instanceof ServerPlayer player) {
                player.displayClientMessage(
                        Component.literal("\u00a76\u2b50 \u00a7eTraining Point earned! \u00a77(" + currentPoints + " total)"),
                        true
                );
            }
        }

        data.putDouble(KEY_COMBAT_XP, currentXp);
        data.putInt(KEY_TRAINING_POINTS, currentPoints);
    }

    /**
     * Writes the last-grant tick for {@code key} into {@link #KEY_XP_LASTGRANT}, pruning entries
     * whose Anti_Farm_Cooldown has already fully elapsed so the persisted map stays bounded.
     */
    private static void recordLastGrant(CompoundTag data, String key, long now, int cooldown) {
        CompoundTag map = data.getCompound(KEY_XP_LASTGRANT);

        List<String> expired = new ArrayList<>();
        for (String existing : map.getAllKeys()) {
            if (existing.equals(key)) continue;
            long last = map.getLong(existing);
            if (now - last >= cooldown) {
                expired.add(existing);
            }
        }
        for (String stale : expired) {
            map.remove(stale);
        }

        map.putLong(key, now);
        data.put(KEY_XP_LASTGRANT, map);
    }

    /**
     * Returns the current combat XP for the entity.
     */
    public static double getCombatXp(Entity entity) {
        if (entity == null) return 0;
        return entity.getPersistentData().getDouble(KEY_COMBAT_XP);
    }

    /**
     * Returns the current training points for the entity.
     */
    public static int getTrainingPoints(Entity entity) {
        if (entity == null) return 0;
        return entity.getPersistentData().getInt(KEY_TRAINING_POINTS);
    }

    /**
     * Returns the best combo chain length recorded for the entity.
     */
    public static int getBestComboChain(Entity entity) {
        if (entity == null) return 0;
        return entity.getPersistentData().getInt(KEY_COMBO_BEST);
    }

    /** Copies permanent martial training data when Minecraft creates a replacement player entity. */
    public static void copyTrainingData(Entity from, Entity to) {
        if (from == null || to == null || to.level().isClientSide()) return;
        CompoundTag source = from.getPersistentData();
        CompoundTag target = to.getPersistentData();

        copyDouble(source, target, KEY_COMBAT_XP);
        copyInt(source, target, KEY_TRAINING_POINTS);
        copyInt(source, target, KEY_COMBO_BEST);
        for (MartialSkills.Skill skill : MartialSkills.Skill.values()) {
            copyInt(source, target, skill.nbtKey());
        }
        copyInt(source, target, KEY_SKILL_PREFIX + MartialSkills.DODGE_ESCAPE_SKILL_ID);
        copyBool(source, target, MartialSkills.KEY_MIGRATED_FOOTWORK);
        copyBool(source, target, MartialSkills.KEY_MIGRATED_SLIP);

        if (to instanceof ServerPlayer player) {
            ModNetworking.sendMartialSync(player);
        }
    }

    private static void copyDouble(CompoundTag source, CompoundTag target, String key) {
        if (source.contains(key)) {
            target.putDouble(key, source.getDouble(key));
        }
    }

    private static void copyInt(CompoundTag source, CompoundTag target, String key) {
        if (source.contains(key)) {
            target.putInt(key, source.getInt(key));
        }
    }

    private static void copyBool(CompoundTag source, CompoundTag target, String key) {
        if (source.contains(key)) {
            target.putBoolean(key, source.getBoolean(key));
        }
    }
}
