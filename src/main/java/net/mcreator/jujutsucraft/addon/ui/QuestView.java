package net.mcreator.jujutsucraft.addon.ui;

import net.mcreator.jujutsucraft.addon.quest.QuestProgress;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure presentation helper for {@code Quest_UI}.
 *
 * <p>This class carries <strong>no</strong> {@code Minecraft} / {@code GuiGraphics}
 * dependencies, so every decision ("what to display") is a deterministic function of
 * quest progress ({@link QuestProgress.Progress}) read from the client cache into a
 * display-ready {@link Row} model, decides the empty-state, and clamps the progress
 * ratio into {@code [0, 1]}.</p>
 *
 * <p>{@link QuestProgress.Progress} only carries {@code questId / state / current /
 * target}; it has no human title or description. To guarantee every {@link Row} has a
 * non-empty title and description, both are derived deterministically from the
 * {@code questId} (a humanized form). The {@code QuestScreen} layer may later overlay a
 * richer title/description from a synced quest definition, but this pure helper always
 * yields a usable, non-empty fallback so the row is never blank.</p>
 */
public final class QuestView {

    private QuestView() {}

    /**
     * Display-ready normalization of a single quest's synced progress.
     *
     * @param questId     stable identifier of the quest definition
     * @param title       human-readable title (never blank)
     * @param description human-readable description (never blank)
     * @param current     accumulated progress, in {@code [0, target]}
     * @param target      amount required to complete the quest ({@code >= 1})
     * @param state       lifecycle state of the quest
     */
    public record Row(String questId, String title, String description,
                      int current, int target, QuestProgress.State state) {}

    /**
     * Normalizes synced quest progress into display rows. Each {@link Row}
     * carries both a non-empty title and a non-empty description. {@code null} entries
     * in the input are skipped. A {@code null} input list yields an empty list.
     *
     * @param quests the synced quest progress list (may be {@code null})
     * @return one {@link Row} per non-null quest, in input order
     */
    public static List<Row> rows(List<QuestProgress.Progress> quests) {
        List<Row> result = new ArrayList<>();
        if (quests == null) return result;
        for (QuestProgress.Progress p : quests) {
            if (p == null) continue;
            String id = p.questId() == null ? "" : p.questId();
            String title = humanize(id);
            String description = describe(id);
            int target = Math.max(1, p.target());
            int current = Math.max(0, Math.min(target, p.current()));
            QuestProgress.State state = p.state() == null ? QuestProgress.State.LOCKED : p.state();
            result.add(new Row(id, title, description, current, target, state));
        }
        return result;
    }

    /**
     * Empty-state predicate: {@code true} if and only if there is no quest to
     * display, so the UI shows an empty state instead of an information-less blank list.
     * A {@code null} list counts as empty.
     *
     * @param quests the synced quest progress list (may be {@code null})
     * @return whether the list has no elements
     */
    public static boolean isEmpty(List<QuestProgress.Progress> quests) {
        return quests == null || quests.isEmpty();
    }

    /**
     * Clamped progress ratio: {@code clamp(current / target)} in {@code [0, 1]}.
     *
     * <p>The denominator is made safe with {@code target >= 1} ({@code Math.max(1, target)})
     * so division never produces {@code NaN} or {@code Infinity}; the numerator is clamped
     * into {@code [0, target]} first so the result is always within {@code [0, 1]}.</p>
     *
     * @param current accumulated progress (may be negative or above target)
     * @param target  amount required to complete the quest (coerced to {@code >= 1})
     * @return the display ratio in {@code [0, 1]}
     */
    public static float progress(int current, int target) {
        int safeTarget = Math.max(1, target);
        int clamped = Math.max(0, Math.min(safeTarget, current));
        return (float) clamped / (float) safeTarget;
    }

    /**
     * Builds a non-empty, human-readable title from a quest id. Splits off any
     * namespace ({@code mod:some_quest} or {@code some/quest}), replaces {@code _}/{@code -}
     * with spaces, and title-cases each word. Blank ids fall back to {@code "Quest"}.
     */
    private static String humanize(String questId) {
        if (questId == null) return "Quest";
        String id = questId.trim();
        if (id.isEmpty()) return "Quest";

        int colon = id.lastIndexOf(':');
        if (colon >= 0 && colon < id.length() - 1) {
            id = id.substring(colon + 1);
        }
        int slash = id.lastIndexOf('/');
        if (slash >= 0 && slash < id.length() - 1) {
            id = id.substring(slash + 1);
        }
        id = id.replace('_', ' ').replace('-', ' ').trim();
        if (id.isEmpty()) return "Quest";

        StringBuilder sb = new StringBuilder(id.length());
        boolean newWord = true;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c == ' ') {
                newWord = true;
                sb.append(c);
            } else if (newWord) {
                sb.append(Character.toUpperCase(c));
                newWord = false;
            } else {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    /**
     * Builds a non-empty description fallback for a quest id. Until a richer synced
     * definition is overlaid by the screen layer, the description mirrors the humanized
     * title so the row is never information-less.
     */
    private static String describe(String questId) {
        return humanize(questId);
    }
}
