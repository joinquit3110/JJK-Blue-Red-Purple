package net.mcreator.jujutsucraft.addon.ui;

import net.mcreator.jujutsucraft.addon.combat.MartialSkills;

/**
 * Pure presentation logic for the Martial_Training_UI skill rows. Owns the
 * upgrade/lock/maxed predicates and the row model the Training UI iterates over.
 *
 * <p>This class is intentionally <b>pure</b>: it touches no {@code Minecraft} /
 * {@code GuiGraphics} state, so every decision ("can this skill be upgraded?",
 * "is the Lock_Indicator shown?", "what does the row display?") is directly
 * {@link MartialSkills.Skill} enum (whose constructor and getters are pure) and
 * the pure constants/cost helper on {@link MartialSkills}.</p>
 *
 * <p>The business logic for skill levels, training-point cost and spending lives
 * in {@code Spec2_Progression} ({@link MartialSkills}); this view layer only
 * <em>reads</em> those values and decides how to present them.</p>
 */
public final class SkillView {

    private SkillView() {}

    /** Label shown in place of the next-level cost when a branch is maxed. */
    public static final String MAX_LABEL = "MAX";

    
    
    

    /** A skill is maxed iff its current level has reached the maximum. */
    public static boolean isMaxed(int level, int maxLevel) {
        return level >= maxLevel;
    }

    /**
     * A skill can be upgraded iff it is not yet maxed AND the player owns at
     * least the training points the next level costs.
     */
    public static boolean canUpgrade(int level, int maxLevel, int trainingPoints, int costForNext) {
        return !isMaxed(level, maxLevel) && trainingPoints >= costForNext;
    }

    /**
     * A skill is locked - and therefore the Lock_Indicator is shown - iff it is
     * not yet maxed AND the player cannot yet afford the next level.
     * A maxed branch is never "locked"; it shows the MAX state instead.
     */
    public static boolean isLocked(int level, int maxLevel, int trainingPoints, int costForNext) {
        return !isMaxed(level, maxLevel) && trainingPoints < costForNext;
    }

    
    //  ROW MODEL - what the Training UI iterates over
    

    /**
     * Display model for a single Martial_Skills branch row. Carries everything
     * the Training UI needs to render without re-deriving anything: name,
     * description, current level, max level, next-level cost, and the
     * upgradeable / locked / maxed flags.
     */
    public record SkillRow(String name, String description, int level, int maxLevel,
                           int costForNext, boolean canUpgrade, boolean locked, boolean maxed) {

        /**
         * The next-level cost rendered for the UI, or {@link #MAX_LABEL} when the
         * branch is already at max level.
         */
        public String costLabel() {
            return maxed ? MAX_LABEL : Integer.toString(costForNext);
        }
    }

    /**
     * Builds the display row for a skill branch from its definition, the player's
     * current level in that branch, and the training points currently owned.
     *
     * @param skill          the martial branch (name + description source)
     * @param level          the player's current level in this branch
     * @param trainingPoints the player's currently available training points
     */
    public static SkillRow buildRow(MartialSkills.Skill skill, int level, int trainingPoints) {
        int maxLevel = MartialSkills.MAX_LEVEL;
        int costForNext = MartialSkills.costForNextLevel(level);
        boolean maxed = isMaxed(level, maxLevel);
        boolean upgradeable = canUpgrade(level, maxLevel, trainingPoints, costForNext);
        boolean locked = isLocked(level, maxLevel, trainingPoints, costForNext);
        return new SkillRow(skill.displayName(), skill.description(), level, maxLevel,
                costForNext, upgradeable, locked, maxed);
    }
}
