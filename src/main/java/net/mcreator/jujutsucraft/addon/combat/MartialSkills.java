package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import static net.mcreator.jujutsucraft.addon.combat.ComboConstants.*;

/**
 * Martial-arts training skill tree. Training points earned through combat XP
 * (see {@link CombatTrainingHandler}) are spent here on nine upgrade branches:
 *
 * <ul>
 *   <li><b>Combo Mastery</b> - extends the combo decay window per level.</li>
 *   <li><b>Guard Refinement</b> - extends the OG just-guard window, unlocks
 *       Parry at Lv.3, increases Auto_Counter hits, and shortens guard cooldown.</li>
 *   <li><b>Grappler</b> - unlocks the grab action (sneak+attack at 8-hit combo) and
 *       extends grab hold duration per level.</li>
 *   <li><b>Beatdown</b> - unlocks chained punches while holding a grab and
 *       extends both the manual chain and the beatdown-lock flurry length.</li>
 *   <li><b>Flow Control</b> - restores 0.5% max cursed energy per combo hit per
 *       level, shortens combo recovery, and trims combat cooldown after finishers.</li>
 *   <li><b>Cursed Body</b> - reduces all incoming damage taken per level.</li>
 *   <li><b>Reflex</b> - shortens Dodge_Cooldown and lengthens dodge I_Frames.</li>
 *   <li><b>Conditioning</b> - trims dodge cooldown further after Reflex.</li>
 *   <li><b>Dodge Distance</b> ({@code dodge_distance}) - widens the per-dodge
 *       travel distance (clamped to the server cap). Replaces the removed
 *       Footwork branch; the eight dodge directions are unlocked by default
 *       for everyone (owned by {@code martial-combat-feel}, outside this tree).</li>
 * </ul>
 *
 * <p>Every branch shares the {@code currentLevel + 1} cost mechanic, so each
 * branch costs 1+2+3+4+5 = 15 training points to fully max, keeping the tree
 * symmetric. Levels are stored in PersistentData as {@code jjkbrp_skill_<id>}
 * so they persist alongside the OG mod's NBT-driven combat state and travel
 * through clone via the {@code Skill.values()} loop in
 * {@code copyTrainingData}.</p>
 */
public final class MartialSkills {

    private MartialSkills() {}

    /** Maximum level for every skill branch. */
    public static final int MAX_LEVEL = 5;

    /**
     * Guard_Branch level at which the timing-based Parry capability unlocks.
     * Below this level a well-timed guard only resolves as a Perfect_Block
     * (damage negation) without Auto_Counter / Projectile_Deflect.
     */
    public static final int PARRY_UNLOCK_LEVEL = 3;

    /** Hard cap on Auto_Counter Light_Chain hits granted by Guard_Branch. */
    public static final int AUTO_COUNTER_MAX_HITS = 5;

    /** Hard cap on usable dodge directions (full Omnidirectional_Dodge). */
    public static final int MAX_DODGE_DIRECTIONS = 8;

    /**
     * Legacy skill id for the removed directional-dodge branch. The stored level is retained only
     * so {@link #dodgeDirLevel(Entity)} and {@link #migrateFootwork(Player)} can refund old saves.
     */
    public static final String DODGE_DIRECTION_SKILL_ID = "directional_dodge";

    /**
     * One-time PersistentData flag marking that the Footwork removal migration has run for an
     * entity, so {@link #migrateFootwork(Player)} refunds the invested Training_Point exactly once.
     */
    public static final String KEY_MIGRATED_FOOTWORK = "jjkbrp_migrated_footwork";

    /** Removed Slip branch id, retained only for one-time refund migration. */
    public static final String DODGE_ESCAPE_SKILL_ID = "dodge_escape";

    /** One-time migration flag for refunding points invested into the removed Slip branch. */
    public static final String KEY_MIGRATED_SLIP = "jjkbrp_migrated_slip";

    /** The martial training branches. */
    public enum Skill {
        COMBO_MASTERY("combo_mastery", "Combo Mastery", "Lengthens the combo window by 4 ticks per level."),
        GUARD_REFINEMENT("guard_refinement", "Guard Refinement", "Sharpens perfect guard timing, unlocks parry at Lv.3, and trims guard cooldown."),
        GRAPPLER("grappler", "Grappler", "Lv.1 unlocks grab routes at x8+ combo; each level extends grab hold time."),
        BEATDOWN("beatdown", "Beatdown", "Unlocks grab punch chains, longer flurries, stronger clash mash, and harder clash finishers."),
        FLOW_CONTROL("flow_control", "Flow Control", "Restores 0.5% max CE per combo hit per level, shortens recovery, and trims finisher cooldown."),
        CURSED_BODY("cursed_body", "Cursed Body", "Reduces all incoming damage by 4% per level."),
        DODGE_REFLEX("dodge_reflex", "Reflex", "Shortens dodge cooldown by 2 ticks and adds 1 dodge I-frame per level."),
        DODGE_CONDITIONING("dodge_conditioning", "Conditioning", "Cuts another 2 ticks from dodge cooldown per level after Reflex."),
        DODGE_DISTANCE("dodge_distance", "Dodge Distance", "Extends dodge travel by 0.1 block per level, clamped by the server cap.");

        private final String id;
        private final String displayName;
        private final String description;

        Skill(String id, String displayName, String description) {
            this.id = id;
            this.displayName = displayName;
            this.description = description;
        }

        public String id() { return id; }
        public String displayName() { return displayName; }
        public String description() { return description; }
        public String nbtKey() { return KEY_SKILL_PREFIX + id; }

        public static Skill byId(String id) {
            for (Skill s : values()) {
                if (s.id.equalsIgnoreCase(id)) return s;
            }
            return null;
        }
    }


    //  LEVEL ACCESS & SPENDING


    /** Returns the current level of the given skill for the entity. */
    public static int getLevel(Entity entity, Skill skill) {
        if (entity == null) return 0;
        return Math.max(0, Math.min(MAX_LEVEL, entity.getPersistentData().getInt(skill.nbtKey())));
    }

    /** Training point cost for raising the skill from {@code currentLevel} to the next level. */
    public static int costForNextLevel(int currentLevel) {
        return currentLevel + 1;
    }

    /**
     * Attempts to spend training points to raise the given skill by one level.
     * Returns true on success; sends feedback messages to players.
     */
    public static boolean spendPoint(Player player, Skill skill) {
        if (player == null || skill == null || player.level().isClientSide()) return false;
        CompoundTag data = player.getPersistentData();

        int level = getLevel(player, skill);
        if (level >= MAX_LEVEL) {
            player.displayClientMessage(Component.literal("\u00a7c" + skill.displayName() + " is already at max level."), false);
            return false;
        }

        int cost = costForNextLevel(level);
        int points = data.getInt(KEY_TRAINING_POINTS);
        if (points < cost) {
            player.displayClientMessage(Component.literal(
                    "\u00a7cNot enough training points for " + skill.displayName()
                            + " \u00a77(need " + cost + ", have " + points + ")"), false);
            return false;
        }

        data.putInt(KEY_TRAINING_POINTS, points - cost);
        data.putInt(skill.nbtKey(), level + 1);
        player.displayClientMessage(Component.literal(
                "\u00a7a\u2b06 \u00a7e" + skill.displayName() + " \u00a7areached level \u00a76" + (level + 1)
                        + " \u00a77(-" + cost + " TP, " + (points - cost) + " left)"), false);
        // Notify the quest bridge of the successful skill-up (server-side player only). Guarded so
        // non-player callers are unaffected; the bridge itself re-checks the quest-system gamerule.
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            net.mcreator.jujutsucraft.addon.quest.QuestEventBridge.onSkillLeveledUp(serverPlayer, skill.id());
        }
        return true;
    }

    /** Returns the total training points already invested in all martial branches. */
    public static int investedPoints(Entity entity) {
        int total = 0;
        for (Skill skill : Skill.values()) {
            int level = getLevel(entity, skill);
            for (int i = 0; i < level; i++) {
                total += costForNextLevel(i);
            }
        }
        return total;
    }

    /** Refunds every martial branch back to level 0 and restores invested points. */
    public static int reset(Player player) {
        if (player == null || player.level().isClientSide()) return 0;
        CompoundTag data = player.getPersistentData();
        int refund = investedPoints(player);
        for (Skill skill : Skill.values()) {
            data.putInt(skill.nbtKey(), 0);
        }
        if (refund > 0) {
            data.putInt(KEY_TRAINING_POINTS, data.getInt(KEY_TRAINING_POINTS) + refund);
            player.displayClientMessage(Component.literal("\u00a7aMartial Training reset. Refunded " + refund + " training points."), false);
        }
        return refund;
    }

    /**
     * One-time migration for the removed Footwork ({@code directional_dodge}) branch.
     *
     * <p>The eight dodge directions are now unlocked by default for every Player (owned by
     * {@code martial-combat-feel}, outside the skill tree), so the Footwork branch no longer
     * exists. Players who previously invested Training_Point into Footwork are refunded exactly
     * the amount they spent ({@code sum_{i=0}^{level-1}(i+1)}), the stale skill level is cleared,
     * and a {@link #KEY_MIGRATED_FOOTWORK} flag is set so the refund never happens twice.</p>
     *
     * <p>Intended to be called once per player on world load / login (see
     * {@code ComboTickHandler.onPlayerLoggedIn}). Server-side only and idempotent.</p>
     *
     * @return the number of Training_Point refunded (0 if the migration already ran or there was
     *     nothing invested in Footwork)
     */
    public static int migrateFootwork(Player player) {
        if (player == null || player.level().isClientSide()) return 0;
        CompoundTag data = player.getPersistentData();
        if (data.getBoolean(KEY_MIGRATED_FOOTWORK)) return 0;

        String footworkKey = KEY_SKILL_PREFIX + DODGE_DIRECTION_SKILL_ID;
        int footworkLevel = clampLevel(data.getInt(footworkKey));
        int refund = 0;
        for (int i = 0; i < footworkLevel; i++) {
            refund += costForNextLevel(i);
        }

        // Clear the orphaned Footwork level and mark the migration done up-front (idempotent).
        data.remove(footworkKey);
        data.putBoolean(KEY_MIGRATED_FOOTWORK, true);

        if (refund > 0) {
            data.putInt(KEY_TRAINING_POINTS, data.getInt(KEY_TRAINING_POINTS) + refund);
            player.displayClientMessage(Component.literal(
                    "\u00a7eFootwork has been retired \u00a77(directions are now unlocked for everyone). "
                            + "\u00a7aRefunded " + refund + " training points."), false);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                net.mcreator.jujutsucraft.addon.ModNetworking.sendMartialSync(serverPlayer);
            }
        }
        return refund;
    }

    /**
     * One-time migration for the removed Slip ({@code dodge_escape}) branch.
     *
     * <p>Dodge escape still exists as a combat rule, but it is no longer a trainable martial branch.
     * Any points previously invested into Slip are refunded, the stale level key is removed, and a flag
     * prevents duplicate refunds.</p>
     */
    public static int migrateRemovedSlip(Player player) {
        if (player == null || player.level().isClientSide()) return 0;
        CompoundTag data = player.getPersistentData();
        if (data.getBoolean(KEY_MIGRATED_SLIP)) return 0;

        String slipKey = KEY_SKILL_PREFIX + DODGE_ESCAPE_SKILL_ID;
        int slipLevel = clampLevel(data.getInt(slipKey));
        int refund = 0;
        for (int i = 0; i < slipLevel; i++) {
            refund += costForNextLevel(i);
        }

        data.remove(slipKey);
        data.putBoolean(KEY_MIGRATED_SLIP, true);

        if (refund > 0) {
            data.putInt(KEY_TRAINING_POINTS, data.getInt(KEY_TRAINING_POINTS) + refund);
            player.displayClientMessage(Component.literal(
                    "\u00a7eSlip has been retired from Martial Training. \u00a7aRefunded "
                            + refund + " training points."), false);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                net.mcreator.jujutsucraft.addon.ModNetworking.sendMartialSync(serverPlayer);
            }
        }
        return refund;
    }


    //  EFFECT GETTERS - consumed by ComboHandler / mixins / events


    /** Combo decay window in ticks, extended by Combo Mastery. */
    public static int comboWindowTicks(Entity entity) {
        int base = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_COMBO_DECAY_WINDOW_TICKS, COMBO_DECAY_WINDOW_TICKS);
        return base + 4 * getLevel(entity, Skill.COMBO_MASTERY);
    }

    /** Whether the grab is unlocked (Grappler level 1+). */
    public static boolean grabUnlocked(Entity entity) {
        return getLevel(entity, Skill.GRAPPLER) >= 1;
    }

    /** Maximum grab hold duration in ticks, extended by Grappler. */
    public static int grabHoldMaxTicks(Entity entity) {
        int base = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_GRAB_HOLD_MAX_TICKS, GRAB_HOLD_MAX_TICKS);
        int perLevel = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_GRAPPLER_HOLD_BONUS_TICKS, 20);
        return base + perLevel * getLevel(entity, Skill.GRAPPLER);
    }

    /** Whether chained punches during a grab are unlocked (Beatdown level 1+). */
    public static boolean beatdownChainUnlocked(Entity entity) {
        return getLevel(entity, Skill.BEATDOWN) >= 1;
    }

    /** Maximum manual beatdown punches per grab. */
    public static int manualBeatdownMaxHits(Entity entity) {
        int base = AddonGameRules.positiveInt(entity, AddonGameRules.MARTIAL_BEATDOWN_MANUAL_BASE_HITS, BEATDOWN_BASE_MANUAL_HITS);
        int perLevel = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_BEATDOWN_MANUAL_HITS_PER_LEVEL, BEATDOWN_HITS_PER_LEVEL);
        return Math.min(COMBO_HIT_MAX, base + perLevel * getLevel(entity, Skill.BEATDOWN));
    }

    /** Auto flurry hits in the 16-hit beatdown lock. */
    public static int staggerBeatdownHits(Entity entity) {
        int base = AddonGameRules.positiveInt(entity, AddonGameRules.MARTIAL_BEATDOWN_AUTO_BASE_HITS, STAGGER_BEATDOWN_BASE_HITS);
        int perLevel = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_BEATDOWN_AUTO_HITS_PER_LEVEL, STAGGER_HITS_PER_LEVEL);
        return Math.min(COMBO_HIT_MAX, base + perLevel * getLevel(entity, Skill.BEATDOWN));
    }

    /** Per-hit Beatdown damage ratio compared to a normal physical punch. */
    public static double beatdownPunchDamageRatio(Entity entity) {
        int level = getLevel(entity, Skill.BEATDOWN);
        if (level <= 1) return BEATDOWN_MAX_HIT_RATIO;
        double t = Math.min(1.0, (double)(level - 1) / Math.max(1, MAX_LEVEL - 1));
        return BEATDOWN_MAX_HIT_RATIO + (BEATDOWN_MIN_HIT_RATIO - BEATDOWN_MAX_HIT_RATIO) * t;
    }

    /** Extra just-guard window ticks from Guard Refinement. */
    public static int justGuardBonusTicks(Entity entity) {
        return 2 * getLevel(entity, Skill.GUARD_REFINEMENT);
    }


    //  Guard_Branch (combat-feel) - timing window / auto-counter / parry


    //  combat-feel only READS the levels through these accessors.


    /** Clamps a raw skill level into the valid {@code [0, MAX_LEVEL]} range. */
    private static int clampLevel(int level) {
        if (level < 0) return 0;
        return Math.min(MAX_LEVEL, level);
    }

    /**
     * Perfect_Block_Window width in ticks for a given Guard_Branch level.
     * Monotonic non-decreasing in {@code level}: a higher level never yields a
     * shorter window than a lower one.
     */
    public static int perfectBlockWindow(int level) {
        return PERFECT_BLOCK_WINDOW_TICKS + 2 * clampLevel(level);
    }

    /** Perfect_Block_Window width for an entity, read from its Guard Refinement level. */
    public static int perfectBlockWindow(Entity entity) {
        return perfectBlockWindow(getLevel(entity, Skill.GUARD_REFINEMENT));
    }

    /**
     * Number of Auto_Counter Light_Chain hits for a given Guard_Branch level.
     * Always within {@code [1, AUTO_COUNTER_MAX_HITS]} (1..5) and monotonic
     * non-decreasing in {@code level}.
     */
    public static int autoCounterHits(int level) {
        int hits = AUTO_COUNTER_BASE_HITS + clampLevel(level);
        if (hits < 1) return 1;
        return Math.min(AUTO_COUNTER_MAX_HITS, hits);
    }

    /** Auto_Counter hit count for an entity, read from its Guard Refinement level. */
    public static int autoCounterHits(Entity entity) {
        return autoCounterHits(getLevel(entity, Skill.GUARD_REFINEMENT));
    }

    /**
     * Whether the timing-based Parry capability is unlocked at a given
     * Guard_Branch level. Monotonic: once unlocked at {@link #PARRY_UNLOCK_LEVEL}
     * it stays unlocked at every higher level.
     */
    public static boolean parryUnlocked(int level) {
        return clampLevel(level) >= PARRY_UNLOCK_LEVEL;
    }

    /** Whether Parry is unlocked for an entity, read from its Guard Refinement level. */
    public static boolean parryUnlocked(Entity entity) {
        return parryUnlocked(getLevel(entity, Skill.GUARD_REFINEMENT));
    }

    /**
     * Legacy Footwork ({@code directional_dodge}) skill level stored in PersistentData
     * ({@code jjkbrp_skill_directional_dodge}). The Footwork branch was removed from the dodge
     * tree, so this is now only read by {@link #migrateFootwork(Player)} to compute the one-time
     * Training_Point refund for levels that were invested before the migration.
     */
    public static int dodgeDirLevel(Entity entity) {
        if (entity == null) return 0;
        return clampLevel(entity.getPersistentData().getInt(KEY_SKILL_PREFIX + DODGE_DIRECTION_SKILL_ID));
    }


    //  Dodge_Branch - pure, level-based getters (this spec owns the tree)
    //
    //  Cost/effect table (every branch costs currentLevel+1 per level ->
    //  1+2+3+4+5 = 15 TP for all five levels, symmetric across branches):
    //
    //   Branch                         Lv1      Lv2      Lv3      Lv4      Lv5
    //   Reflex   (dodge_reflex)        cd-2/if+1 cd-4/if+2 cd-6/if+3 cd-8/if+4 cd-10/if+5
    //   Conditioning (dodge_cond.)     cd-2    cd-4      cd-6      cd-8      cd-10
    //   Dodge Distance (dodge_distance) +step   +2step   +3step   +4step   +5step
    //
    //  All getters are clamped on top by the server caps registered in
    //  gamerules. Footwork (directional_dodge) was removed from the tree -
    //  the eight dodge directions are unlocked by default for everyone; any
    //  TP previously invested in Footwork is refunded once via migrateFootwork.



    /**
     * Number of usable dodge directions. All eight directions are unlocked by default for every
     * Player (owned by {@code martial-combat-feel} Req 4, outside the skill tree), so this always
     * returns {@link #MAX_DODGE_DIRECTIONS} (8) regardless of {@code level}.
     *
     * @deprecated The Footwork ({@code directional_dodge}) branch was removed from the dodge tree;
     *     direction coverage is no longer skill-gated. This overload is retained only for backward
     *     compatibility with legacy callers and always reports the full 8 directions.
     */
    @Deprecated
    public static int dodgeDirectionsUnlocked(int level) {
        return MAX_DODGE_DIRECTIONS;
    }

    /**
     * Usable dodge directions for an entity. Always {@link #MAX_DODGE_DIRECTIONS} (8) since all
     * directions are unlocked by default for everyone.
     *
     * @deprecated See {@link #dodgeDirectionsUnlocked(int)}.
     */
    @Deprecated
    public static int dodgeDirectionsUnlocked(Entity entity) {
        return MAX_DODGE_DIRECTIONS;
    }

    /**
     * Effective Dodge_Cooldown in ticks after Reflex reduction:
     * {@code max(serverMin, base - DODGE_COOLDOWN_REDUCTION_PER_LEVEL*level)}.
     * Never drops below the server minimum and is monotonic non-increasing in {@code level}.
     */
    public static int effectiveDodgeCooldown(int reflexLevel, int base, int serverMin) {
        int reduced = base - DODGE_COOLDOWN_REDUCTION_PER_LEVEL * clampLevel(reflexLevel);
        return Math.max(serverMin, reduced);
    }

    /** Effective Dodge_Cooldown for an entity, read from its Reflex level. */
    public static int effectiveDodgeCooldown(Entity entity, int base, int serverMin) {
        return effectiveDodgeCooldown(getLevel(entity, Skill.DODGE_REFLEX), base, serverMin);
    }

    /**
     * Effective dodge I_Frame duration in ticks after Reflex bonus:
     * {@code 0} at Reflex Lv0, otherwise
     * {@code min(serverMax, base + DODGE_IFRAME_BONUS_PER_LEVEL*level)}.
     * Never exceeds the server maximum and is monotonic non-decreasing in {@code level}.
     */
    public static int effectiveIframeTicks(int reflexLevel, int base, int serverMax) {
        int level = clampLevel(reflexLevel);
        if (level <= 0) {
            return 0;
        }
        int boosted = Math.max(0, base) + DODGE_IFRAME_BONUS_PER_LEVEL * level;
        return Math.min(serverMax, boosted);
    }

    /** Effective dodge I_Frame duration for an entity, read from its Reflex level. */
    public static int effectiveIframeTicks(Entity entity, int base, int serverMax) {
        return effectiveIframeTicks(getLevel(entity, Skill.DODGE_REFLEX), base, serverMax);
    }

    /**
     * Effective per-dodge cost (Conditioning / {@code DODGE_CONDITIONING}) after reduction:
     * {@code max(serverMin, base - DODGE_STAMINA_REDUCTION_PER_LEVEL*level)} =
     * {@code max(serverMin, base - 0.3*level)}.
     * Never drops below the server minimum and is monotonic non-increasing in {@code level}.
     * This is the design-named getter for the per-dodge Stamina_Cost (Req 5.5).
     */
    public static double effectiveDodgeCost(int conditioningLevel, double base, double serverMin) {
        double reduced = base - DODGE_STAMINA_REDUCTION_PER_LEVEL * clampLevel(conditioningLevel);
        return Math.max(serverMin, reduced);
    }

    /** Effective per-dodge cost for an entity, read from its Conditioning ({@code DODGE_CONDITIONING}) level. */
    public static double effectiveDodgeCost(Entity entity, double base, double serverMin) {
        return effectiveDodgeCost(getLevel(entity, Skill.DODGE_CONDITIONING), base, serverMin);
    }

    /**
     * Effective Dodge_Distance (in blocks) after Dodge_Distance branch bonus:
     * {@code min(serverCap, base + DODGE_DISTANCE_BONUS_PER_LEVEL*level)}.
     * Never exceeds the server cap and is monotonic non-decreasing in {@code level}.
     * This is the new branch that replaces Footwork (Footwork removal is migration).
     */
    public static double effectiveDodgeDistance(int level, double base, double serverCap) {
        double boosted = base + DODGE_DISTANCE_BONUS_PER_LEVEL * clampLevel(level);
        return Math.min(serverCap, boosted);
    }

    /** Effective Dodge_Distance for an entity, read from its Dodge_Distance level. */
    public static double effectiveDodgeDistance(Entity entity, double base, double serverCap) {
        return effectiveDodgeDistance(getLevel(entity, Skill.DODGE_DISTANCE), base, serverCap);
    }

    /** Guard cooldown reduction in ticks from Guard Refinement. */
    public static int guardCooldownReduction(Entity entity) {
        return 4 * getLevel(entity, Skill.GUARD_REFINEMENT);
    }

    /** Fraction of max cursed energy restored per landed combo hit from Flow Control. */
    public static double cePerComboHitFraction(Entity entity) {
        return 0.005 * getLevel(entity, Skill.FLOW_CONTROL);
    }

    /** Recovery duration in ticks, shortened by Flow Control. */
    public static int recoveryTicks(Entity entity) {
        int base = AddonGameRules.nonNegativeInt(entity, AddonGameRules.MARTIAL_RECOVERY_TICKS, RECOVERY_TICKS);
        return Math.max(0, base - 4 * getLevel(entity, Skill.FLOW_CONTROL));
    }

    /** Fraction of combat cooldown trimmed after a finisher (0.0 - 0.5) from Flow Control. */
    public static double cooldownTrimFraction(Entity entity) {
        return 0.10 * getLevel(entity, Skill.FLOW_CONTROL);
    }

    /** Cursed Body does not increase outgoing damage. */
    public static double damageDealtMultiplier(Entity entity) {
        return 1.0;
    }

    /** Incoming all-damage multiplier from Cursed Body. */
    public static double damageTakenMultiplier(Entity entity) {
        double reduction = 0.04 * getLevel(entity, Skill.CURSED_BODY);
        return Math.max(0.5, 1.0 - reduction);
    }
}
