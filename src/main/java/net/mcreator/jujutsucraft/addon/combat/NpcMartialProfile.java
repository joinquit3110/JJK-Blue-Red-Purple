package net.mcreator.jujutsucraft.addon.combat;

import java.util.Locale;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.registries.ForgeRegistries;
import net.mcreator.jujutsucraft.addon.combat.ai.NpcTechniqueCatalog;
import net.mcreator.jujutsucraft.procedures.GetEntityFromUUIDProcedure;

public final class NpcMartialProfile {
    private static final int SKILL_GOJO_BLUE = 206;
    private static final int SKILL_GOJO_RED = 207;
    private static final int GOJO_BLUE_ROUTE_CROUCH_BUFFER_TICKS = 12;
    private static final int GOJO_RED_ROUTE_CROUCH_BUFFER_TICKS = 12;

    private NpcMartialProfile() {
    }

    static int levelFor(boolean profileFloorsEnabled, boolean eliteMaxMartial,
                        boolean eliteBoss, boolean elite, int combatGrade) {
        if (!profileFloorsEnabled) {
            return 0;
        }
        if (eliteMaxMartial && eliteBoss) {
            return MartialSkills.MAX_LEVEL;
        }
        int grade = Math.max(0, combatGrade);
        if ((eliteMaxMartial && elite) || grade >= 3) {
            return 4;
        }
        if (grade >= 2) {
            return 3;
        }
        if (grade >= 1) {
            return 2;
        }
        return 1;
    }

    static int levelForSkill(MartialSkills.Skill skill, boolean profileFloorsEnabled, boolean eliteMaxMartial,
                             boolean eliteBoss, boolean elite, int combatGrade) {
        if (skill == null || !profileFloorsEnabled) {
            return 0;
        }
        int baseLevel = levelFor(true, eliteMaxMartial, eliteBoss, elite, combatGrade);
        if (baseLevel <= 0 || baseLevel >= 4) {
            return baseLevel;
        }
        int grade = Math.max(0, combatGrade);
        return switch (skill) {
            case GRAPPLER -> {
                if (grade >= 2) {
                    yield Math.max(1, baseLevel - 1);
                }
                yield grade >= 1 ? 1 : 0;
            }
            case BEATDOWN -> grade >= 2 ? 1 : 0;
            default -> baseLevel;
        };
    }

    static boolean npcGrabRouteUnlocked(int grapplerLevel, int hitCount) {
        return grapplerLevel >= 1 && hitCount >= ComboConstants.GRAB_REQUIRED_HITS;
    }

    static boolean npcBeatdownRouteUnlocked(int beatdownLevel, int hitCount, int fullThreshold) {
        return beatdownLevel >= 1 && hitCount >= Math.max(ComboConstants.GRAB_REQUIRED_HITS, fullThreshold);
    }

    static boolean shouldPreserveForcedHostileTarget(double skill, double cntTarget,
                                                     boolean attackerForced, boolean targetForced) {
        return skill > -999.0D && cntTarget > 6.0D && attackerForced && targetForced;
    }

    static boolean shouldClearOwnedForcedTargetUuid(String currentTargetUuid, String forcedTargetUuid) {
        return forcedTargetUuid != null && !forcedTargetUuid.isBlank()
                && forcedTargetUuid.equals(currentTargetUuid);
    }

    static int dodgeIframeTicks(int reflexLevel, int combatGrade, boolean elite, int configuredMaxIframeTicks) {
        int level = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, reflexLevel));
        int configured = Math.max(0, configuredMaxIframeTicks);
        if (level <= 0 || configured <= 0) {
            return 0;
        }

        int base = DodgeSystem.playerDodgeIframeTicks(level, configured);
        int grade = Math.max(0, combatGrade);
        int gradeBonus = grade >= 4 ? 2 : (grade >= 2 ? 1 : 0);
        int eliteBonus = elite ? (level >= MartialSkills.MAX_LEVEL ? 2 : 1) : 0;
        int cap = elite && level >= MartialSkills.MAX_LEVEL
                ? Math.min(Math.max(configured, configured + 2), 12)
                : configured;
        return Math.max(1, Math.min(cap, base + gradeBonus + eliteBonus));
    }

    static int defenseCooldownTicks(int configuredCooldownTicks, int combatGrade, boolean elite,
                                    boolean eliteBoss, int dodgeReflexLevel, int dodgeConditioningLevel) {
        int configured = Math.max(0, configuredCooldownTicks);
        int grade = Math.max(0, combatGrade);
        boolean maxMartialDodge = dodgeReflexLevel >= MartialSkills.MAX_LEVEL
                || dodgeConditioningLevel >= MartialSkills.MAX_LEVEL;
        if (configured >= 80) {
            return configured;
        }

        int adjustment;
        int floor;
        if (eliteBoss || maxMartialDodge) {
            adjustment = -6;
            floor = 18;
        } else if (elite || grade >= 3) {
            adjustment = -4;
            floor = 20;
        } else if (grade >= 2) {
            adjustment = 2;
            floor = 24;
        } else if (grade >= 1) {
            adjustment = 6;
            floor = 28;
        } else {
            adjustment = 10;
            floor = 34;
        }
        return Math.max(floor, configured + adjustment);
    }

    static boolean shouldForceNpcDomainCounter(int neutralizationAmplifier, int neutralizationDurationTicks,
                                               boolean unstable, boolean hasOwnDomain,
                                               boolean simpleDomainActive, boolean fallingBlossomActive,
                                               boolean simpleDomainCooldown, boolean canSimpleDomain,
                                               boolean canFallingBlossom, boolean skillIdle,
                                               boolean techniqueActive, boolean busy) {
        if (neutralizationAmplifier <= 0 || neutralizationDurationTicks < 5) {
            return false;
        }
        if ((neutralizationAmplifier == 37 && unstable) || neutralizationAmplifier == 39) {
            return false;
        }
        if (hasOwnDomain || simpleDomainActive || fallingBlossomActive) {
            return false;
        }
        if (!skillIdle || techniqueActive || busy) {
            return false;
        }
        if (canFallingBlossom) {
            return true;
        }
        return canSimpleDomain && !simpleDomainCooldown;
    }

    static int npcDomainDefenseRecheckTicks(int combatGrade, boolean elite) {
        int grade = Math.max(0, combatGrade);
        if (elite || grade >= 3) {
            return 6;
        }
        if (grade >= 2) {
            return 8;
        }
        if (grade >= 1) {
            return 10;
        }
        return 12;
    }

    static boolean shouldForceNpcEmergencyRct(double healthFraction, double distance, boolean targetThreatening,
                                              double combatTicks, boolean canUseRct, boolean cursedSpirit,
                                              boolean hasRct, boolean pressingRct, boolean skillIdle,
                                              boolean techniqueActive, boolean busy, boolean suppressed,
                                              boolean reverseLimitAvailable) {
        if (!canUseRct || cursedSpirit || hasRct || pressingRct || !skillIdle
                || techniqueActive || busy || suppressed || !reverseLimitAvailable) {
            return false;
        }
        if (Double.isNaN(healthFraction) || healthFraction <= 0.0D || healthFraction >= 0.52D) {
            return false;
        }
        if (combatTicks < 20.0D && healthFraction > 0.24D) {
            return false;
        }
        boolean closeThreat = targetThreatening && distance < 4.5D;
        double threshold = closeThreat ? 0.28D : 0.42D;
        return healthFraction <= threshold;
    }

    static int npcEmergencyRctRecheckTicks(int combatGrade, boolean elite) {
        int grade = Math.max(0, combatGrade);
        if (elite || grade >= 3) {
            return 12;
        }
        if (grade >= 1) {
            return 16;
        }
        return 22;
    }

    static boolean shouldForceNpcSupportOutputRct(double healthFraction, double targetDistance,
                                                  boolean targetThreatening, boolean canUseRct,
                                                  boolean canOutputRct, boolean cursedSpirit,
                                                  boolean hasRct, boolean pressingRct, boolean skillIdle,
                                                  boolean techniqueActive, boolean busy, boolean suppressed,
                                                  boolean reverseLimitAvailable, boolean baseOutputWindow) {
        if (!canUseRct || !canOutputRct || cursedSpirit || hasRct || pressingRct || !skillIdle
                || techniqueActive || busy || suppressed || !reverseLimitAvailable || !baseOutputWindow) {
            return false;
        }
        if (Double.isNaN(healthFraction) || healthFraction <= 0.0D || healthFraction < 0.58D) {
            return false;
        }
        return !targetThreatening || targetDistance >= 6.0D;
    }

    static int npcSupportOutputRctRecheckTicks(int combatGrade, boolean elite) {
        int grade = Math.max(0, combatGrade);
        if (elite || grade >= 3) {
            return 16;
        }
        if (grade >= 1) {
            return 22;
        }
        return 30;
    }

    static double outputRctSupportTargetScore(double distanceSqr, double targetHealthFraction,
                                              boolean injuredAlly, boolean cursedEnemy) {
        if ((!injuredAlly && !cursedEnemy) || distanceSqr < 0.0D || distanceSqr > 2.8D * 2.8D) {
            return Double.NEGATIVE_INFINITY;
        }
        double distance = Math.sqrt(Math.max(0.0D, distanceSqr));
        double closeness = Math.max(0.0D, 1.0D - distance / 2.8D);
        double score = 18.0D + 18.0D * closeness;
        if (injuredAlly) {
            double missingHealth = 1.0D - Math.max(0.0D, Math.min(1.0D, targetHealthFraction));
            score += 18.0D + 28.0D * missingHealth;
        }
        if (cursedEnemy) {
            score += 12.0D;
        }
        return score;
    }

    static boolean shouldSwitchToRecentAttacker(int ticksSinceHurt, boolean hasCurrentTarget,
                                                  double currentDistanceSqr, double attackerDistanceSqr,
                                                  boolean currentLineOfSight, boolean attackerLineOfSight,
                                                  double currentCombatTicks) {
        if (ticksSinceHurt < 0 || ticksSinceHurt > 80) {
            return false;
        }
        if (attackerDistanceSqr > 32.0D * 32.0D) {
            return false;
        }
        if (!hasCurrentTarget) {
            return true;
        }
        if (attackerDistanceSqr <= 4.0D * 4.0D && currentDistanceSqr > 6.0D * 6.0D) {
            return true;
        }
        if (attackerLineOfSight && !currentLineOfSight && attackerDistanceSqr <= 18.0D * 18.0D) {
            return true;
        }
        double ratio = currentCombatTicks > 100.0D ? 0.45D : 0.65D;
        return attackerDistanceSqr < currentDistanceSqr * ratio;
    }

    static int npcTargetScanRecheckTicks(int combatGrade, boolean elite) {
        int grade = Math.max(0, combatGrade);
        if (elite || grade >= 3) {
            return 12;
        }
        if (grade >= 1) {
            return 16;
        }
        return 20;
    }

    static int npcAllyAssistRecheckTicks(int combatGrade, boolean elite) {
        int grade = Math.max(0, combatGrade);
        if (elite || grade >= 3) {
            return 14;
        }
        if (grade >= 1) {
            return 18;
        }
        return 24;
    }

    static double targetPriorityScore(double distanceSqr, boolean lineOfSight, boolean targetAttacking,
                                      boolean targetLowHp, boolean selfLowHp) {
        if (distanceSqr < 0.0D || distanceSqr > 32.0D * 32.0D) {
            return Double.NEGATIVE_INFINITY;
        }
        double distance = Math.sqrt(Math.max(0.0D, distanceSqr));
        double proximity = Math.max(0.0D, 1.0D - distance / 32.0D);
        double score = 16.0D + 44.0D * proximity;
        score += lineOfSight ? 18.0D : -8.0D;
        if (targetAttacking) {
            score += 16.0D;
        }
        if (targetLowHp) {
            score += 8.0D;
        }
        if (selfLowHp && distance <= 6.0D) {
            score += 10.0D;
        }
        if (distance <= 3.0D) {
            score += 8.0D;
        }
        return score;
    }

    static boolean shouldSwitchToPriorityTarget(boolean hasCurrentTarget, double currentScore,
                                                double candidateScore, double currentCombatTicks) {
        if (Double.isNaN(candidateScore) || candidateScore <= 0.0D) {
            return false;
        }
        if (!hasCurrentTarget || Double.isInfinite(currentScore)) {
            return true;
        }
        double margin = currentCombatTicks > 100.0D ? 18.0D : 12.0D;
        return candidateScore >= currentScore + margin;
    }

    static double allyAssistTargetScore(double baseTargetScore, double allyDistanceSqr,
                                        boolean allyLowHp, boolean targetThreatensAlly) {
        if (Double.isNaN(baseTargetScore) || Double.isInfinite(baseTargetScore)
                || allyDistanceSqr < 0.0D || allyDistanceSqr > 24.0D * 24.0D) {
            return Double.NEGATIVE_INFINITY;
        }
        double allyDistance = Math.sqrt(Math.max(0.0D, allyDistanceSqr));
        double closeness = Math.max(0.0D, 1.0D - allyDistance / 24.0D);
        double score = baseTargetScore + 6.0D + 12.0D * closeness;
        if (targetThreatensAlly) {
            score += 10.0D;
        }
        if (allyLowHp) {
            score += 8.0D;
        }
        return score;
    }

    static boolean shouldSwitchToAllyAssistTarget(boolean hasCurrentTarget, double currentScore,
                                                  double allyAssistScore, double currentCombatTicks) {
        if (Double.isNaN(allyAssistScore) || allyAssistScore <= 0.0D) {
            return false;
        }
        if (!hasCurrentTarget || Double.isInfinite(currentScore)) {
            return true;
        }
        double margin = currentCombatTicks > 100.0D ? 16.0D : 10.0D;
        return allyAssistScore >= currentScore + margin;
    }

    static boolean shouldUseStuckRecoveryImpulse(int stuckTicks, double distance, boolean onGround) {
        return onGround && stuckTicks >= 10 && distance > 2.2D;
    }

    static double stuckRecoveryHorizontalImpulse(int stuckTicks, boolean elite) {
        if (stuckTicks < 10) {
            return 0.0D;
        }
        double base = elite ? 0.36D : 0.30D;
        double cap = elite ? 0.58D : 0.48D;
        double extra = Math.min(0.16D, Math.max(0, stuckTicks - 10) * 0.012D);
        return Math.min(cap, base + extra);
    }

    static boolean eliteProjectileParryProfile(boolean elite, int guardRefinementLevel) {
        return elite && MartialSkills.parryUnlocked(guardRefinementLevel);
    }

    static int projectileGuardPreferenceChance(boolean eliteProjectileParry, double ticksToImpact) {
        boolean fastThreat = ticksToImpact <= 5.0D;
        if (!eliteProjectileParry && !fastThreat) {
            return 0;
        }
        return eliteProjectileParry ? 68 : 38;
    }

    static int decisionChance(int configuredChance, int combatGrade, boolean elite, int bonus, int cap) {
        int configured = Math.max(0, Math.min(100, configuredChance));
        int gradeBonus = 8 * Math.max(0, combatGrade);
        if (elite) {
            gradeBonus = Math.max(gradeBonus, 28);
        }
        return Math.max(0, Math.min(Math.max(0, cap), configured + gradeBonus + Math.max(0, bonus)));
    }

    static int defenseReactionChance(int configuredChance, int combatGrade, boolean elite,
                                     boolean eliteBoss, int bonus, int cap) {
        int configured = Math.max(0, Math.min(100, configuredChance));
        int grade = Math.max(0, combatGrade);
        int gradeBonus = 7 * grade;
        int defenseBias = 8;
        int safeCap;
        if (eliteBoss) {
            gradeBonus = Math.max(gradeBonus, 30);
            safeCap = Math.max(0, cap);
        } else if (elite || grade >= 3) {
            gradeBonus = Math.max(gradeBonus, 22);
            safeCap = Math.min(Math.max(0, cap), 92);
        } else if (grade >= 2) {
            safeCap = Math.min(Math.max(0, cap), 82);
        } else if (grade >= 1) {
            safeCap = Math.min(Math.max(0, cap), 70);
        } else {
            safeCap = Math.min(Math.max(0, cap), 58);
        }
        return Math.max(0, Math.min(safeCap, configured + defenseBias + gradeBonus + Math.max(0, bonus)));
    }

    static int piercingBloodCrouchChance(int configuredChance, double distance, boolean lineOfSight,
                                         boolean targetLowHp, boolean selfLowHp, boolean targetAttacking,
                                         int combatGrade, boolean elite, int stuckTicks) {
        int chance = Math.max(0, Math.min(100, configuredChance));

        if (distance < 6.0D) {
            chance -= 35;
        } else if (distance < 9.0D) {
            chance -= 18;
        } else if (distance <= 18.0D) {
            chance += 10;
        } else if (distance > 30.0D) {
            chance -= 24;
        } else if (distance > 22.0D) {
            chance -= 10;
        }

        if (!lineOfSight) {
            chance += 24;
        }
        if (targetLowHp) {
            chance += 10;
        }
        if (selfLowHp) {
            chance -= 14;
        }
        if (targetAttacking && distance < 12.0D) {
            chance -= 12;
        }
        if (stuckTicks > 5) {
            chance += 8;
        }
        int grade = Math.max(0, combatGrade);
        chance += Math.min(12, grade * 3);
        if (elite) {
            chance += 6;
        }

        return Math.max(5, Math.min(88, chance));
    }

    static int piercingBloodDecisionChance(int baseChance, double distance, boolean lineOfSight,
                                           boolean targetLowHp, boolean selfLowHp, boolean targetAttacking,
                                           int combatGrade, boolean elite, int stuckTicks) {
        int bonus = 0;
        if (targetLowHp) {
            bonus += 5;
        }
        if (selfLowHp) {
            bonus += 5;
        }
        if (stuckTicks > 5) {
            bonus += 8;
        }
        int chance = decisionChance(baseChance, combatGrade, elite, bonus, 82);
        if (distance < 7.0D) {
            chance -= 8;
        }
        if (targetAttacking && distance < 10.0D) {
            chance -= 6;
        }
        if (!lineOfSight && stuckTicks <= 5) {
            chance -= 8;
        }
        return Math.max(0, Math.min(82, chance));
    }

    static int piercingBloodHoldTicks(int configuredHoldTicks, boolean crouch, boolean reworkEnabled,
                                      int crouchMaxChargeTicks) {
        return piercingBloodHoldTicks(configuredHoldTicks, crouch, reworkEnabled, crouchMaxChargeTicks,
                14.0D, true, false, false, false, 0, false, 0);
    }

    static int piercingBloodHoldTicks(int configuredHoldTicks, boolean crouch, boolean reworkEnabled,
                                      int maxChargeTicks, double distance, boolean lineOfSight,
                                      boolean targetLowHp, boolean selfLowHp, boolean targetAttacking,
                                      int combatGrade, boolean elite, int stuckTicks) {
        int hold = Math.max(1, configuredHoldTicks);
        if (!reworkEnabled) {
            return hold;
        }
        int maxCharge = Math.max(1, maxChargeTicks);
        if (!crouch) {
            int sustain = Math.max(16, Math.min(60, hold / 2));
            if (targetLowHp) {
                sustain += 8;
            }
            if (selfLowHp) {
                sustain -= 6;
            }
            if (targetAttacking && distance < 10.0D) {
                sustain -= 10;
            }
            if (elite || combatGrade >= 3) {
                sustain += 6;
            }
            return maxCharge + Math.max(10, sustain);
        }

        double fraction = piercingBloodCrouchChargeFraction(distance, lineOfSight, targetLowHp,
                selfLowHp, targetAttacking, combatGrade, elite, stuckTicks);
        return Math.max(1, Math.min(maxCharge, (int) Math.round(maxCharge * fraction)));
    }

    static double piercingBloodCrouchChargeFraction(double distance, boolean lineOfSight,
                                                    boolean targetLowHp, boolean selfLowHp,
                                                    boolean targetAttacking, int combatGrade,
                                                    boolean elite, int stuckTicks) {
        double fraction;
        if (distance < 6.0D) {
            fraction = 0.22D;
        } else if (distance < 9.0D) {
            fraction = 0.36D;
        } else if (distance <= 18.0D) {
            fraction = 0.58D;
        } else if (distance <= 28.0D) {
            fraction = 0.48D;
        } else {
            fraction = 0.34D;
        }

        if (!lineOfSight) {
            fraction += 0.24D;
        }
        if (targetLowHp) {
            fraction += 0.10D;
        }
        if (selfLowHp) {
            fraction -= 0.14D;
        }
        if (targetAttacking && distance < 12.0D) {
            fraction -= 0.16D;
        }
        if (stuckTicks > 5) {
            fraction += 0.10D;
        }
        fraction += Math.min(0.10D, Math.max(0, combatGrade) * 0.025D);
        if (elite) {
            fraction += 0.08D;
        }

        return Math.max(0.14D, Math.min(1.0D, fraction));
    }

    static boolean activeSkillDamageThreat(CompoundTag data) {
        return activeSkillDamageThreat(data, Long.MIN_VALUE);
    }

    static boolean activeSkillDamageThreat(CompoundTag data, long tick) {
        return data != null
                && data.getDouble("skill") != 0.0D
                && data.getDouble("Damage") > 0.0D
                && committedSkillHitActive(data, tick);
    }

    static boolean physicalAttackThreat(CompoundTag data, boolean recentPhysicalAttack) {
        return physicalAttackThreat(data, recentPhysicalAttack, Long.MIN_VALUE);
    }

    static boolean physicalAttackThreat(CompoundTag data, boolean recentPhysicalAttack, long tick) {
        if (data == null) {
            return false;
        }
        if (isHeldChargeStartup(data, tick)) {
            return false;
        }
        if (isBasePhysicalChargeStartup(data, tick)) {
            return false;
        }
        return data.getBoolean("attack") || recentPhysicalAttack;
    }

    public static boolean isHeldChargeStartup(CompoundTag data) {
        return isHeldChargeStartup(data, Long.MIN_VALUE);
    }

    public static boolean isHeldChargeStartup(CompoundTag data, long tick) {
        return data != null
                && data.getDouble("skill") != 0.0D
                && !committedSkillHitActive(data, tick);
    }

    public static boolean isUncommittedStartup(CompoundTag data) {
        return isUncommittedStartup(data, Long.MIN_VALUE);
    }

    public static boolean isUncommittedStartup(CompoundTag data, long tick) {
        return isHeldChargeStartup(data, tick) || isBasePhysicalChargeStartup(data, tick);
    }

    public static boolean shouldSuppressBaseAiDefenseForUncommittedTarget(CompoundTag targetData, long tick) {
        if (!isUncommittedStartup(targetData, tick)) {
            return false;
        }
        return !activeSkillDamageThreat(targetData, tick)
                && !physicalAttackThreat(targetData, false, tick);
    }

    public static boolean isBaseAiDefenseCounterKey(String key) {
        return "cnt_guard".equals(key) || "cnt_backstep".equals(key);
    }

    public static boolean isBaseAiFlyingEvasionMode(String key, double value) {
        return "mode_fly".equals(key) && value < 0.0D;
    }

    public static boolean shouldSuppressNpcDefenseActionAgainstTarget(Entity self) {
        if (self == null) {
            return false;
        }
        if (shouldSuppressKnownDefenseTarget(self, self instanceof Mob mob ? mob.getTarget() : null)) {
            return true;
        }
        if (shouldSuppressKnownDefenseTarget(self, resolveTargetUuid(self))) {
            return true;
        }
        if (self instanceof LivingEntity living
                && shouldSuppressKnownDefenseTarget(self, living.getLastHurtByMob())) {
            return true;
        }
        return false;
    }

    public static boolean shouldSuppressProjectileReactionForSelfTarget(Entity self, Entity projectile) {
        if (self == null || projectile == null || projectile == self) {
            return false;
        }
        if (shouldSuppressProjectileReactionForKnownTarget(projectile,
                self instanceof Mob mob ? mob.getTarget() : null)) {
            return true;
        }
        if (shouldSuppressProjectileReactionForKnownTarget(projectile, resolveTargetUuid(self))) {
            return true;
        }
        if (self instanceof LivingEntity living
                && shouldSuppressProjectileReactionForKnownTarget(projectile, living.getLastHurtByMob())) {
            return true;
        }
        return false;
    }

    public static boolean shouldSuppressCandidateReactionDuringTargetStartup(Entity self, Entity candidate) {
        if (self == null || candidate == null || candidate == self) {
            return false;
        }
        if (shouldSuppressCandidateReactionForKnownTargetStartup(self, candidate,
                self instanceof Mob mob ? mob.getTarget() : null)) {
            return true;
        }
        if (shouldSuppressCandidateReactionForKnownTargetStartup(self, candidate, resolveTargetUuid(self))) {
            return true;
        }
        if (self instanceof LivingEntity living
                && shouldSuppressCandidateReactionForKnownTargetStartup(self, candidate, living.getLastHurtByMob())) {
            return true;
        }
        return false;
    }

    public static boolean shouldSuppressSourceAutoGuard(Entity defender, Entity source) {
        if (defender == null || source == null || defender == source) {
            return false;
        }
        return source instanceof LivingEntity living
                && shouldSuppressBaseAiDefenseForUncommittedTarget(living.getPersistentData(), living.tickCount);
    }

    private static LivingEntity resolveTargetUuid(Entity self) {
        if (self == null) {
            return null;
        }
        String uuid = self.getPersistentData().getString("TARGET_UUID");
        if (uuid == null || uuid.isBlank()) {
            return null;
        }
        Entity resolved = GetEntityFromUUIDProcedure.execute(self.level(), uuid);
        return resolved instanceof LivingEntity living ? living : null;
    }

    private static boolean shouldSuppressKnownDefenseTarget(Entity self, LivingEntity target) {
        if (target == null || target == self || !target.isAlive() || target.level() != self.level()) {
            return false;
        }
        return shouldSuppressBaseAiDefenseForUncommittedTarget(target.getPersistentData(), target.tickCount);
    }

    private static boolean shouldSuppressCandidateReactionForKnownTargetStartup(Entity self, Entity candidate,
                                                                                LivingEntity target) {
        if (target == null || target == self || !target.isAlive()
                || candidate == null || candidate == self || candidate.level() != target.level()) {
            return false;
        }
        CompoundTag targetData = target.getPersistentData();
        if (!isUncommittedStartup(targetData, target.tickCount)) {
            return false;
        }
        boolean candidateIsTarget = candidate == target;
        boolean candidateLiving = candidate instanceof LivingEntity;
        boolean candidateProjectileLike = isPotentialDefenseHelper(candidate);
        boolean candidateScriptedProjectileEntity = isProjectileEntityId(entityTypeId(candidate));
        boolean ownerMatchesTarget = candidateOwnerMatchesTarget(candidate, target);
        boolean otherOwner = candidateHasKnownOtherOwner(candidate, target);
        boolean bloodShard = isBloodShardHelper(candidate);
        return shouldSuppressCandidateReactionForTargetStartup(targetData, target.tickCount, candidateIsTarget,
                candidateLiving, candidateProjectileLike, ownerMatchesTarget, otherOwner, bloodShard,
                candidateScriptedProjectileEntity);
    }

    static boolean shouldSuppressCandidateReactionForTargetStartup(CompoundTag targetData, long tick,
                                                                   boolean candidateIsTarget,
                                                                   boolean candidateLiving,
                                                                   boolean candidateProjectileLike,
                                                                   boolean candidateOwnerMatchesTarget,
                                                                   boolean candidateHasKnownOtherOwner,
                                                                   boolean bloodShard) {
        return shouldSuppressCandidateReactionForTargetStartup(targetData, tick, candidateIsTarget, candidateLiving,
                candidateProjectileLike, candidateOwnerMatchesTarget, candidateHasKnownOtherOwner, bloodShard, false);
    }

    static boolean shouldSuppressCandidateReactionForTargetStartup(CompoundTag targetData, long tick,
                                                                   boolean candidateIsTarget,
                                                                   boolean candidateLiving,
                                                                   boolean candidateProjectileLike,
                                                                   boolean candidateOwnerMatchesTarget,
                                                                   boolean candidateHasKnownOtherOwner,
                                                                   boolean bloodShard,
                                                                   boolean candidateScriptedProjectileEntity) {
        if (!isUncommittedStartup(targetData, tick)) {
            return false;
        }
        if (candidateIsTarget) {
            return true;
        }
        if (bloodShard || !candidateProjectileLike || candidateHasKnownOtherOwner) {
            return false;
        }
        if (candidateLiving && !candidateScriptedProjectileEntity) {
            return false;
        }
        return candidateOwnerMatchesTarget || !candidateHasKnownOtherOwner;
    }

    private static boolean shouldSuppressProjectileReactionForKnownTarget(Entity projectile, LivingEntity target) {
        if (projectile == null || target == null || projectile == target
                || !target.isAlive() || projectile.level() != target.level()) {
            return false;
        }
        boolean ownerIsTarget = projectile instanceof Projectile mcProjectile
                && mcProjectile.getOwner() == target;
        boolean metadataMatchesTarget = projectileOwnerMetadataMatches(projectile.getPersistentData(), target);
        return shouldSuppressProjectileReactionForTargetStartup(
                target.getPersistentData(), target.tickCount, ownerIsTarget, metadataMatchesTarget);
    }

    private static boolean candidateOwnerMatchesTarget(Entity candidate, LivingEntity target) {
        if (candidate == null || target == null) {
            return false;
        }
        if (candidate instanceof Projectile mcProjectile && mcProjectile.getOwner() == target) {
            return true;
        }
        return projectileOwnerMetadataMatches(candidate.getPersistentData(), target);
    }

    private static boolean candidateHasKnownOtherOwner(Entity candidate, LivingEntity target) {
        if (candidate == null || target == null) {
            return false;
        }
        if (candidate instanceof Projectile mcProjectile
                && mcProjectile.getOwner() instanceof LivingEntity owner
                && owner != target) {
            return true;
        }
        CompoundTag data = candidate.getPersistentData();
        String ownerUuid = firstOwnerUuid(data);
        if (ownerUuid != null && !ownerUuid.isBlank() && !target.getStringUUID().equals(ownerUuid)) {
            return true;
        }
        double ownerNameRanged = data == null ? 0.0D : data.getDouble("NameRanged_ranged");
        return ownerNameRanged != 0.0D
                && Double.compare(ownerNameRanged, target.getPersistentData().getDouble("NameRanged")) != 0;
    }

    private static boolean projectileOwnerMetadataMatches(CompoundTag projectileData, LivingEntity target) {
        if (projectileData == null || target == null) {
            return false;
        }
        String ownerUuid = firstOwnerUuid(projectileData);
        if (target.getStringUUID().equals(ownerUuid)) {
            return true;
        }
        double ownerNameRanged = projectileData.getDouble("NameRanged_ranged");
        return ownerNameRanged != 0.0D
                && Double.compare(ownerNameRanged, target.getPersistentData().getDouble("NameRanged")) == 0;
    }

    private static String firstOwnerUuid(CompoundTag data) {
        if (data == null) {
            return "";
        }
        String ownerUuid = data.getString("OWNER_UUID");
        if (ownerUuid != null && !ownerUuid.isBlank()) {
            return ownerUuid;
        }
        ownerUuid = data.getString("OwnerUUID");
        if (ownerUuid != null && !ownerUuid.isBlank()) {
            return ownerUuid;
        }
        ownerUuid = data.getString("owner_uuid");
        return ownerUuid == null ? "" : ownerUuid;
    }

    private static boolean isPotentialDefenseHelper(Entity candidate) {
        if (candidate == null) {
            return false;
        }
        if (candidate instanceof Projectile) {
            return true;
        }
        String id = entityTypeId(candidate);
        if (isProjectileEntityId(id)) {
            return true;
        }
        CompoundTag data = candidate.getPersistentData();
        if (data == null) {
            return false;
        }
        if (data.getDouble("skill") != 0.0D
                && (data.getDouble("Damage") > 0.0D || data.getBoolean("PRESS_Z"))) {
            return true;
        }
        if (!data.contains("Damage") || data.getDouble("Damage") <= 0.0D) {
            return false;
        }
        return data.contains("x_power")
                || data.contains("y_power")
                || data.contains("z_power")
                || data.contains("Range")
                || data.contains("effect")
                || data.contains("NameRanged_ranged")
                || data.contains("projectile_type")
                || data.contains("cnt6")
                || data.contains("x_pos")
                || data.contains("y_pos")
                || data.contains("z_pos");
    }

    private static boolean isBloodShardHelper(Entity candidate) {
        if (candidate == null) {
            return false;
        }
        String id = entityTypeId(candidate);
        return id.contains("blood_shard")
                || candidate.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("bloodshard");
    }

    private static String entityTypeId(Entity entity) {
        ResourceLocation id = entity == null ? null : ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id == null ? "" : id.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean isProjectileEntityId(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        return id.contains("projectile")
                || id.contains("bullet")
                || id.contains("flame_arrow")
                || id.contains("body_repel")
                || id.contains("pure_love_cannon")
                || id.endsWith(":red")
                || id.endsWith(":blue")
                || id.endsWith(":purple")
                || id.contains("ball")
                || id.contains("cannon")
                || id.contains("slash")
                || id.contains("arrow")
                || id.contains("meteor")
                || id.contains("rock_fragment")
                || id.contains("liquid_metal")
                || id.contains("wooden_spear")
                || id.contains("ice_spear")
                || id.contains("eye_ranta")
                || id.contains("skull")
                || id.contains("impact_wave")
                || id.contains("thunder_impact")
                || id.contains("uzumaki")
                || id.contains("crystal")
                || id.contains("guillotine")
                || id.contains("scissors");
    }

    static boolean shouldSuppressAddonDefenseExecutorForTarget(LivingEntity target) {
        if (target == null) {
            return false;
        }
        return shouldSuppressBaseAiDefenseForUncommittedTarget(target.getPersistentData(), target.tickCount);
    }

    static boolean shouldSuppressProjectileDefenseForTarget(LivingEntity target) {
        return target != null
                && shouldSuppressProjectileDefenseForTarget(target.getPersistentData(), target.tickCount);
    }

    static boolean shouldSuppressProjectileDefenseForTarget(CompoundTag targetData, long tick) {
        return shouldSuppressBaseAiDefenseForUncommittedTarget(targetData, tick);
    }

    static boolean shouldSuppressOwnerlessProjectileDuringTargetStartup(CompoundTag targetData, long tick,
                                                                        boolean projectileLike,
                                                                        boolean bloodShard) {
        return projectileLike && !bloodShard && isUncommittedStartup(targetData, tick);
    }

    static boolean shouldSuppressProjectileReactionForTargetStartup(CompoundTag targetData, long tick,
                                                                    boolean ownerIsTarget,
                                                                    boolean unresolvedOwnerMatchesTarget) {
        return isUncommittedStartup(targetData, tick)
                && (ownerIsTarget || unresolvedOwnerMatchesTarget);
    }

    static boolean isBasePhysicalChargeStartup(CompoundTag data) {
        return isBasePhysicalChargeStartup(data, Long.MIN_VALUE);
    }

    static boolean isBasePhysicalChargeStartup(CompoundTag data, long tick) {
        if (data == null || data.getBoolean(ComboConstants.KEY_PENDING_PHYSICAL_ATTACK)) {
            return false;
        }
        if (data.getDouble("skill") == 0.0D && data.getBoolean("PRESS_Z")) {
            return true;
        }
        if (committedSkillHitActive(data, tick) || recentPhysicalThreatWindowActive(data, tick)) {
            return false;
        }
        return data.getDouble("skill") == 0.0D
                && data.getBoolean("attack")
                && data.getDouble("Damage") > 0.0D
                && (data.getDouble("cnt1") > 0.0D
                || data.getDouble("cnt2") > 0.0D
                || data.getDouble("cnt3") > 0.0D
                || data.getDouble("cnt4") > 0.0D
                || data.getDouble("cnt5") > 0.0D
                || data.getDouble("cnt6") > 0.0D);
    }

    private static boolean recentPhysicalThreatWindowActive(CompoundTag data, long tick) {
        if (data == null || data.getBoolean(ComboConstants.KEY_PENDING_PHYSICAL_CONSUMED)) {
            return false;
        }
        long pendingTick = data.getLong(ComboConstants.KEY_PENDING_PHYSICAL_TICK);
        long validUntil = data.getLong(ComboConstants.KEY_PENDING_PHYSICAL_VALID_UNTIL);
        return pendingTick > 0L && validUntil > 0L
                && (tick == Long.MIN_VALUE || validUntil >= tick);
    }

    static boolean shouldIgnoreProjectileFromHeldChargeOwner(boolean bloodShard, boolean projectileLike,
                                                             CompoundTag ownerData) {
        return shouldIgnoreProjectileFromHeldChargeOwner(bloodShard, projectileLike, ownerData, Long.MIN_VALUE);
    }

    static boolean shouldIgnoreProjectileFromHeldChargeOwner(boolean bloodShard, boolean projectileLike,
                                                             CompoundTag ownerData, long ownerTick) {
        return projectileLike && !bloodShard && isUncommittedStartup(ownerData, ownerTick);
    }

    public static boolean shouldIgnoreScriptedProjectileForNpcDefense(String entityId, CompoundTag projectileData) {
        if (projectileData == null || entityId == null || entityId.isEmpty()) {
            return false;
        }
        String id = entityId.toLowerCase(java.util.Locale.ROOT);
        if (id.endsWith(":blue")) {
            boolean controlledCircle = projectileData.getBoolean("circle")
                    && !projectileData.getBoolean("aim_ended")
                    && !projectileData.getBoolean("linger_active");
            return controlledCircle
                    && (projectileData.getBoolean("addon_aim_active")
                    || projectileData.getDouble("cnt6") >= 5.0D);
        }
        if (!id.endsWith(":red")) {
            return false;
        }
        boolean addonRedState = projectileData.contains("addon_red_preinit_ticks")
                || projectileData.contains("addon_red_charge_cached")
                || projectileData.contains("addon_red_charge_anchor_valid")
                || projectileData.contains("addon_red_init_done")
                || projectileData.contains("addon_red_route_charge")
                || projectileData.contains("addon_red_route_charge_locked");
        if (!addonRedState) {
            return false;
        }
        return !projectileData.getBoolean("addon_red_normal_active")
                && !projectileData.getBoolean("addon_red_shift_cast")
                && !projectileData.getBoolean("addon_red_shift_exploded");
    }

    public static boolean committedSkillHitActive(CompoundTag data, long tick) {
        if (data == null || !data.getBoolean(ComboConstants.KEY_COMMITTED_SKILL_HIT)) {
            return false;
        }
        if (!data.contains(ComboConstants.KEY_COMMITTED_SKILL_VALID_UNTIL)) {
            return false;
        }
        long validUntil = data.getLong(ComboConstants.KEY_COMMITTED_SKILL_VALID_UNTIL);
        if (validUntil <= 0L) {
            return false;
        }
        int liveSkill = (int)Math.round(data.getDouble("skill"));
        int committedSkill = data.getInt(ComboConstants.KEY_COMMITTED_SKILL_ID);
        if (committedSkill != 0) {
            if (liveSkill == 0 || committedSkill != liveSkill) {
                return false;
            }
        }
        return tick == Long.MIN_VALUE || tick <= validUntil;
    }

    public static void markCommittedSkillHit(CompoundTag data, int skill, long tick) {
        if (data == null) {
            return;
        }
        data.putBoolean(ComboConstants.KEY_COMMITTED_SKILL_HIT, true);
        data.putInt(ComboConstants.KEY_COMMITTED_SKILL_ID, Math.max(0, skill));
        data.putLong(ComboConstants.KEY_COMMITTED_SKILL_VALID_UNTIL,
                tick + ComboConstants.COMMITTED_SKILL_THREAT_TICKS);
    }

    public static void clearCommittedSkillHit(CompoundTag data) {
        if (data == null) {
            return;
        }
        data.remove(ComboConstants.KEY_COMMITTED_SKILL_HIT);
        data.remove(ComboConstants.KEY_COMMITTED_SKILL_ID);
        data.remove(ComboConstants.KEY_COMMITTED_SKILL_VALID_UNTIL);
    }

    public static void clearExpiredCommittedSkillHit(CompoundTag data, long tick) {
        if (data == null || !data.contains(ComboConstants.KEY_COMMITTED_SKILL_HIT)) {
            return;
        }
        if (!committedSkillHitActive(data, tick)) {
            clearCommittedSkillHit(data);
        }
    }

    static boolean heldTechniqueEndedBeforeRelease(int adapterSkill, double liveSkill, boolean stillHolding) {
        return heldTechniqueEndedBeforeRelease(adapterSkill, liveSkill, stillHolding, false);
    }

    static boolean heldTechniqueEndedBeforeRelease(int adapterSkill, double liveSkill, boolean stillHolding,
                                                   boolean preservePostSpawnControl) {
        return adapterSkill != 0 && liveSkill == 0.0D && stillHolding && !preservePostSpawnControl;
    }

    static boolean preserveGojoPostSpawnControl(boolean gojoAdapter, int skill, boolean crouch, double cnt6) {
        if (!gojoAdapter || !crouch || cnt6 < 5.0D) {
            return false;
        }
        return skill == SKILL_GOJO_BLUE || skill == SKILL_GOJO_RED;
    }

    static boolean keepPostReleaseCrouchControl(boolean preservePostSpawnControl, boolean ownsSneak,
                                                boolean crouch, long tick, long crouchUntil) {
        return preservePostSpawnControl && ownsSneak && crouch && tick < crouchUntil;
    }

    static boolean heldTechniqueShouldClearAfterTick(double liveSkill, boolean stillHolding, long tick,
                                                     long endTick, boolean postReleaseCrouchControlActive) {
        if (stillHolding) {
            return false;
        }
        if (tick >= endTick) {
            return true;
        }
        return liveSkill == 0.0D && !postReleaseCrouchControlActive;
    }

    static boolean gojoNukeFollowupExpired(long tick, long expireTick) {
        return expireTick > 0L && tick >= expireTick;
    }

    static int gojoPostReleaseCrouchTicks(int skill, boolean crouch) {
        if (!crouch) {
            return 0;
        }
        if (skill == SKILL_GOJO_BLUE) {
            return GOJO_BLUE_ROUTE_CROUCH_BUFFER_TICKS;
        }
        if (skill == SKILL_GOJO_RED) {
            return GOJO_RED_ROUTE_CROUCH_BUFFER_TICKS;
        }
        return 0;
    }

    static boolean supportsBaseTechniqueLever(String entityId) {
        return NpcTechniqueCatalog.supportsBaseTechniqueLever(entityId);
    }
}
