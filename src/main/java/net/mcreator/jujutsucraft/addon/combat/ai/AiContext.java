package net.mcreator.jujutsucraft.addon.combat.ai;

/**
 * Immutable per-tick snapshot of everything the {@link NpcUtilityBrain} needs to score actions.
 *
 * <p>This is deliberately a plain data record with no Minecraft dependencies so the scorer stays
 * pure and unit-testable. {@code NpcCombatBrain} builds it once per decision cycle from live entity
 * state, then hands it to the brain.</p>
 *
 * @param distance          current distance to the target, in blocks
 * @param selfHpFraction    NPC health / max health, in {@code [0,1]}
 * @param targetHpFraction  target health / max health, in {@code [0,1]}
 * @param combatTicks       how long the NPC has held this target ({@code cnt_target})
 * @param stuckTicks        pathfinding stuck counter (higher = more stuck)
 * @param facingTarget      whether the NPC is roughly facing the target
 * @param targetFacingSelf  whether the target is roughly facing the NPC (danger cue)
 * @param lineOfSight       whether the NPC can see the target
 * @param elite             whether the NPC is an elite / boss-tier character
 * @param combatGrade       coarse power grade {@code [0,4]}
 * @param incomingThreat    whether a projectile / dangerous skill is inbound
 * @param threatTicksToHit  ticks until the inbound threat would connect (only if {@code incomingThreat})
 * @param targetAttacking   whether the target is actively swinging / casting a damaging action
 * @param canGrab           Grappler branch + grab gamerule allow grabbing
 * @param canBeatdown       Beatdown branch + beatdown gamerule allow flurries
 * @param canGuard          guard is off cooldown and not already active
 * @param canDodge          dodge is off cooldown and legs are intact
 * @param isBloodNpc        NPC is a Blood-Manipulation user (Piercing Blood)
 * @param isGojoNpc         NPC is a Gojo-type (Six Eyes / Limitless)
 * @param pbReady           Piercing Blood adapter is off cooldown and base logic allows it
 * @param gojoReady         Gojo adapter is off cooldown and base logic allows it
 * @param gojoAdvancedReady Gojo advanced addon branches are enabled and ready
 * @param teleportReady     Gojo tactical teleport is off cooldown / enabled
 * @param gojoInfinityActive Gojo currently has Infinity active
 * @param targetDomainActive the target is holding or building an active Domain Expansion
 * @param targetStrongTechniqueDefense the target has a strong technique defense such as Infinity
 * @param techniqueProfile  catalog data for a base-mod Cursed Technique the brain can time
 * @param ctNpc             NPC has a generic base-mod Cursed Technique the brain can time
 * @param ctReady           base-mod technique lever is off cooldown and logic allows a cast
 * @param techniqueActive   an addon held-technique cast is already running
 * @param busyMartial       NPC is mid grab / beatdown / martial-locked
 * @param committedAction   the stance the NPC committed to last cycle (for hysteresis)
 * @param committedTicksLeft ticks remaining on the committed stance
 */
public record AiContext(
        double distance,
        double selfHpFraction,
        double targetHpFraction,
        double combatTicks,
        int stuckTicks,
        boolean facingTarget,
        boolean targetFacingSelf,
        boolean lineOfSight,
        boolean elite,
        int combatGrade,
        boolean incomingThreat,
        double threatTicksToHit,
        boolean targetAttacking,
        boolean canGrab,
        boolean canBeatdown,
        boolean canGuard,
        boolean canDodge,
        boolean isBloodNpc,
        boolean isGojoNpc,
        boolean pbReady,
        boolean gojoReady,
        boolean gojoAdvancedReady,
        boolean teleportReady,
        boolean gojoInfinityActive,
        boolean targetDomainActive,
        boolean targetStrongTechniqueDefense,
        NpcTechniqueCatalog.Profile techniqueProfile,
        boolean ctNpc,
        boolean ctReady,
        boolean techniqueActive,
        boolean busyMartial,
        AiActionType committedAction,
        int committedTicksLeft) {

    /** Ideal melee band lower bound (blocks). Inside this we prefer melee/grab. */
    public static final double MELEE_BAND = 4.25D;
    /** Range at which ranged techniques become viable (blocks). */
    public static final double RANGED_MIN = 5.0D;
    /** Maximum useful ranged technique distance (blocks). */
    public static final double RANGED_MAX = 42.0D;

    public AiContext {
        if (techniqueProfile == null) {
            techniqueProfile = NpcTechniqueCatalog.NONE;
        }
    }

    /** True when the NPC is being pressured: threatened or a facing enemy actively attacking. */
    public boolean pressured() {
        return incomingThreat || (targetAttacking && targetFacingSelf && distance < 6.0D);
    }

    public boolean targetLowHp() {
        return targetHpFraction <= 0.30D;
    }

    public boolean selfLowHp() {
        return selfHpFraction <= 0.35D;
    }

    public boolean hasCommitment() {
        return committedAction != null && committedAction != AiActionType.IDLE && committedTicksLeft > 0;
    }
}
