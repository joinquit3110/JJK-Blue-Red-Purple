package net.mcreator.jujutsucraft.addon.combat.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A single scored candidate produced by {@link NpcUtilityBrain}.
 *
 * <p>Carries the action type, its final utility score, and a short human-readable reason string so
 * the debug command can print exactly why the NPC picked (or skipped) a move.</p>
 */
public record AiDecision(AiActionType action, double score, String reason) {

    public static AiDecision of(AiActionType action, double score, String reason) {
        return new AiDecision(action, score, reason == null ? "" : reason);
    }

    /**
     * Sorts a candidate list by descending score, highest utility first. Returns a new list; the
     * input is not modified.
     */
    public static List<AiDecision> ranked(List<AiDecision> candidates) {
        List<AiDecision> copy = new ArrayList<>(candidates);
        copy.sort((a, b) -> Double.compare(b.score, a.score));
        return copy;
    }

    /** The best (highest-score) decision, or an IDLE fallback if the list is empty. */
    public static AiDecision best(List<AiDecision> candidates) {
        AiDecision best = null;
        for (AiDecision candidate : candidates) {
            if (best == null || candidate.score > best.score) {
                best = candidate;
            }
        }
        return best != null ? best : AiDecision.of(AiActionType.IDLE, 0.0D, "no candidates");
    }

    public static List<AiDecision> emptyList() {
        return Collections.emptyList();
    }
}
