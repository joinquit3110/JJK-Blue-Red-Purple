package net.mcreator.jujutsucraft.addon.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.mcreator.jujutsucraft.addon.AddonGameRules;

/**
 * Pure helpers for filtering and displaying addon gamerule snapshots.
 */
public final class RuleView {

    private RuleView() {
        // utility class - no instances
    }

    /**
     * Display description of a gamerule: if {@code description} is empty or all whitespace, returns the
     * {@code label} (identifier label) instead of the empty description.
     *
     * <p>Guarantee: for a non-empty {@code label}, the result is always a non-empty string.</p>
     *
     * @param label the gamerule's identifier label (fallback)
     * @param description the gamerule's description (may be empty/blank/null)
     * @return the description if it has content, otherwise {@code label}
     */
    public static String displayDescription(String label, String description) {
        if (description != null && !description.trim().isEmpty()) {
            return description;
        }
        return label;
    }

    /**
     * The "changed" flag: true if and only if the current value differs from the default value.
     *
     * @param value the gamerule's current value
     * @param defaultValue the gamerule's default value
     * @return {@code !value.equals(defaultValue)}
     */
    public static boolean isChanged(String value, String defaultValue) {
        if (value == null) {
            return defaultValue != null;
        }
        return !value.equals(defaultValue);
    }

    /**
     * Matches a search against {@code label}/{@code id}/{@code fieldName}/{@code description},
     * case-insensitively and independent of the tab.
     *
     * <p>Mirrors {@code AddonGameRulesScreen.filteredRules}: joins the fields into a single haystack then
     * checks whether it contains the needle (trimmed + lowercased). An empty/blank needle -> matches every
     * rule.</p>
     *
     * @param rule the gamerule snapshot to test
     * @param needle the search keyword
     * @return {@code true} when the rule matches the needle (or the needle is empty)
     */
    public static boolean matchesSearch(AddonGameRules.RuleSnapshot rule, String needle) {
        if (rule == null) {
            return false;
        }
        String trimmed = needle == null ? "" : needle.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return true;
        }
        String haystack = (rule.label() + " " + rule.id() + " " + rule.fieldName() + " " + rule.description())
                .toLowerCase(Locale.ROOT);
        return haystack.contains(trimmed);
    }

    /**
     * Filters the gamerule list: when there is a search it filters globally (tab-independent), when there
     * is no search it filters by the selected tab. Mirrors {@code AddonGameRulesScreen.filteredRules}.
     *
     * @param all all gamerule snapshots
     * @param selectedTabId the selected tab (empty/null means no tab filtering)
     * @param search the search keyword (empty/null means no search)
     * @return the filtered list, in the original order of {@code all}
     */
    public static List<AddonGameRules.RuleSnapshot> filter(List<AddonGameRules.RuleSnapshot> all,
                                                           String selectedTabId, String search) {
        ArrayList<AddonGameRules.RuleSnapshot> out = new ArrayList<>();
        if (all == null) {
            return out;
        }
        boolean searching = search != null && !search.trim().isEmpty();
        String tab = selectedTabId == null ? "" : selectedTabId;
        for (AddonGameRules.RuleSnapshot rule : all) {
            if (rule == null) {
                continue;
            }
            if (searching) {
                if (!matchesSearch(rule, search)) {
                    continue;
                }
            } else if (!tab.isEmpty() && !tab.equals(rule.tabId())) {
                continue;
            }
            out.add(rule);
        }
        return out;
    }
}
