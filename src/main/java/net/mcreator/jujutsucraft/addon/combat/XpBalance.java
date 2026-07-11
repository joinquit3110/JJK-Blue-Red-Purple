package net.mcreator.jujutsucraft.addon.combat;

/**
 *
 * <p>This class is intentionally free of any Minecraft world dependencies so the XP scale and the
 * reads an {@link XpConfig} from gamerules (falling back to {@link ComboConstants} defaults) and
 * feeds it here to compute the amount of Combat_XP granted for a given {@link Action}.
 */
public final class XpBalance {

    private XpBalance() {}

    /** Classification of an XP-granting action, used to look up base-XP and apply anti-farm. */
    public enum Action {
        // Attacking actions
        LIGHT_HIT, HEAVY_FINISHER, GRAB, BEATDOWN_HIT, BEATDOWN_FINISHER,
        FULL_CHAIN_BONUS, BEATDOWN_BONUS,
        // Defensive actions
        JUST_GUARD, PARRY, PERFECT_DODGE
    }

    /**
     * Configuration values read once per grant. Mirrors the design record so gamerule overrides can
     * be plugged in without touching the pure logic.
     */
    public record XpConfig(double lightHit, double justGuard, double parry, double perfectDodge,
                           double heavyFinisher, double grab, double beatdownHit,
                           double beatdownFinisher, double fullChainBonus, double beatdownBonus,
                           double conversionThreshold, double xpRateMultiplier) {}

    /**
     * Increasing "difficulty" rank used to establish the XP ordering.
     *
     * <p>Ranking per the design table:
     * LIGHT_HIT=0, BEATDOWN_HIT=1, GRAB=2, JUST_GUARD=3, PERFECT_DODGE=3, PARRY=4,
     * HEAVY_FINISHER=5, BEATDOWN_FINISHER=6, FULL_CHAIN_BONUS=7, BEATDOWN_BONUS=8.
     */
    public static int difficultyRank(Action a) {
        return switch (a) {
            case LIGHT_HIT -> 0;
            case BEATDOWN_HIT -> 1;
            case GRAB -> 2;
            case JUST_GUARD -> 3;
            case PERFECT_DODGE -> 3;
            case PARRY -> 4;
            case HEAVY_FINISHER -> 5;
            case BEATDOWN_FINISHER -> 6;
            case FULL_CHAIN_BONUS -> 7;
            case BEATDOWN_BONUS -> 8;
        };
    }

    /**
     * Base-XP for an action, read from {@code cfg} (which falls back to {@link ComboConstants}
     * defaults). With the default configuration the ordering invariant
     * {@code lightHit <= justGuard <= heavyFinisher <= beatdownFinisher} holds.
     */
    public static double baseXp(Action a, XpConfig cfg) {
        return switch (a) {
            case LIGHT_HIT -> cfg.lightHit();
            case BEATDOWN_HIT -> cfg.beatdownHit();
            case GRAB -> cfg.grab();
            case JUST_GUARD -> cfg.justGuard();
            case PARRY -> cfg.parry();
            case PERFECT_DODGE -> cfg.perfectDodge();
            case HEAVY_FINISHER -> cfg.heavyFinisher();
            case BEATDOWN_FINISHER -> cfg.beatdownFinisher();
            case FULL_CHAIN_BONUS -> cfg.fullChainBonus();
            case BEATDOWN_BONUS -> cfg.beatdownBonus();
        };
    }

    /**
     * Pure "valid defense" predicate (Req 2.4, Property 5). A defensive action (Just_Guard, Parry,
     * Perfect_Dodge, Beatdown_Clash win) qualifies for defensive Combat_XP <em>if and only if</em> the
     * damage originated from another attacking living entity:
     *
     * <ul>
     *     <li>{@code hasLivingAttacker} &mdash; the damage source is a living entity (not environmental
     *         damage / a {@code null} or non-entity source), and</li>
     *     <li>{@code attackerIsSelf == false} &mdash; that attacker is not the defender itself (no
     *         self-damage).</li>
     * </ul>
     *
     * <p>Self-damage and environmental / sourceless damage are never valid, so they yield no defensive
     * Combat_XP. This method has no Minecraft world dependencies so it is fully unit/property testable.</p>
     *
     * @param hasLivingAttacker whether the damage source is a living entity
     * @param attackerIsSelf    whether that attacker is the defender itself (self-damage)
     * @return {@code true} iff the source is an attacking living entity other than the defender
     */
    public static boolean isValidDefense(boolean hasLivingAttacker, boolean attackerIsSelf) {
        return hasLivingAttacker && !attackerIsSelf;
    }

    /**
     * Effective XP after applying the {@code XP_Rate_Multiplier} ({@code >= 0}).
     *
     * <p>{@code effectiveXp == baseXp * xpRateMultiplier}: linear and monotonically non-decreasing
     * in the multiplier. A multiplier of {@code 1.0} returns {@code baseXp} unchanged; {@code 0}
     * returns {@code 0}.
     */
    public static double effectiveXp(double baseXp, double xpRateMultiplier) {
        return baseXp * xpRateMultiplier;
    }

    /**
     * Default {@link XpConfig} built from the {@link ComboConstants} rebalanced defaults.
     * {@code xpRateMultiplier} is derived from {@link ComboConstants#XP_RATE_MULTIPLIER_PERCENT}
     * (100 percent == 1.0x).
     */
    public static XpConfig defaultConfig() {
        return new XpConfig(
                ComboConstants.XP_PER_LIGHT_HIT,
                ComboConstants.XP_PER_JUST_GUARD,
                ComboConstants.XP_PER_PARRY,
                ComboConstants.XP_PER_PERFECT_DODGE,
                ComboConstants.XP_PER_HEAVY_FINISHER,
                ComboConstants.XP_PER_GRAB,
                ComboConstants.XP_PER_BEATDOWN_HIT,
                ComboConstants.XP_PER_BEATDOWN_FINISHER,
                // Full-chain / beatdown bonuses have no dedicated ComboConstants entry yet; use the
                // design-table defaults (10.0 / 15.0) directly.
                10.0,
                15.0,
                ComboConstants.XP_PER_TRAINING_POINT,
                ComboConstants.XP_RATE_MULTIPLIER_PERCENT / 100.0);
    }
}
