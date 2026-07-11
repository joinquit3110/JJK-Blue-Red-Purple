package net.mcreator.jujutsucraft.addon.quest;

/**
 * Pure state machine for the progress of a single quest.
 *
 * <p>This class contains only deterministic logic and carries no Minecraft world
 * wiring live in {@code QuestStorage} / {@code QuestEventBridge}.</p>
 */
public final class QuestProgress {

    private QuestProgress() {}

    /** Lifecycle state of a quest for a given player. */
    public enum State {
        LOCKED,
        ACTIVE,
        COMPLETED
    }

    /**
     * Immutable progress snapshot for one quest.
     *
     * @param questId stable identifier of the quest definition
     * @param state   current lifecycle state
     * @param current accumulated progress, always clamped into {@code [0, target]}
     * @param target  amount required to complete the quest
     */
    public record Progress(String questId, State state, int current, int target) {}

    /**
     * Advances the progress by {@code amount} matched trigger units.
     *
     * <p>Behaviour:</p>
     * <ul>
     *   <li>{@code current} is clamped into {@code [0, target]} (negative {@code amount}
     *       can lower it, but never below 0; it never exceeds {@code target}).</li>
     *   <li>Transitions to {@link State#COMPLETED} as soon as {@code current >= target}.</li>
     *   <li>Idempotent once {@link State#COMPLETED}: further advancing returns the same
     *       progress unchanged, so any completion reward is granted exactly once.</li>
     * </ul>
     *
     * @param p      the current progress (must not be {@code null})
     * @param amount the trigger amount to apply (may be negative)
     * @return the resulting progress
     */
    public static Progress advance(Progress p, int amount) {
        // Already completed: idempotent, no further change.
        if (p.state() == State.COMPLETED) {
            return p;
        }

        int target = p.target();
        long raw = (long) p.current() + (long) amount;
        int clamped = (int) Math.max(0L, Math.min((long) target, raw));

        State nextState = (clamped >= target) ? State.COMPLETED : State.ACTIVE;
        return new Progress(p.questId(), nextState, clamped, target);
    }

    /**
     * Returns {@code true} exactly at the single transition into {@link State#COMPLETED}:
     * the state was not {@code COMPLETED} before and is {@code COMPLETED} after.
     *
     * @param before progress prior to an {@link #advance} call
     * @param after  progress after that {@link #advance} call
     * @return whether this step completed the quest for the first time
     */
    public static boolean justCompleted(Progress before, Progress after) {
        return before.state() != State.COMPLETED && after.state() == State.COMPLETED;
    }
}
