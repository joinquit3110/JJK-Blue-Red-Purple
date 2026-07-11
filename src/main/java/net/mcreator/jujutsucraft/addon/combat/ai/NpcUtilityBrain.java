package net.mcreator.jujutsucraft.addon.combat.ai;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Pure utility-scoring combat arbiter for JJC NPCs.
 *
 * <p>The original mod, and the addon's first-pass {@code NpcCombatBrain}, decide combat actions by
 * running many <em>independent</em> random rolls each tick (dodge? guard? cast? grab? beatdown?).
 * Because none of those rolls know what the others decided, the result feels random and
 * incoherent.</p>
 *
 * <p>This class fixes that by scoring every viable action against one shared {@link AiContext} and
 * returning a ranked list. The caller picks the top action and commits to it for a short window
 * (stance hysteresis), so the NPC behaves with intent: defend reliably when threatened, close and
 * pressure when safe, kite when out of melee, and finish low targets. The scorer is deterministic
 * and side-effect free, so it can be unit-tested and dumped by the debug command.</p>
 *
 * <p>Scoring convention: base weights are on a 0-100 scale. Range/readiness/gates act as hard
 * multipliers (a value of 0 removes the action entirely). Situational bonuses add on top. A small
 * deterministic jitter is applied by the caller, not here, to keep this pure.</p>
 */
public final class NpcUtilityBrain {

    private NpcUtilityBrain() {
    }

    /** Actions scoring below this are treated as "not worth doing" and dropped. */
    public static final double VIABILITY_FLOOR = 1.0D;

    /**
     * Bonus added to whatever action the NPC committed to last cycle, so it does not flip-flop
     * between similar-scoring options every few ticks. Only applied while the commitment is live.
     */
    public static final double COMMITMENT_HYSTERESIS = 14.0D;

    /**
     * Scores every candidate action for the given context and returns them ranked best-first.
     * Never returns empty: an IDLE fallback is always present.
     */
    public static List<AiDecision> evaluate(AiContext ctx) {
        List<AiDecision> out = new ArrayList<>();
        if (ctx == null) {
            out.add(AiDecision.of(AiActionType.IDLE, 0.0D, "null context"));
            return AiDecision.ranked(out);
        }

        addDefensive(ctx, out);
        addMelee(ctx, out);
        addRanged(ctx, out);
        addGenericTechnique(ctx, out);
        addMobility(ctx, out);
        addNeutral(ctx, out);

        applyCommitment(ctx, out);

        // Always keep an IDLE floor so ranking never yields nothing.
        out.add(AiDecision.of(AiActionType.IDLE, VIABILITY_FLOOR, "idle fallback"));
        return AiDecision.ranked(out);
    }

    /**
     * Runtime executors can reject the top utility pick for hard live-state reasons not present in
     * the pure context snapshot. Try the picked action first, then the ranked non-idle fallbacks,
     * once per action type, so one blocked cast does not waste the whole decision cycle.
     */
    public static List<AiDecision> executionOrder(List<AiDecision> ranked, AiDecision chosen) {
        List<AiDecision> order = new ArrayList<>();
        Set<AiActionType> seen = EnumSet.noneOf(AiActionType.class);
        addExecutionCandidate(order, seen, chosen);
        if (ranked != null) {
            for (AiDecision decision : ranked) {
                addExecutionCandidate(order, seen, decision);
            }
        }
        return order;
    }

    private static void addExecutionCandidate(List<AiDecision> order, Set<AiActionType> seen,
            AiDecision decision) {
        if (decision == null || decision.action() == AiActionType.IDLE || seen.contains(decision.action())) {
            return;
        }
        seen.add(decision.action());
        order.add(decision);
    }

    // 
    //  DEFENSIVE  - dodge / guard. Scored very high when pressured so defense is reliable,
    //  not a small parallel chance like the old system.
    // 

    private static void addDefensive(AiContext ctx, List<AiDecision> out) {
        // Classify the threat: is it a ranged projectile inbound, or a close melee swing? The two
        // want different answers - i-frame dodge beats fast unblockable projectiles, while a timed
        // guard/parry is the smart answer to a telegraphed melee swing (and lets elites counter).
        boolean projectile = ctx.incomingThreat();
        boolean meleeSwing = ctx.targetAttacking() && ctx.targetFacingSelf() && ctx.distance() < 5.5D;

        double urgency;
        if (projectile) {
            urgency = ctx.threatTicksToHit() <= 4.0D ? 1.0D
                    : ctx.threatTicksToHit() <= 8.0D ? 0.72D : 0.5D;
        } else if (meleeSwing) {
            // Closer swing = more urgent; point-blank is maximum urgency.
            urgency = ctx.distance() < 2.5D ? 0.85D : 0.62D;
        } else {
            return;
        }

        boolean fastProjectile = projectile && ctx.threatTicksToHit() <= 3.0D;
        // A hit coming from outside the NPC's front arc can't be guarded well - must evade.
        boolean unguardable = fastProjectile || (!ctx.facingTarget() && meleeSwing);

        // DODGE
        if (ctx.canDodge()) {
            double score = 52.0D * urgency;
            StringBuilder why = new StringBuilder(projectile ? "dodge proj=" : "dodge melee=").append(fmt(urgency));
            if (projectile) {
                score += 20.0D;
                why.append(" incoming");
                if (fastProjectile) {
                    score += 16.0D;
                    why.append(" fast");
                }
            }
            // Low HP -> evasive, create space rather than trade in guard.
            if (ctx.selfLowHp()) {
                score += 18.0D;
                why.append(" lowHp");
            }
            // Can't guard this one -> dodge is the only real answer.
            if (unguardable) {
                score += 26.0D;
                why.append(" unguardable");
            }
            // Non-parry NPCs lean on dodge for melee too.
            if (meleeSwing && !ctx.elite()) {
                score += 8.0D;
            }
            out.add(AiDecision.of(AiActionType.DODGE, score, why.toString()));
        }

        // GUARD - the smart answer to a telegraphed frontal melee swing, especially for parry-capable
        // elites who turn it into a counter. Weak against fast projectiles and flanking hits.
        if (ctx.canGuard() && !unguardable) {
            double score = 46.0D * urgency;
            StringBuilder why = new StringBuilder(projectile ? "guard proj=" : "guard melee=").append(fmt(urgency));
            if (meleeSwing && ctx.facingTarget()) {
                score += 18.0D;
                why.append(" frontal");
                if (ctx.elite()) {
                    // Parry counter is high value for elites facing a melee swing.
                    score += 20.0D;
                    why.append(" parry");
                }
            }
            // Healthy NPCs are happy to hold ground and guard; hurt ones prefer to dodge out.
            if (!ctx.selfLowHp()) {
                score += 8.0D;
            }
            // Guarding a projectile is a fallback, not ideal - keep it below the dodge for those.
            if (projectile) {
                score -= 14.0D;
            }
            out.add(AiDecision.of(AiActionType.GUARD, score, why.toString()));
        }
    }

    // 
    //  MELEE  - grab / beatdown / basic engage. Prefer close range, escalate with combat time,
    //  missing HP, grade, and low-target finishing.
    // 

    private static void addMelee(AiContext ctx, List<AiDecision> out) {
        double meleeFit = rangeFit(ctx.distance(), 0.0D, AiContext.MELEE_BAND, 1.2D);
        if (meleeFit <= 0.0D || ctx.busyMartial()) {
            return;
        }
        double pressureRamp = combatRamp(ctx.combatTicks());
        double grabRamp = delayedCombatRamp(ctx.combatTicks(), 90.0D, 620.0D);
        double beatdownRamp = delayedCombatRamp(ctx.combatTicks(), 180.0D, 900.0D);

        // Basic physical pressure is the DEFAULT close-range action. It scores solidly so grab and
        // beatdown must earn the right to override it with a real situational reason - they are
        // occasional setups / finishers, not the every-cooldown default they used to be.
        double engageScore = 42.0D * meleeFit + 8.0D * pressureRamp;
        out.add(AiDecision.of(AiActionType.ATTACK_MELEE, engageScore, "basic melee"));

        // GRAB - a setup tool. Only worth interrupting normal pressure for when the fight has been
        // going a while (opening found) or to start a punish. Kept below basic-melee most of the
        // time so it stays occasional; the long martial cooldown (executor) enforces true rarity.
        if (ctx.canGrab() && grabRamp > 0.0D) {
            double score = 6.0D * meleeFit;
            StringBuilder why = new StringBuilder("grab meleeFit=").append(fmt(meleeFit));
            // Reward sustained pressure (target likely conditioned) and point-blank openings.
            score += 20.0D * grabRamp;
            if (ctx.distance() < 2.1D) {
                score += 8.0D;
                why.append(" pointBlank");
            }
            // Do NOT grab a nearly-dead target - just finish it. Grab is setup, not a kill button.
            if (ctx.targetLowHp()) {
                score -= 20.0D;
            }
            // Never grab while being actively pressured - that is a defensive moment, not a setup.
            if (ctx.pressured()) {
                score -= 24.0D;
            }
            score += 2.0D * ctx.combatGrade();
            out.add(AiDecision.of(AiActionType.GRAB, score, why.toString()));
        }

        // BEATDOWN - the flashy long flurry. Reserved almost entirely as a FINISHER on a low target,
        // or an occasional punish deep into a drawn-out fight. Otherwise it stays well below basic
        // melee so it does not spam.
        if (ctx.canBeatdown() && beatdownRamp > 0.0D) {
            double score = 4.0D * meleeFit;
            StringBuilder why = new StringBuilder("beatdown meleeFit=").append(fmt(meleeFit));
            if (ctx.targetLowHp()) {
                score += 40.0D;
                why.append(" FINISHER");
            }
            // Only late-fight punish, and only a modest push - basic melee still usually wins.
            score += 18.0D * beatdownRamp;
            if (ctx.distance() < 2.1D) {
                score += 6.0D;
            }
            // Being pressured? Defend, don't commit to a long animation.
            if (ctx.pressured()) {
                score -= 30.0D;
            }
            score += 2.0D * ctx.combatGrade();
            out.add(AiDecision.of(AiActionType.BEATDOWN, score, why.toString()));
        }
    }

    // 
    //  RANGED  - Piercing Blood / Gojo Blue-Red-Purple. Favored at mid range and when the NPC
    //  wants to keep distance.
    // 

    private static void addRanged(AiContext ctx, List<AiDecision> out) {
        if (ctx.techniqueActive() || ctx.busyMartial()) {
            return;
        }
        double rangedFit = rangeFit(ctx.distance(), AiContext.RANGED_MIN, AiContext.RANGED_MAX, 6.0D);
        boolean farBonus = ctx.distance() > 12.0D;

        boolean bloodCanStage = ctx.lineOfSight() || (ctx.stuckTicks() > 5 && ctx.distance() > AiContext.RANGED_MIN);
        if (ctx.isBloodNpc() && ctx.pbReady() && rangedFit > 0.0D && bloodCanStage) {
            double score = 40.0D * rangedFit;
            StringBuilder why = new StringBuilder("rangedFit=").append(fmt(rangedFit));
            if (farBonus) {
                score += 14.0D;
                why.append(" far");
            }
            if (!ctx.lineOfSight()) {
                score -= 8.0D;
                why.append(" noLos");
            }
            if (ctx.selfLowHp()) {
                // Kite when hurt.
                score += 10.0D;
                why.append(" kite");
            }
            out.add(AiDecision.of(AiActionType.PIERCING_BLOOD, score, why.toString()));
        }

        if (ctx.isGojoNpc() && ctx.gojoReady()) {
            // Close-range Blue Punch competes with melee.
            if (ctx.distance() < 5.0D) {
                out.add(AiDecision.of(AiActionType.GOJO_BLUE_PUNCH,
                        34.0D + 6.0D * combatRamp(ctx.combatTicks()), "gojo close"));
            }
            if (rangedFit > 0.0D && ctx.lineOfSight()) {
                double base = 38.0D * rangedFit;
                if (ctx.gojoAdvancedReady()) {
                    if (ctx.selfLowHp() && ctx.gojoInfinityActive() && !ctx.targetLowHp()) {
                        double nuke = 88.0D + 8.0D * combatRamp(ctx.combatTicks());
                        out.add(AiDecision.of(AiActionType.GOJO_PURPLE_NUKE, nuke, "gojo lowHp infinity nuke"));
                    }
                    double advancedRamp = delayedCombatRamp(ctx.combatTicks(), 120.0D, 540.0D);
                    boolean emergencyAdvanced = ctx.pressured() || ctx.targetStrongTechniqueDefense();
                    if (ctx.distance() >= 6.0D && ctx.distance() <= 32.0D
                            && (advancedRamp > 0.0D || emergencyAdvanced)) {
                        double blueFull = base + 8.0D + 20.0D * advancedRamp;
                        if (ctx.pressured()) {
                            blueFull += 6.0D;
                        }
                        if (ctx.targetStrongTechniqueDefense()) {
                            blueFull += 5.0D;
                        }
                        out.add(AiDecision.of(AiActionType.GOJO_BLUE_FULL_CONTROL, blueFull, "gojo full blue control"));
                    }
                    if (ctx.distance() >= 4.0D && ctx.distance() <= 18.0D
                            && (advancedRamp > 0.0D || ctx.targetLowHp() || ctx.targetStrongTechniqueDefense())) {
                        double redFull = base + 6.0D + 16.0D * advancedRamp + (ctx.targetLowHp() ? 12.0D : 0.0D);
                        if (ctx.targetStrongTechniqueDefense()) {
                            redFull += 8.0D;
                        }
                        out.add(AiDecision.of(AiActionType.GOJO_RED_FULL_TP, redFull, "gojo full red tp"));
                    }
                }
                out.add(AiDecision.of(AiActionType.GOJO_RED, base + (farBonus ? 6.0D : 10.0D), "gojo red"));
                out.add(AiDecision.of(AiActionType.GOJO_BLUE, base + (farBonus ? 10.0D : 4.0D), "gojo blue"));
                // Hollow Purple: heavy, favored when combat has dragged on or target is durable.
                double purple = 30.0D * rangedFit + 10.0D * combatRamp(ctx.combatTicks());
                if (!ctx.targetLowHp()) {
                    purple += 8.0D;
                }
                out.add(AiDecision.of(AiActionType.GOJO_PURPLE, purple, "gojo purple"));
            }
            // Domain: clash/stalemate answer. Do not spend it just because an ordinary projectile is
            // inbound; the defensive layer should handle that.
            boolean lateStalemate = ctx.combatTicks() > 520.0D;
            boolean antiDefenseStalemate = ctx.targetStrongTechniqueDefense() && ctx.combatTicks() > 220.0D;
            if (ctx.targetDomainActive() || lateStalemate || antiDefenseStalemate) {
                double domain = 28.0D + 18.0D * combatRamp(ctx.combatTicks());
                StringBuilder why = new StringBuilder("gojo domain");
                if (ctx.targetDomainActive()) {
                    domain += 46.0D;
                    why.append(" clash");
                }
                if (antiDefenseStalemate) {
                    domain += 30.0D;
                    why.append(" antiDefense");
                }
                if (ctx.selfLowHp()) {
                    domain += 8.0D;
                    why.append(" desperate");
                }
                out.add(AiDecision.of(AiActionType.GOJO_DOMAIN, domain, why.toString()));
            }
        }
    }

    // 
    //  GENERIC TECHNIQUE  - for base-mod AI procedures that actually read UseCursedTechnique
    //  (currently Jogo/Dagon/Uraume), the utility brain decides WHEN to request a cast and leaves the
    //  concrete move choice to the original hand-authored AI. Other CT NPCs need dedicated adapters
    //  or keep their original AI, otherwise the request flag would be ignored.
    // 

    private static void addGenericTechnique(AiContext ctx, List<AiDecision> out) {
        if (!ctx.ctNpc() || !ctx.ctReady() || ctx.techniqueActive() || ctx.busyMartial()) {
            return;
        }
        NpcTechniqueCatalog.Profile profile = ctx.techniqueProfile();
        if (profile == null || !profile.present()) {
            return;
        }
        // Techniques are the NPC's main offense. Viable across a broad band; the base move table
        // sorts out which concrete move fits the actual distance.
        double fit = profile.rangeFit(ctx.distance());
        if (fit <= 0.0D) {
            return;
        }
        double score = profile.baseScore() * fit;
        StringBuilder why = new StringBuilder("ct=").append(profile.key())
                .append(" fit=").append(fmt(fit));
        // Escalate as the fight drags on - matches the base design where big moves gate on cnt_target.
        score += profile.combatRampBonus() * combatRamp(ctx.combatTicks());
        // Finish low targets.
        if (ctx.targetLowHp()) {
            score += profile.lowTargetBonus();
            why.append(" finisher");
        }
        // Kite / answer pressure with a technique when a threat is inbound at range.
        if (ctx.incomingThreat() && ctx.distance() > AiContext.MELEE_BAND) {
            score += profile.pressureBonus();
            why.append(" counterZone");
        }
        if (ctx.selfLowHp() && ctx.distance() > AiContext.MELEE_BAND) {
            score += profile.selfLowHpBonus();
            why.append(" kite");
        }
        if (ctx.targetStrongTechniqueDefense()) {
            score += profile.antiDefenseBonus();
            why.append(" antiDefense");
        }
        if (profile.style() == NpcTechniqueCatalog.Style.LOCKDOWN
                && ctx.targetAttacking() && ctx.distance() <= profile.maxRange()) {
            score += 8.0D;
            why.append(" punishCast");
        }
        if (profile.style() == NpcTechniqueCatalog.Style.AREA_CONTROL && ctx.combatTicks() > 360.0D) {
            score += 6.0D;
            why.append(" control");
        }
        if (profile.domainEscalates() && ctx.combatTicks() > 520.0D) {
            score += 7.0D;
            why.append(" domainThreat");
        }
        // Prefer techniques a bit more at range where melee cannot reach.
        if (ctx.distance() > AiContext.MELEE_BAND) {
            score += 8.0D;
        }
        if (ctx.elite()) {
            score += profile.eliteBonus();
        }
        score += 3.0D * ctx.combatGrade();
        out.add(AiDecision.of(AiActionType.GENERIC_TECHNIQUE, score, why.toString()));
    }

    // 
    //  MOBILITY  - Gojo tactical teleport for spacing / unstuck.
    // 

    private static void addMobility(AiContext ctx, List<AiDecision> out) {
        if (!ctx.isGojoNpc() || !ctx.teleportReady() || ctx.techniqueActive() || ctx.busyMartial()) {
            return;
        }
        boolean spacingBad = ctx.distance() < 2.35D || ctx.distance() > 17.0D;
        boolean stuck = ctx.stuckTicks() > 5;
        if (!spacingBad && !stuck) {
            return;
        }
        double score = 20.0D;
        StringBuilder why = new StringBuilder("teleport");
        if (stuck) {
            score += 30.0D;
            why.append(" stuck");
        }
        if (spacingBad) {
            score += 16.0D;
            why.append(" spacing");
        }
        if (ctx.incomingThreat()) {
            score += 10.0D;
            why.append(" escape");
        }
        out.add(AiDecision.of(AiActionType.GOJO_TELEPORT, score, why.toString()));
    }

    // 
    //  NEUTRAL  - engage / reposition footwork. Low scores; they win only when nothing better fits.
    // 

    private static void addNeutral(AiContext ctx, List<AiDecision> out) {
        if (ctx.busyMartial() || ctx.techniqueActive()) {
            return;
        }
        if (ctx.distance() > AiContext.MELEE_BAND) {
            double score = 12.0D + 8.0D * Math.min(1.0D, (ctx.distance() - AiContext.MELEE_BAND) / 12.0D);
            if (!ctx.lineOfSight()) {
                score += 6.0D;
            }
            out.add(AiDecision.of(AiActionType.ENGAGE, score, "close gap"));
        }
        if (ctx.pressured() && ctx.selfLowHp()) {
            double score = 22.0D;
            StringBuilder why = new StringBuilder("retreat lowHp");
            if (ctx.incomingThreat()) {
                score += 6.0D;
                why.append(" incoming");
            }
            if (ctx.distance() < AiContext.MELEE_BAND) {
                score += 8.0D;
                why.append(" close");
            }
            if (!ctx.lineOfSight()) {
                score += 3.0D;
                why.append(" breakLos");
            }
            out.add(AiDecision.of(AiActionType.REPOSITION, score, why.toString()));
        }
    }

    // 

    private static void applyCommitment(AiContext ctx, List<AiDecision> out) {
        if (!ctx.hasCommitment()) {
            return;
        }
        // Defensive reactions override commitment: if a real threat is inbound, don't stay locked
        // into an offensive stance.
        if (ctx.incomingThreat() && ctx.committedAction() != null && ctx.committedAction().isOffensive()) {
            return;
        }
        for (int i = 0; i < out.size(); i++) {
            AiDecision d = out.get(i);
            if (d.action() == ctx.committedAction()) {
                out.set(i, AiDecision.of(d.action(), d.score() + COMMITMENT_HYSTERESIS,
                        d.reason() + " +commit"));
            }
        }
    }

    /**
     * Triangular range-fit multiplier in {@code [0,1]}. Full weight inside {@code [min,max]},
     * feathering to 0 across a {@code falloff}-block band on each side.
     */
    static double rangeFit(double distance, double min, double max, double falloff) {
        if (distance < min - falloff || distance > max + falloff) {
            return 0.0D;
        }
        if (distance >= min && distance <= max) {
            return 1.0D;
        }
        if (distance < min) {
            return clamp01((distance - (min - falloff)) / falloff);
        }
        return clamp01(((max + falloff) - distance) / falloff);
    }

    /** Ramps 0 -> 1 as combat drags on, so NPCs escalate instead of opening with heavy moves. */
    static double combatRamp(double combatTicks) {
        if (combatTicks <= 0.0D) {
            return 0.0D;
        }
        return clamp01(combatTicks / 600.0D);
    }

    /** Delayed ramp used for rare martial commitments so fights do not open with grabs/beatdowns. */
    static double delayedCombatRamp(double combatTicks, double startTick, double fullTick) {
        if (combatTicks <= startTick) {
            return 0.0D;
        }
        if (fullTick <= startTick) {
            return 1.0D;
        }
        return clamp01((combatTicks - startTick) / (fullTick - startTick));
    }

    private static double clamp01(double v) {
        return v < 0.0D ? 0.0D : Math.min(1.0D, v);
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
