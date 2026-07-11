package net.mcreator.jujutsucraft.addon.combat;

import java.util.ArrayList;
import java.util.List;

import static net.mcreator.jujutsucraft.addon.combat.ComboConstants.*;

/**
 * Pure (Minecraft-free) animation-selection logic for the beatdown / grab-knockback
 * system. Every method here works purely on {@link String} animation ids and plain values.
 *
 * <p>The stateful caller ({@code ComboHandler}) keeps the cluster state in
 * {@code PersistentData} and feeds it into {@link #advanceCluster} together with two
 * deterministic "rolls" derived from the entity RNG. This keeps the decision logic
 * (which animation, how long a cluster lasts, excluding the previous cluster) isolated
 * and verifiable.</p>
 */
public final class BeatdownAnimations {

    private BeatdownAnimations() {}

    /** Allowed pool for a normal (non-Sukuna) beatdown hit. */
    public static final List<String> NORMAL_POOL = List.of(
            ANIM_BEATDOWN_CROSS_L,
            ANIM_BEATDOWN_CROSS_R,
            ANIM_BEATDOWN_HOOK_L,
            ANIM_BEATDOWN_HOOK_R,
            ANIM_BEATDOWN_JAB_L,
            ANIM_BEATDOWN_JAB_R);

    /** Allowed pool for weapon beatdown hits when the weapon is held in the right arm. */
    public static final List<String> SWORD_RIGHT_POOL = List.of(
            ANIM_BEATDOWN_SWORD_R_1,
            ANIM_BEATDOWN_SWORD_R_2);

    /** Allowed pool for weapon beatdown hits when the weapon is held in the left arm. */
    public static final List<String> SWORD_LEFT_POOL = List.of(
            ANIM_BEATDOWN_SWORD_L_1,
            ANIM_BEATDOWN_SWORD_L_2);

    /** Allowed pool for weapon beatdown hits when both hands hold weapons. */
    public static final List<String> SWORD_BOTH_POOL = List.of(
            ANIM_BEATDOWN_SWORD_BOTH_1,
            ANIM_BEATDOWN_SWORD_BOTH_2,
            ANIM_BEATDOWN_SWORD_BOTH_3,
            ANIM_BEATDOWN_SWORD_BOTH_4);

    /** Allowed pool for a Sukuna slash beatdown hit. */
    public static final List<String> SUKUNA_POOL = List.of(
            ANIM_BEATDOWN_SLASH_CROSS_L,
            ANIM_BEATDOWN_SLASH_CROSS_R,
            ANIM_BEATDOWN_SLASH_HOOK_L,
            ANIM_BEATDOWN_SLASH_HOOK_R);

    /** Single throw animation used by grab knockback and clash knockback finishers. */
    public static final String GRAB_KNOCKBACK_ANIMATION = ANIM_THROW;

    /** Finisher for a Sukuna beatdown interrupts any held cluster immediately. */
    public static final String SUKUNA_FINISHER = ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS;

    /**
     * Immutable result of advancing a beatdown animation cluster by one hit.
     *
     * @param anim            the animation that should be displayed for this hit
     * @param clusterLeft     remaining HOLD hits for the current cluster after this hit
     * @param lastClusterAnim the animation of the most recently started cluster
     * @param fresh           {@code true} only on the first hit of a new cluster (the
     *                        single moment the animation should be (re)played)
     */
    public record ClusterStep(String anim, int clusterLeft, String lastClusterAnim, boolean fresh) {}

    /**
     * Immutable attacker/victim animation pair for a single beatdown hit.
     *
     * <p>Self-validating: both animation ids must be non-blank, mirroring the canonical
     * {@link CombatFeelTypes.BeatdownFrame} contract so an impossible (empty) frame can
     * never be constructed.</p>
     */
    public record BeatdownFrame(String attackerAnimation, String victimAnimation,
                                boolean replayAnimation, boolean damageTick) {
        public BeatdownFrame {
            if (attackerAnimation == null || attackerAnimation.isBlank()) {
                throw new IllegalArgumentException("attackerAnimation must be non-empty");
            }
            if (victimAnimation == null || victimAnimation.isBlank()) {
                throw new IllegalArgumentException("victimAnimation must be non-empty");
            }
        }
    }

    /**
     * Clamp a desired cluster size into {@code [min, max]} using a non-negative roll.
     * {@code min} is normalized to at least 1 and {@code max} to at least {@code min}
     * so a misconfigured gamerule never yields a negative or zero cluster.
     */
    public static int clusterSize(int clusterMin, int clusterMax, int sizeRoll) {
        int min = Math.max(1, clusterMin);
        int max = Math.max(min, clusterMax);
        int range = max - min + 1;
        return min + Math.floorMod(sizeRoll, range);
    }

    /**
     * Pick an animation from {@code pool}, preferring a cross/hook/jab rotation and an
     * opposite-side hand when the pool contains matching variants. If no exact match is
     * available, fall back to the older "different from previous" rule.
     */
    public static String pickClusterAnim(List<String> pool, String previousClusterAnim, int animRoll) {
        if (pool == null || pool.isEmpty()) {
            return "";
        }
        String alternating = pickAlternatingStrike(pool, previousClusterAnim, animRoll);
        if (!alternating.isEmpty()) {
            return alternating;
        }
        List<String> candidates = new ArrayList<>(pool.size());
        Side previousSide = sideOf(previousClusterAnim);
        Strike previousStrike = strikeOf(previousClusterAnim);
        for (String anim : pool) {
            if (anim != null && !anim.equals(previousClusterAnim)
                    && (previousSide == Side.NONE || sideOf(anim) == previousSide.opposite())
                    && (previousStrike == Strike.NONE || strikeOf(anim) != previousStrike)) {
                candidates.add(anim);
            }
        }
        if (candidates.isEmpty()) {
            for (String anim : pool) {
                if (anim != null && !anim.equals(previousClusterAnim)
                        && (previousSide == Side.NONE || sideOf(anim) == previousSide.opposite())) {
                    candidates.add(anim);
                }
            }
        }
        if (candidates.isEmpty()) {
            for (String anim : pool) {
                if (anim != null && !anim.equals(previousClusterAnim)) {
                    candidates.add(anim);
                }
            }
        }
        if (candidates.isEmpty()) {
            candidates = new ArrayList<>(pool.size());
            for (String anim : pool) {
                if (anim != null) {
                    candidates.add(anim);
                }
            }
        }
        return candidates.get(Math.floorMod(animRoll, candidates.size()));
    }

    private static String pickAlternatingStrike(List<String> pool, String previousAnim, int animRoll) {
        Strike previousStrike = strikeOf(previousAnim);
        Strike desiredStrike = previousStrike == Strike.NONE ? Strike.initial(animRoll) : previousStrike.next();
        Side previousSide = sideOf(previousAnim);
        Side desiredSide = previousSide.opposite();

        String preferred = pickByStrikeAndSide(pool, previousAnim, desiredStrike, desiredSide, animRoll);
        if (!preferred.isEmpty()) {
            return preferred;
        }
        preferred = pickByStrikeAndSide(pool, previousAnim, desiredStrike, Side.NONE, animRoll);
        if (!preferred.isEmpty()) {
            return preferred;
        }
        return pickByStrikeAndSide(pool, previousAnim, Strike.NONE, desiredSide, animRoll);
    }

    private static String pickByStrikeAndSide(List<String> pool, String previousAnim,
                                              Strike strike, Side side, int animRoll) {
        List<String> candidates = new ArrayList<>(pool.size());
        for (String anim : pool) {
            if (anim == null || anim.equals(previousAnim)) {
                continue;
            }
            if (strike != Strike.NONE && strikeOf(anim) != strike) {
                continue;
            }
            if (side != Side.NONE && sideOf(anim) != side) {
                continue;
            }
            candidates.add(anim);
        }
        if (candidates.isEmpty()) {
            return "";
        }
        return candidates.get(Math.floorMod(animRoll, candidates.size()));
    }

    private enum Side {
        LEFT,
        RIGHT,
        NONE;

        Side opposite() {
            return switch (this) {
                case LEFT -> RIGHT;
                case RIGHT -> LEFT;
                case NONE -> NONE;
            };
        }
    }

    private enum Strike {
        CROSS,
        HOOK,
        JAB,
        NONE;

        Strike next() {
            return switch (this) {
                case CROSS -> HOOK;
                case HOOK -> JAB;
                case JAB -> CROSS;
                case NONE -> NONE;
            };
        }

        static Strike initial(int roll) {
            return switch (Math.floorMod(roll, 3)) {
                case 0 -> CROSS;
                case 1 -> HOOK;
                default -> JAB;
            };
        }
    }

    private static Side sideOf(String animation) {
        if (ANIM_BEATDOWN_CROSS_L.equals(animation)
                || ANIM_BEATDOWN_HOOK_L.equals(animation)
                || ANIM_BEATDOWN_JAB_L.equals(animation)
                || ANIM_BEATDOWN_SLASH_CROSS_L.equals(animation)
                || ANIM_BEATDOWN_SLASH_HOOK_L.equals(animation)
                || ANIM_BEATDOWN_SWORD_L_1.equals(animation)
                || ANIM_BEATDOWN_SWORD_L_2.equals(animation)) {
            return Side.LEFT;
        }
        if (ANIM_BEATDOWN_CROSS_R.equals(animation)
                || ANIM_BEATDOWN_HOOK_R.equals(animation)
                || ANIM_BEATDOWN_JAB_R.equals(animation)
                || ANIM_BEATDOWN_SLASH_CROSS_R.equals(animation)
                || ANIM_BEATDOWN_SLASH_HOOK_R.equals(animation)
                || ANIM_BEATDOWN_SWORD_R_1.equals(animation)
                || ANIM_BEATDOWN_SWORD_R_2.equals(animation)) {
            return Side.RIGHT;
        }
        return Side.NONE;
    }

    private static Strike strikeOf(String animation) {
        if (ANIM_BEATDOWN_CROSS_L.equals(animation)
                || ANIM_BEATDOWN_CROSS_R.equals(animation)
                || ANIM_BEATDOWN_SLASH_CROSS_L.equals(animation)
                || ANIM_BEATDOWN_SLASH_CROSS_R.equals(animation)) {
            return Strike.CROSS;
        }
        if (ANIM_BEATDOWN_HOOK_L.equals(animation)
                || ANIM_BEATDOWN_HOOK_R.equals(animation)
                || ANIM_BEATDOWN_SLASH_HOOK_L.equals(animation)
                || ANIM_BEATDOWN_SLASH_HOOK_R.equals(animation)) {
            return Strike.HOOK;
        }
        if (ANIM_BEATDOWN_JAB_L.equals(animation)
                || ANIM_BEATDOWN_JAB_R.equals(animation)) {
            return Strike.JAB;
        }
        return Strike.NONE;
    }

    /**
     * Pick a fresh normal beatdown hit animation for this hit only.
     * The previous hit is excluded when possible to prevent immediate repeats.
     */
    public static String pickNormalHit(String previousAnim, int animRoll) {
        return pickClusterAnim(NORMAL_POOL, previousAnim, animRoll);
    }

    /**
     * Select a normal beatdown hit and its matching victim reaction. Normal
     * beatdown never clusters: every hit replays one fresh animation and deals damage.
     */
    public static BeatdownFrame normalStep(String previousAnim, int animRoll) {
        String attackerAnim = pickNormalHit(previousAnim, animRoll);
        return new BeatdownFrame(attackerAnim, victimReaction(attackerAnim, false, false), true, true);
    }

    /**
     * Select a weapon beatdown hit and its matching victim reaction. Sword beatdown mirrors the
     * normal fist rule: one fresh animation per hit, avoiding adjacent repeats when possible.
     */
    public static BeatdownFrame swordStep(List<String> pool, String previousAnim, int animRoll) {
        String attackerAnim = pickClusterAnim(pool, previousAnim, animRoll);
        return new BeatdownFrame(attackerAnim, victimReaction(attackerAnim, false, false), true, true);
    }

    /**
     * Advance a cluster by one hit. When the current cluster still has hold hits left,
     * the same animation is returned (a HOLD, {@code fresh == false}); otherwise a new
     * cluster begins with a fresh animation different from {@code lastClusterAnim}.
     */
    public static ClusterStep advanceCluster(String storedAnim, int clusterLeft, String lastClusterAnim,
                                             List<String> pool, int clusterMin, int clusterMax,
                                             int sizeRoll, int animRoll) {
        boolean hold = storedAnim != null && !storedAnim.isEmpty() && clusterLeft > 0;
        if (hold) {
            return new ClusterStep(storedAnim, clusterLeft - 1, lastClusterAnim, false);
        }
        String anim = pickClusterAnim(pool, lastClusterAnim, animRoll);
        int size = clusterSize(clusterMin, clusterMax, sizeRoll);
        return new ClusterStep(anim, size - 1, anim, true);
    }

    /**
     * Whether the server re-orients (resets) the attacker to its intended upright facing when the
     * given finisher animation ends. The {@code coolheavy} finisher carries a full spin/flip; without
     * a reset the attacker is left upside down after one full rotation (BUG 3).
     *
     * <p><b>FIXED behaviour:</b> the {@code coolheavy} finisher is the only normal finisher that carries
     * a full spin/flip, so the server re-orients the attacker back to its intended upright facing when it
     * ends. The {@code heavy} finisher (chains &lt; x16) does not spin and is left untouched, preserving
     * its behaviour (preservation 3.5/3.6).</p>
     */
    public static boolean finisherResetsRotation(String finisherAnim) {
        return ANIM_BEATDOWN_JUMPKICK_R.equals(finisherAnim);
    }

    /** Advance a Sukuna-only slash cluster with configurable min/max size. */
    public static ClusterStep advanceSukunaCluster(String storedAnim, int clusterLeft, String previousClusterAnim,
                                                   int min, int max, int sizeRoll, int animRoll) {
        return advanceCluster(storedAnim, clusterLeft, previousClusterAnim, SUKUNA_POOL,
                min, max, sizeRoll, animRoll);
    }

    /** Weapon beatdown finishers always use one of the both-hand sword clips. */
    public static String weaponFinisher(String previousAnim, int animRoll) {
        return pickClusterAnim(SWORD_BOTH_POOL, previousAnim, animRoll);
    }

    /** Deterministic victim reaction for any beatdown, Sukuna, finisher, or grab-knockback animation. */
    public static String victimReaction(String attackerAnim, boolean sukuna, boolean finisher) {
        if (ANIM_THROW.equals(attackerAnim)
                || ANIM_GRAB_SWORD_THROW_R.equals(attackerAnim)
                || ANIM_GRAB_SWORD_THROW_L.equals(attackerAnim)
                || ANIM_BEATDOWN_JUMPKICK_R.equals(attackerAnim)) {
            return ANIM_BEATDOWN_VICTIM_COOLHEAVY;
        }
        if (ANIM_BEATDOWN_CROSS_L.equals(attackerAnim)
                || ANIM_BEATDOWN_SLASH_CROSS_L.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_L_1.equals(attackerAnim)) return ANIM_BEATDOWN_VICTIM_CROSS_L;
        if (ANIM_BEATDOWN_CROSS_R.equals(attackerAnim)
                || ANIM_BEATDOWN_SLASH_CROSS_R.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_R_1.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_BOTH_1.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_BOTH_3.equals(attackerAnim)) return ANIM_BEATDOWN_VICTIM_CROSS_R;
        if (ANIM_BEATDOWN_HOOK_L.equals(attackerAnim)
                || ANIM_BEATDOWN_SLASH_HOOK_L.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_L_2.equals(attackerAnim)) return ANIM_BEATDOWN_VICTIM_HOOK_L;
        if (ANIM_BEATDOWN_HOOK_R.equals(attackerAnim)
                || ANIM_BEATDOWN_SLASH_HOOK_R.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_R_2.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_BOTH_2.equals(attackerAnim)
                || ANIM_BEATDOWN_SWORD_BOTH_4.equals(attackerAnim)
                || ANIM_BEATDOWN_HEAVY_R.equals(attackerAnim)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_R.equals(attackerAnim)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS.equals(attackerAnim)) return ANIM_BEATDOWN_VICTIM_HOOK_R;
        if (ANIM_BEATDOWN_JAB_L.equals(attackerAnim)) return ANIM_BEATDOWN_VICTIM_JAB_L;
        if (ANIM_BEATDOWN_JAB_R.equals(attackerAnim)) return ANIM_BEATDOWN_VICTIM_JAB_R;
        if (finisher) return ANIM_BEATDOWN_VICTIM_HOOK_R;
        return sukuna ? ANIM_BEATDOWN_VICTIM_CROSS_R : ANIM_BEATDOWN_VICTIM_HOOK_R;
    }

    /**
     * Deterministic victim reaction animation for a grab-punch knockback attacker
     * animation. The mapping is total: any unexpected input falls
     * back to a stable default.
     */
    public static String grabKnockbackVictim(String attackerAnim) {
        return victimReaction(attackerAnim, false, false);
    }
}
