package net.mcreator.jujutsucraft.addon.combat.ai;

/**
 * The discrete combat actions the {@link NpcUtilityBrain} can score and select.
 *
 * <p>Each type maps to an executor inside
 * {@code net.mcreator.jujutsucraft.addon.combat.NpcCombatBrain}. The scorer itself is pure and does
 * not touch Minecraft internals - it only ranks these by a context-driven utility score, so the
 * NPC "commits" to one intent per decision cycle instead of running many independent random rolls
 * the way the original mod's scattered {@code AI*Procedure} files do.</p>
 */
public enum AiActionType {
    /** Do nothing this cycle; fall back to the original mod AI / footwork. */
    IDLE(Kind.NEUTRAL),
    /** Close the gap toward the target (gap-closer footwork). */
    ENGAGE(Kind.NEUTRAL),
    /** Back off / re-space when spacing is bad or the NPC is being pressured. */
    REPOSITION(Kind.NEUTRAL),

    /** Sidestep dodge with i-frames. */
    DODGE(Kind.DEFENSIVE),
    /** Raise guard for a perfect-block / parry window. */
    GUARD(Kind.DEFENSIVE),

    /** Start a martial grab. */
    GRAB(Kind.MELEE),
    /** Start a martial beatdown flurry. */
    BEATDOWN(Kind.MELEE),
    /** Basic martial engage (light chain / physical pressure via base AI). */
    ATTACK_MELEE(Kind.MELEE),

    /**
     * Generic "use your cursed technique now" nudge for base-mod CT NPCs. Instead of hand-porting
     * every character's move table, this drives the base AI's own authored technique selection via
     * the shared {@code UseCursedTechnique} lever, but at a tactically chosen moment (right range,
     * off cooldown) rather than the base random roll.
     */
    GENERIC_TECHNIQUE(Kind.RANGED),

    /** Blood Manipulation - Piercing Blood (ranged). */
    PIERCING_BLOOD(Kind.RANGED),

    /** Gojo Cursed Technique: Blue (attract). */
    GOJO_BLUE(Kind.RANGED),
    /** Gojo Cursed Technique: Red (repel). */
    GOJO_RED(Kind.RANGED),
    /** Gojo Cursed Technique: Hollow Purple. */
    GOJO_PURPLE(Kind.RANGED),
    /** Gojo full-charge crouch Red teleport/behind-target burst. */
    GOJO_RED_FULL_TP(Kind.RANGED),
    /** Gojo full-charge crouch Blue aim/control branch. */
    GOJO_BLUE_FULL_CONTROL(Kind.RANGED),
    /** Gojo low-health full-charge Blue into Red Purple-fusion setup. */
    GOJO_PURPLE_NUKE(Kind.RANGED),
    /** Gojo close-range Blue Punch. */
    GOJO_BLUE_PUNCH(Kind.MELEE),
    /** Gojo Domain Expansion (Unlimited Void). */
    GOJO_DOMAIN(Kind.DOMAIN),
    /** Gojo tactical teleport for spacing control. */
    GOJO_TELEPORT(Kind.MOBILITY);

    /** Coarse grouping used for scoring bonuses and debug summaries. */
    public enum Kind {
        NEUTRAL,
        DEFENSIVE,
        MELEE,
        RANGED,
        DOMAIN,
        MOBILITY
    }

    private final Kind kind;

    AiActionType(Kind kind) {
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public boolean isDefensive() {
        return kind == Kind.DEFENSIVE;
    }

    public boolean isOffensive() {
        return kind == Kind.MELEE || kind == Kind.RANGED || kind == Kind.DOMAIN;
    }
}
