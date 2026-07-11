package net.mcreator.jujutsucraft.addon.combat;

import java.util.UUID;

/**
 * Shared immutable contracts for martial combat-feel systems.
 *
 * <p>These types intentionally avoid Minecraft classes so animation, guard,
 * dodge, clash, and feedback decisions can be unit/property tested before
 * server-side side effects are dispatched.</p>
 */
public final class CombatFeelTypes {

    private CombatFeelTypes() {
    }

    public record BeatdownFrame(
            String attackerAnimation,
            String victimAnimation,
            boolean replayAnimation,
            boolean damageTick
    ) {
        public BeatdownFrame {
            attackerAnimation = requireNonBlank(attackerAnimation, "attackerAnimation");
            victimAnimation = requireNonBlank(victimAnimation, "victimAnimation");
        }
    }

    public record SukunaClusterState(
            String currentAnimation,
            int hitsRemaining,
            int minHits,
            int maxHits
    ) {
        public SukunaClusterState {
            if (hitsRemaining < 0) {
                throw new IllegalArgumentException("hitsRemaining must be non-negative");
            }
            if (minHits < 1) {
                throw new IllegalArgumentException("minHits must be positive");
            }
            if (maxHits < minHits) {
                throw new IllegalArgumentException("maxHits must be at least minHits");
            }
            currentAnimation = currentAnimation == null ? "" : currentAnimation;
        }
    }

    public enum GuardTiming {
        NONE,
        NORMAL_BLOCK,
        PERFECT_BLOCK,
        PARRY
    }

    public enum GuardOutcome {
        NONE,
        BLOCKED,
        PERFECT_BLOCK,
        PARRY,
        PROJECTILE_DEFLECT,
        AUTO_COUNTER
    }

    public record GuardProfile(
            int perfectWindowTicks,
            int parryWindowTicks,
            boolean parryUnlocked,
            int autoCounterHits
    ) {
        public GuardProfile {
            if (perfectWindowTicks < 0 || parryWindowTicks < 0) {
                throw new IllegalArgumentException("guard windows must be non-negative");
            }
            if (parryWindowTicks > perfectWindowTicks) {
                throw new IllegalArgumentException("parryWindowTicks cannot exceed perfectWindowTicks");
            }
            if (autoCounterHits < 0 || autoCounterHits > 5) {
                throw new IllegalArgumentException("autoCounterHits must be between 0 and 5");
            }
        }
    }

    public enum Direction2D {
        FORWARD,
        BACKWARD,
        LEFT,
        RIGHT,
        FORWARD_LEFT,
        FORWARD_RIGHT,
        BACKWARD_LEFT,
        BACKWARD_RIGHT
    }

    public record DodgeInput(long clientTapTick, Direction2D direction, boolean hasMovementKey) {
        public DodgeInput {
            if (direction == null) {
                throw new IllegalArgumentException("direction is required");
            }
        }
    }

    public record DodgeConfig(
            int comboCost,
            int cooldownTicks,
            int iframeTicks,
            int distancePercent,
            int pingMarginTicks
    ) {
        public DodgeConfig {
            if (comboCost < 0 || cooldownTicks < 0 || iframeTicks < 0 || distancePercent < 0 || pingMarginTicks < 0) {
                throw new IllegalArgumentException("dodge config values must be non-negative");
            }
        }
    }

    public enum DodgeResultKind {
        DENIED,
        NORMAL_DODGE,
        PERFECT_DODGE_READY,
        BEATDOWN_ESCAPE,
        BEATDOWN_CLASH
    }

    public record DodgeResult(
            DodgeResultKind kind,
            Direction2D direction,
            int comboBefore,
            int comboAfter,
            long cooldownUntilTick,
            long iframeUntilTick
    ) {
        public DodgeResult {
            if (kind == null) {
                throw new IllegalArgumentException("kind is required");
            }
            if (direction == null) {
                throw new IllegalArgumentException("direction is required");
            }
            if (comboBefore < 0 || comboAfter < 0) {
                throw new IllegalArgumentException("combo counts must be non-negative");
            }
            if (comboAfter > comboBefore) {
                throw new IllegalArgumentException("dodge result cannot increase combo count");
            }
        }
    }

    public enum ClashRoute {
        NPC_CONTEST,
        DODGE_ESCAPE_THRESHOLD
    }

    public enum ClashOutcome {
        ATTACKER_WIN,
        VICTIM_WIN,
        CANCELED
    }

    public record BeatdownClash(
            UUID id,
            UUID attackerId,
            UUID victimId,
            long startTick,
            long endTick,
            int attackerMash,
            int victimMash,
            boolean resolved
    ) {
        public BeatdownClash {
            if (id == null || attackerId == null || victimId == null) {
                throw new IllegalArgumentException("clash ids are required");
            }
            if (endTick < startTick) {
                throw new IllegalArgumentException("endTick cannot be before startTick");
            }
            if (attackerMash < 0 || victimMash < 0) {
                throw new IllegalArgumentException("mash counts must be non-negative");
            }
        }
    }

    public enum CombatFeedbackType {
        NORMAL_BLOCK,
        PERFECT_BLOCK,
        AUTO_COUNTER,
        PROJECTILE_DEFLECT,
        NORMAL_DODGE,
        PERFECT_DODGE,
        BEATDOWN_CLASH_START,
        BEATDOWN_CLASH_ATTACKER_WIN,
        BEATDOWN_CLASH_VICTIM_WIN,
        BEATDOWN_CLASH_CANCEL,
        /**
         * Observable Guard_Branch unlock indicator: emitted when a player who has NOT reached
         * {@link MartialSkills#PARRY_UNLOCK_LEVEL} times a parry correctly. The parry attempt is
         * downgraded to a perfect block (damage still negated), but this distinct feedback lets the
         * player observe that the parry branch is still locked rather than seeing an ordinary
         * perfect-block (Requirements 2.7, 2.8). This is purely a feedback signal and has no
         * corresponding {@link CombatEvent}, so {@link #feedbackFor(CombatEvent)} stays exhaustive.
         */
        GUARD_BRANCH_LOCKED
    }

    /**
     * Distinct combat events that produce player-facing feedback (VFX/sound/animation).
     *
     * <p>Each event represents a single, observable combat outcome. The {@link #feedbackFor(CombatEvent)}
     * mapping is <strong>injective</strong>: no two distinct events resolve to the same
     * {@link CombatFeedbackType}, so every event is visually/audibly distinguishable
     * (Requirements 2.7, 2.8, 5.6, 4.11).</p>
     */
    public enum CombatEvent {
        /** A normal (non-perfect) block that only reduces incoming damage (Req 2.4, 2.7). */
        NORMAL_BLOCK,
        /** A perfect block / parry that fully negates the hit (Req 2.3, 2.7). */
        PERFECT_BLOCK,
        /** A parry-driven auto-counter chain (Req 2.6, 2.8). */
        AUTO_COUNTER,
        /** A deflected projectile (Req 2.10, 2.8). */
        PROJECTILE_DEFLECT,
        /** A normal omnidirectional dodge (Req 4.2). */
        NORMAL_DODGE,
        /** A perfect dodge whose i-frames negated the hit (Req 4.11). */
        PERFECT_DODGE,
        /** A beatdown clash has started (Req 5.1, 5.6). */
        BEATDOWN_CLASH_START,
        /** A beatdown clash resolved in the attacker's favor (Req 5.3, 5.6). */
        BEATDOWN_CLASH_ATTACKER_WIN,
        /** A beatdown clash resolved in the victim's favor (Req 5.3, 5.5, 5.6). */
        BEATDOWN_CLASH_VICTIM_WIN,
        /** A beatdown clash was canceled (participant exit / terminal state) (Req 5.11, 5.6). */
        BEATDOWN_CLASH_CANCEL
    }

    /**
     * Injective mapping from a {@link CombatEvent} to its distinct {@link CombatFeedbackType}.
     *
     * <p>Distinct events never share a feedback type, guaranteeing each combat outcome has its own
     * VFX/sound profile (Property 30; Requirements 2.7, 2.8, 5.6, 4.11).</p>
     *
     * @param event the combat event that occurred (must be non-null)
     * @return the unique feedback type for that event
     * @throws IllegalArgumentException if {@code event} is null
     */
    public static CombatFeedbackType feedbackFor(CombatEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event is required");
        }
        return switch (event) {
            case NORMAL_BLOCK -> CombatFeedbackType.NORMAL_BLOCK;
            case PERFECT_BLOCK -> CombatFeedbackType.PERFECT_BLOCK;
            case AUTO_COUNTER -> CombatFeedbackType.AUTO_COUNTER;
            case PROJECTILE_DEFLECT -> CombatFeedbackType.PROJECTILE_DEFLECT;
            case NORMAL_DODGE -> CombatFeedbackType.NORMAL_DODGE;
            case PERFECT_DODGE -> CombatFeedbackType.PERFECT_DODGE;
            case BEATDOWN_CLASH_START -> CombatFeedbackType.BEATDOWN_CLASH_START;
            case BEATDOWN_CLASH_ATTACKER_WIN -> CombatFeedbackType.BEATDOWN_CLASH_ATTACKER_WIN;
            case BEATDOWN_CLASH_VICTIM_WIN -> CombatFeedbackType.BEATDOWN_CLASH_VICTIM_WIN;
            case BEATDOWN_CLASH_CANCEL -> CombatFeedbackType.BEATDOWN_CLASH_CANCEL;
        };
    }

    private static String requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must be non-empty");
        }
        return value;
    }
}
