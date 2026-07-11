package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.limb.JjcNpcLimbAllowlist;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.mcreator.jujutsucraft.addon.limb.LimbData;
import net.mcreator.jujutsucraft.addon.limb.LimbLossHandler;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.mcreator.jujutsucraft.addon.piercingblood.BloodShardEntity;
import net.mcreator.jujutsucraft.entity.BloodBallEntity;
import net.mcreator.jujutsucraft.entity.BlueEntity;
import net.mcreator.jujutsucraft.entity.BodyRepelEntity;
import net.mcreator.jujutsucraft.entity.BulletBallProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletBloodProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletCannonProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletCursePowerProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletEyeEntity;
import net.mcreator.jujutsucraft.entity.BulletFlameProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletHumanProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletKitchenKnifeEntity;
import net.mcreator.jujutsucraft.entity.BulletKnifeEntity;
import net.mcreator.jujutsucraft.entity.BulletNailEntity;
import net.mcreator.jujutsucraft.entity.BulletPistolEntity;
import net.mcreator.jujutsucraft.entity.BulletSkeletonProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletSkullEntity;
import net.mcreator.jujutsucraft.entity.BulletToothEntity;
import net.mcreator.jujutsucraft.entity.EnergyBallWhiteEntity;
import net.mcreator.jujutsucraft.entity.EntityAttackSlashEntity;
import net.mcreator.jujutsucraft.entity.EntityEyeRantaEntity;
import net.mcreator.jujutsucraft.entity.EntitySkullEntity;
import net.mcreator.jujutsucraft.entity.EntitySlashEntity;
import net.mcreator.jujutsucraft.entity.FlameArrowEntity;
import net.mcreator.jujutsucraft.entity.GarudaBallEntity;
import net.mcreator.jujutsucraft.entity.IceSpear2Entity;
import net.mcreator.jujutsucraft.entity.IceSpearEntity;
import net.mcreator.jujutsucraft.entity.LiquidMetalEntity;
import net.mcreator.jujutsucraft.entity.MeteorEntity;
import net.mcreator.jujutsucraft.entity.PureLoveCannonEntity;
import net.mcreator.jujutsucraft.entity.ProjectileSlashEntity;
import net.mcreator.jujutsucraft.entity.PurpleEntity;
import net.mcreator.jujutsucraft.entity.RedEntity;
import net.mcreator.jujutsucraft.entity.RockFragmentEntity;
import net.mcreator.jujutsucraft.entity.WoodenBall1Entity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * Timing-based block / perfect-block (just-guard) / parry logic for the addon martial combat system.
 *
 * <p>This class holds the <strong>pure decision logic</strong> only: it performs no Minecraft world
 * wires these decisions into {@code LivingHurtEvent} (updating damage, firing auto-counter / projectile
 * deflect, emitting feedback) lives in {@code handleGuardedHit} and is implemented in a later task.</p>
 *
 * <p>All decisions are deterministic (no RNG). The classification window is measured from the tick the
 * guard started, so a "perfect" block means guarding right as the hit arrives rather than holding guard
 * early.</p>
 */
public final class GuardSystem {

    private GuardSystem() {}

    private static final int DEFLECT_ANIMATION_LOCK_TICKS = 26;
    private static final int DEFLECT_COUNTER_COMBO_COST = 2;
    private static final String ANIM_GUARD_DEFLECT_R = "guard_deflect_r";
    private static final String ANIM_GUARD_DEFLECT_L = "guard_deflect_l";
    private static final String KEY_DEFLECT_HOLDING = "jjkbrp_deflect_holding";
    private static final String KEY_DEFLECT_SAFE_TARGET_UUID = "jjkbrp_deflect_safe_target_uuid";
    private static final String KEY_DEFLECT_SAFE_UNTIL = "jjkbrp_deflect_safe_until";
    private static final double HEAVY_DEFLECT_DAMAGE_THRESHOLD = 24.0D;

    /** Result of classifying a single guard attempt. */
    public enum GuardOutcome {
        /** Not guarding (or guard had no effect): full damage applies. */
        NONE,
        /** Guarding outside the perfect window: damage is reduced. */
        NORMAL_BLOCK,
        /** Just-guard inside the perfect window: damage negated. */
        PERFECT_BLOCK,
        /** Parry inside the perfect-guard window with parry unlocked: damage negated + counter/deflect. */
        PARRY,
        /** Guard is on cooldown: the hit is not blocked, guard gets queued. */
        ON_COOLDOWN
    }

    /** Pure queued-guard transition used by tests and tick wiring. */
    public enum QueuedGuardDecision {
        NONE,
        QUEUED,
        ACTIVATE,
        EXPIRED_OR_INELIGIBLE
    }

    /**
     * Classify a guard attempt purely from timing values. Does not touch the Minecraft world, so it is
     *
     * <p>Order of evaluation (first match wins):</p>
     * <ol>
     *     <li>{@code onCooldown} &rarr; {@link GuardOutcome#ON_COOLDOWN}</li>
     *     <li>{@code guardDeltaTicks <= parryWindow} and {@code parryUnlocked} &rarr; {@link GuardOutcome#PARRY}</li>
     *     <li>{@code guardDeltaTicks <= perfectWindow} &rarr; {@link GuardOutcome#PERFECT_BLOCK}</li>
     *     <li>{@code guarding} (outside the window) &rarr; {@link GuardOutcome#NORMAL_BLOCK}</li>
     *     <li>otherwise &rarr; {@link GuardOutcome#NONE}</li>
     * </ol>
     *
     * @param guarding        whether the victim is currently guarding
     * @param guardDeltaTicks ticks from guard start to the moment the hit lands ({@code >= 0})
     * @param perfectWindow   Perfect_Block_Window width in ticks ({@code > 0})
     * @param parryWindow     parry window width in ticks ({@code <= perfectWindow}); current profile uses the perfect window
     * @param parryUnlocked   whether the Guard_Branch has unlocked parry
     * @param onCooldown      whether the guard is within {@code COOLDOWN_TIME_GUARD}
     * @return the classified {@link GuardOutcome}
     */
    public static GuardOutcome classify(boolean guarding, int guardDeltaTicks,
                                        int perfectWindow, int parryWindow,
                                        boolean parryUnlocked, boolean onCooldown) {
        return classify(guarding, guardDeltaTicks, perfectWindow, parryWindow,
                true, true, parryUnlocked, onCooldown);
    }

    /**
     * Classify a guard attempt with independent gamerule gates for perfect-block and parry.
     */
    public static GuardOutcome classify(boolean guarding, int guardDeltaTicks,
                                        int perfectWindow, int parryWindow,
                                        boolean perfectBlockEnabled, boolean parryEnabled,
                                        boolean parryUnlocked, boolean onCooldown) {
        if (onCooldown) {
            return GuardOutcome.ON_COOLDOWN;
        }
        if (!guarding) {
            return GuardOutcome.NONE;
        }

        CombatFeelTypes.GuardTiming timing = classifyTiming(guardDeltaTicks,
                new CombatFeelTypes.GuardProfile(
                        Math.max(0, perfectWindow),
                        Math.min(Math.max(0, parryWindow), Math.max(0, perfectWindow)),
                        parryUnlocked,
                        0),
                perfectBlockEnabled, parryEnabled);
        return switch (timing) {
            case PARRY -> GuardOutcome.PARRY;
            case PERFECT_BLOCK -> GuardOutcome.PERFECT_BLOCK;
            case NORMAL_BLOCK -> GuardOutcome.NORMAL_BLOCK;
            case NONE -> GuardOutcome.NONE;
        };
    }

    /**
     * Derives the active guard profile from Guard_Branch progression and the current guard
     * configuration. The configured windows provide the baseline, Guard_Branch widens the
     * perfect-block window, parry unlock follows {@link MartialSkills#PARRY_UNLOCK_LEVEL}, and
     * Auto_Counter is capped by {@link MartialSkills#AUTO_COUNTER_MAX_HITS}.
     */
    public static CombatFeelTypes.GuardProfile guardProfile(int guardBranchLevel, CombatFeelConfig.Guard config) {
        CombatFeelConfig.Guard guardConfig = config != null ? config : CombatFeelConfig.defaults().guard();
        int boundedLevel = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, guardBranchLevel));
        int perfectWindow = Math.max(0, guardConfig.perfectBlockWindowTicks()) + 2 * boundedLevel;
        // Parry shares the SAME window as Perfect_Block (user choice): once the Guard_Branch unlocks parry
        // (Guard Refinement >= PARRY_UNLOCK_LEVEL), every perfectly-timed guard becomes a parry + auto-counter
        // instead of a plain perfect block. The configured parryWindowTicks is therefore no longer a stricter
        // sub-window; it only acts as a floor so a misconfigured (0) value never shrinks the parry window.
        int parryWindow = perfectWindow;
        int autoCounterHits = Math.min(MartialSkills.AUTO_COUNTER_MAX_HITS, MartialSkills.autoCounterHits(boundedLevel));
        return new CombatFeelTypes.GuardProfile(
                perfectWindow,
                parryWindow,
                MartialSkills.parryUnlocked(boundedLevel),
                autoCounterHits);
    }

    /** Entity overload that reads the player's Guard Refinement level. */
    public static CombatFeelTypes.GuardProfile guardProfile(LivingEntity entity, CombatFeelConfig.Guard config) {
        int level = entity == null ? 0 : MartialSkills.getLevel(entity, MartialSkills.Skill.GUARD_REFINEMENT);
        return guardProfile(level, config);
    }

    /**
     * Deterministically classifies timing only: no RNG, no world state, no side effects.
     */
    public static CombatFeelTypes.GuardTiming classifyTiming(long hitTick, long guardStartTick,
                                                             CombatFeelTypes.GuardProfile profile) {
        return classifyTiming((int) (hitTick - guardStartTick), profile, true, true);
    }

    /**
     * Deterministically classifies a precomputed guard delta with independent branch gates.
     */
    public static CombatFeelTypes.GuardTiming classifyTiming(int guardDeltaTicks,
                                                             CombatFeelTypes.GuardProfile profile,
                                                             boolean perfectBlockEnabled,
                                                             boolean parryEnabled) {
        if (profile == null || guardDeltaTicks < 0) {
            return CombatFeelTypes.GuardTiming.NORMAL_BLOCK;
        }
        if (perfectBlockEnabled && parryEnabled && profile.parryUnlocked()
                && guardDeltaTicks <= profile.parryWindowTicks()) {
            return CombatFeelTypes.GuardTiming.PARRY;
        }
        if (perfectBlockEnabled && guardDeltaTicks <= profile.perfectWindowTicks()) {
            return CombatFeelTypes.GuardTiming.PERFECT_BLOCK;
        }
        return CombatFeelTypes.GuardTiming.NORMAL_BLOCK;
    }

    /**
     * Pure decision for a guard input while the OG guard action may still be on cooldown.
     */
    public static QueuedGuardDecision queueDecision(boolean onCooldown, boolean eligible) {
        if (!eligible) {
            return QueuedGuardDecision.NONE;
        }
        return onCooldown ? QueuedGuardDecision.QUEUED : QueuedGuardDecision.ACTIVATE;
    }

    /**
     * Pure decision for a previously queued guard request.
     */
    public static QueuedGuardDecision queuedActivationDecision(boolean queued, boolean cooldownActive,
                                                              boolean eligible) {
        if (!queued) {
            return QueuedGuardDecision.NONE;
        }
        if (!eligible) {
            return QueuedGuardDecision.EXPIRED_OR_INELIGIBLE;
        }
        return cooldownActive ? QueuedGuardDecision.QUEUED : QueuedGuardDecision.ACTIVATE;
    }

    /**
     * Compute the remaining damage after applying a guard outcome.
     *
     * <ul>
     *     <li>{@link GuardOutcome#PERFECT_BLOCK} / {@link GuardOutcome#PARRY} &rarr; {@code 0}</li>
     *     <li>{@link GuardOutcome#NORMAL_BLOCK} &rarr; {@code amount * blockReductionRatio}</li>
     *     <li>{@link GuardOutcome#NONE} / {@link GuardOutcome#ON_COOLDOWN} &rarr; {@code amount} unchanged</li>
     * </ul>
     *
     * @param outcome             the classified guard outcome
     * @param amount              incoming damage ({@code >= 0})
     * @param blockReductionRatio fraction of damage that remains on a normal block, in {@code (0, 1)}
     * @return the remaining damage
     */
    public static float resolveDamage(GuardOutcome outcome, float amount, double blockReductionRatio) {
        switch (outcome) {
            case PERFECT_BLOCK:
            case PARRY:
                return 0.0f;
            case NORMAL_BLOCK:
                return (float) (amount * blockReductionRatio);
            case NONE:
            case ON_COOLDOWN:
            default:
                return amount;
        }
    }

    /**
     * Pure deflect decision for a parried projectile: a projectile can be deflected only when its power is
     * at or below the configured threshold. Projectiles above the threshold fall back to damage reduction
     * (handled by the caller). No projectile I/O is performed here.
     *
     * @param power     the projectile's effective power (e.g. its expected damage)
     * @param threshold the Deflect_Power_Threshold
     * @return {@code true} if the projectile is weak enough to deflect
     */
    public static boolean canDeflect(double power, double threshold) {
        return power <= threshold;
    }

    static boolean isOverpowerProjectile(double power, double threshold) {
        return power > threshold;
    }

    /**
     * Damage remaining from a projectile parry when no projectile redirect was performed.
     */
    public static float resolveProjectileParryDamage(float amount, double projectilePower, double threshold,
                                                     double overpowerRemainingRatio,
                                                     boolean projectileDeflectEnabled) {
        if (projectileDeflectEnabled || isOverpowerProjectile(projectilePower, threshold)) {
            return (float) (amount * overpowerRemainingRatio);
        }
        return 0.0f;
    }


    //  Server orchestration (world I/O). Covered by unit/integration tests.


    /**
     * Record a guard input that arrived while cooldown is active and emit not-ready feedback.
     *
     * @return true when the request was queued and the original guard start should be suppressed.
     */
    public static boolean queueGuardRequest(LivingEntity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        if (queueDecision(isGuardOnCooldown(entity), isGuardInputEligible(entity)) != QueuedGuardDecision.QUEUED) {
            return false;
        }
        // Do NOT persist a queued-guard flag for later auto-activation. The base mod (StartGuardProcedure,
        // driven every 2 ticks by PlayerTickEvent2Procedure while sneaking) already re-applies the guard
        // while the input is HELD. Auto-activating a queued guard once the cooldown expired produced a
        // PHANTOM second guard: an extra Guard II + a fresh 2s cooldown firing ~2s AFTER the player let go.
        // That was the "cooldown repeats twice with a Guard II flashing in between" bug. Clear any stale
        // flag left by older builds so the phantom activation can't trigger from old save data.
        entity.getPersistentData().remove(ComboConstants.KEY_GUARD_QUEUED);
        entity.getPersistentData().remove(ComboConstants.KEY_GUARD_QUEUED_UNTIL);
        // Throttle the "not ready" sound + smoke so holding the guard input while on cooldown doesn't spam
        // it every tick (the repeating click + black smoke the player heard). At most once per second.
        long now = entity.tickCount;
        long lastFx = entity.getPersistentData().getLong("jjkbrp_guard_notready_fx");
        if (now - lastFx >= 20L) {
            entity.getPersistentData().putLong("jjkbrp_guard_notready_fx", now);
            playGuardNotReadyFeedback(level, entity);
        }
        return true;
    }

    /**
     * Resets the guard rising-edge tracking flag ({@code jjkbrp_guard_was_active}) once the guard is no
     * longer active. MUST run every tick (from {@code ComboTickHandler}), NOT only while sneaking.
     *
     * <p>The rising-edge detection in {@code StartGuardProcedureMixin} (which records
     * {@link ComboConstants#KEY_GUARD_START_TICK} and the perfect-window glow) only runs while the base mod
     * calls {@code StartGuardProcedure} - i.e. while the player is sneaking. When the player released guard
     * the mixin stopped running, so the flag stayed stuck {@code true} forever and every subsequent guard
     * press failed the {@code nowGuarding && !wasGuarding} rising-edge test: no fresh glow AND no fresh start
     * tick (so perfect-block never re-armed). Clearing the flag here as soon as the guard effect ends lets
     * the very next guard press register as a new rising edge again.</p>
     */
    public static void tickGuardRisingEdgeReset(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        if (!isGuarding(entity)) {
            entity.getPersistentData().putBoolean("jjkbrp_guard_was_active", false);
        }
    }

    /**
     * Clears any stale queued-guard flag. The previous auto-activation behaviour (re-applying Guard II + a
     * fresh cooldown once the cooldown expired) was removed: it fired a phantom second guard ~2s after the
     * player released guard ("cooldown repeats twice, Guard II flashes in between"). The base mod already
     * re-applies the guard while the input is held, so no addon-side re-activation is needed.
     */
    public static void tickQueuedGuard(LivingEntity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel)) {
            return;
        }
        if (entity.getPersistentData().getBoolean(ComboConstants.KEY_GUARD_QUEUED)) {
            entity.getPersistentData().remove(ComboConstants.KEY_GUARD_QUEUED);
            entity.getPersistentData().remove(ComboConstants.KEY_GUARD_QUEUED_UNTIL);
        }
    }

    /**
     * Whether the entity is currently guarding, using the same detection as the OG mod
     * ({@code GUARD} mob effect or the {@code "guard"} persistent flag).
     */
    private static boolean isGuarding(LivingEntity entity) {
        return entity.hasEffect((MobEffect) JujutsucraftModMobEffects.GUARD.get())
                || entity.getPersistentData().getBoolean("guard");
    }

    private static boolean isGuardInputEligible(LivingEntity entity) {
        return entity != null && entity.isAlive() && !entity.isRemoved();
    }

    /** Whether the entity's guard is on cooldown ({@code COOLDOWN_TIME_GUARD} effect from the OG mod). */
    private static boolean isGuardOnCooldown(LivingEntity entity) {
        return entity.hasEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get());
    }

    public static boolean shouldSuppressBaseGuardAnimation(Entity entity) {
        if (entity == null) {
            return false;
        }
        return entity.getPersistentData().getLong(ComboConstants.KEY_SUPPRESS_BASE_GUARD_ANIM_UNTIL)
                >= entity.tickCount;
    }

    public static void markPerfectDefenseHandled(LivingEntity victim) {
        if (victim == null) {
            return;
        }
        victim.getPersistentData().putLong(ComboConstants.KEY_PERFECT_DEFENSE_HANDLED_TICK, victim.tickCount);
    }

    public static boolean wasPerfectDefenseHandledThisTick(LivingEntity victim) {
        if (victim == null) {
            return false;
        }
        long handledTick = victim.getPersistentData().getLong(ComboConstants.KEY_PERFECT_DEFENSE_HANDLED_TICK);
        return handledTick > 0L && handledTick == victim.tickCount;
    }

    public static boolean isDeflectHolding(Entity entity) {
        return entity != null && entity.getPersistentData().getBoolean(KEY_DEFLECT_HOLDING);
    }

    public static boolean isHeldDeflectDamage(DamageSource source) {
        return source != null
                && (isDeflectHolding(source.getDirectEntity()) || isDeflectHolding(source.getEntity()));
    }

    public static boolean isDeflectSafeHit(Entity projectileEntity, Entity target) {
        if (projectileEntity == null || target == null) {
            return false;
        }
        CompoundTag data = projectileEntity.getPersistentData();
        if (!target.getStringUUID().equals(data.getString(KEY_DEFLECT_SAFE_TARGET_UUID))) {
            return false;
        }
        long until = data.getLong(KEY_DEFLECT_SAFE_UNTIL);
        long now = target.level() != null ? target.level().getGameTime() : 0L;
        return until > 0L && now <= until;
    }

    public static boolean hasDeflectCounterCombo(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        return comboPoolForCost(entity.getPersistentData()) >= DEFLECT_COUNTER_COMBO_COST;
    }

    private static boolean hasPerfectDefenseCombo(LivingEntity entity) {
        return entity != null && entity.getPersistentData().getInt(ComboConstants.KEY_HIT_COUNT) >= 1;
    }

    private static GuardOutcome classifyActiveGuard(LivingEntity victim, CombatFeelConfig.Guard guardConfig) {
        if (victim == null || guardConfig == null || !isGuarding(victim)) {
            return GuardOutcome.NONE;
        }
        if (!hasValidGuardStart(victim)) {
            return GuardOutcome.NORMAL_BLOCK;
        }
        CombatFeelTypes.GuardProfile profile = guardProfile(victim, guardConfig);
        long guardStart = victim.getPersistentData().getLong(ComboConstants.KEY_GUARD_START_TICK);
        int guardDeltaTicks = (int) (victim.tickCount - guardStart);
        GuardOutcome outcome = classify(true, guardDeltaTicks, profile.perfectWindowTicks(),
                profile.parryWindowTicks(), guardConfig.perfectBlockEnabled(), guardConfig.parryEnabled(),
                profile.parryUnlocked(), false);
        return requirePerfectDefenseCombo(victim, outcome);
    }

    public static boolean tryDeflectIncomingSkill(LivingEntity victim, Entity projectileSource) {
        if (victim == null || projectileSource == null || !(victim.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!isDeflectableProjectileLike(projectileSource)) {
            return false;
        }
        CombatFeelConfig.Guard guardConfig = CombatFeelConfig.snapshot(level).guard();
        if (!guardConfig.parryEnabled() || !guardConfig.projectileDeflectEnabled()) {
            return false;
        }
        if (!hasDeflectCounterCombo(victim)) {
            return false;
        }

        NpcCombatBrain.sanitizeNpcDodgeIframe(victim);
        boolean perfectDodge = DodgeSystem.hasActiveDodgeIframe(victim);
        GuardOutcome activeGuard = classifyActiveGuard(victim, guardConfig);
        boolean parryGuard = activeGuard == GuardOutcome.PARRY;
        if (!canDeflectFromDefenseState(activeGuard, perfectDodge,
                MartialSkills.getLevel(victim, MartialSkills.Skill.GUARD_REFINEMENT))) {
            return false;
        }
        return trySpendAndDeflectProjectile(level, victim, projectileSource, guardConfig, parryGuard);
    }

    public static boolean tryDeflectIncomingSkill(LivingEntity victim, DamageSource damageSource) {
        return tryDeflectIncomingSkill(victim, deflectableSource(damageSource));
    }

    public static boolean shouldReduceUnredirectedSkillDamage(LivingEntity victim, DamageSource damageSource) {
        if (victim == null || damageSource == null || !(victim.level() instanceof ServerLevel level)) {
            return false;
        }
        CombatFeelConfig.Guard guardConfig = CombatFeelConfig.snapshot(level).guard();
        return guardConfig.projectileDeflectEnabled()
                && isPerfectDeflectWindowActive(victim, guardConfig)
                && isIncomingSkillDamage(damageSource);
    }

    public static float reduceUnredirectedSkillDamage(LivingEntity victim, float incomingDamage) {
        if (victim == null || !(victim.level() instanceof ServerLevel level)) {
            return incomingDamage;
        }
        CombatFeelConfig.Guard guardConfig = CombatFeelConfig.snapshot(level).guard();
        return (float) (incomingDamage * guardConfig.overpowerProjectileDamageRemainingRatio());
    }

    private static boolean trySpendAndDeflectProjectile(ServerLevel level, LivingEntity victim, Entity projectileSource,
                                                        CombatFeelConfig.Guard guardConfig,
                                                        boolean emitPerfectBlockFeedback) {
        if (level == null || victim == null || projectileSource == null || guardConfig == null) {
            return false;
        }
        double projectilePower = projectileLikePower(projectileSource);
        double deflectThreshold = guardConfig.deflectPowerThreshold();
        boolean heavyArmCost = heavyDeflectCostsArm(projectileSource, projectilePower, deflectThreshold);
        if (!canDeflect(projectilePower, deflectThreshold) && !heavyArmCost) {
            return false;
        }
        LimbType deflectCostArm = heavyArmCost ? chooseDeflectCostArm(victim) : null;
        if (heavyArmCost && limbPenaltyApplies(victim) && deflectCostArm == null) {
            return false;
        }
        double effectiveThreshold = heavyArmCost ? Math.max(deflectThreshold, projectilePower) : deflectThreshold;
        if (!deflectProjectileLike(victim, projectileSource, effectiveThreshold)) {
            return false;
        }
        if (deflectCostArm != null) {
            applyHeavyDeflectArmCost(victim, deflectCostArm);
        }
        spendDeflectCounterCombo(victim);
        if (emitPerfectBlockFeedback) {
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
        }
        emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PROJECTILE_DEFLECT);
        markPerfectDefenseHandled(victim);
        return true;
    }

    private static boolean heavyDeflectCostsArm(Entity projectileSource, double projectilePower,
                                                double deflectPowerThreshold) {
        if (projectileSource == null) {
            return false;
        }
        CompoundTag data = projectileSource.getPersistentData();
        if (projectileSource instanceof FlameArrowEntity
                || projectileSource instanceof MeteorEntity
                || projectileSource instanceof PureLoveCannonEntity
                || projectileSource instanceof RedEntity
                || projectileSource instanceof PurpleEntity) {
            return true;
        }
        if (isSlashProjectile(projectileSource)) {
            if (isHeavySlashProjectile(projectileSource, data, projectilePower, deflectPowerThreshold)) {
                return true;
            }
        }
        String typeId = EntityType.getKey(projectileSource.getType()).toString().toLowerCase(java.util.Locale.ROOT);
        if (typeId.contains("flame_arrow") || typeId.contains("meteor")
                || typeId.contains("pure_love_cannon") || typeId.contains("world")) {
            return true;
        }
        double heavyThreshold = Math.min(Math.max(HEAVY_DEFLECT_DAMAGE_THRESHOLD, deflectPowerThreshold * 0.8D),
                Math.max(HEAVY_DEFLECT_DAMAGE_THRESHOLD, deflectPowerThreshold));
        return projectilePower >= heavyThreshold;
    }

    private static boolean isSlashProjectile(Entity projectileSource) {
        return projectileSource instanceof ProjectileSlashEntity
                || projectileSource instanceof EntitySlashEntity
                || projectileSource instanceof EntityAttackSlashEntity;
    }

    private static boolean isHeavySlashProjectile(Entity projectileSource, CompoundTag data,
                                                  double projectilePower, double deflectPowerThreshold) {
        if (projectileSource == null || data == null) {
            return false;
        }
        if (data.getBoolean("jjkbrp_world_cutting_slash")
                || data.getBoolean("jjkbrp_full_charge")
                || data.getBoolean("flag_dismantle")) {
            return true;
        }
        if (data.getDouble("skill") == 2108.0D || data.getDouble("cnt6") >= 5.0D) {
            return true;
        }
        if (projectileSource instanceof ProjectileSlashEntity slash) {
            try {
                if (slash.getEntityData().get(ProjectileSlashEntity.DATA_mode) == 1) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // Some mixed decompile/runtime mappings can expose DATA_mode late; NBT checks above cover normal paths.
            }
        }
        double heavyThreshold = Math.min(Math.max(HEAVY_DEFLECT_DAMAGE_THRESHOLD, deflectPowerThreshold * 0.8D),
                Math.max(HEAVY_DEFLECT_DAMAGE_THRESHOLD, deflectPowerThreshold));
        return projectilePower >= heavyThreshold;
    }

    private static boolean limbPenaltyApplies(LivingEntity defender) {
        return defender != null && AddonGameRules.limbSystem(defender)
                && AddonGameRules.limbSevering(defender)
                && (defender instanceof Player || JjcNpcLimbAllowlist.canLoseLimbs(defender));
    }

    private static LimbType chooseDeflectCostArm(LivingEntity defender) {
        if (!limbPenaltyApplies(defender)) {
            return null;
        }
        final LimbType[] chosen = new LimbType[1];
        LimbCapabilityProvider.get(defender).ifPresent(data -> {
            boolean left = data.getState(LimbType.LEFT_ARM) == LimbState.INTACT;
            boolean right = data.getState(LimbType.RIGHT_ARM) == LimbState.INTACT;
            if (left && right) {
                chosen[0] = defender.getRandom().nextBoolean() ? LimbType.LEFT_ARM : LimbType.RIGHT_ARM;
            } else if (left) {
                chosen[0] = LimbType.LEFT_ARM;
            } else if (right) {
                chosen[0] = LimbType.RIGHT_ARM;
            }
        });
        return chosen[0];
    }

    private static void applyHeavyDeflectArmCost(LivingEntity defender, LimbType arm) {
        if (defender == null || arm == null || !(defender.level() instanceof ServerLevel level)) {
            return;
        }
        LimbCapabilityProvider.get(defender).ifPresent(data -> {
            if (data.getState(arm) == LimbState.INTACT) {
                LimbLossHandler.severLimb(defender, data, arm, level.damageSources().generic());
            }
        });
    }

    private static boolean isPerfectDeflectWindowActive(LivingEntity victim, CombatFeelConfig.Guard guardConfig) {
        if (victim == null || guardConfig == null) {
            return false;
        }
        NpcCombatBrain.sanitizeNpcDodgeIframe(victim);
        if (DodgeSystem.hasActiveDodgeIframe(victim)) {
            return iframeDeflectUnlocked(victim);
        }
        GuardOutcome guardOutcome = classifyActiveGuard(victim, guardConfig);
        return guardOutcome == GuardOutcome.PARRY;
    }

    private static boolean iframeDeflectUnlocked(LivingEntity victim) {
        return iframeDeflectUnlocked(MartialSkills.getLevel(victim, MartialSkills.Skill.GUARD_REFINEMENT));
    }

    static boolean iframeDeflectUnlocked(int guardRefinementLevel) {
        return guardRefinementLevel >= MartialSkills.MAX_LEVEL;
    }

    public static boolean canDeflectFromDefenseState(GuardOutcome activeGuard, boolean perfectDodge,
                                                     int guardRefinementLevel) {
        int level = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, guardRefinementLevel));
        boolean parryGuard = activeGuard == GuardOutcome.PARRY && MartialSkills.parryUnlocked(level);
        boolean iframeDeflect = perfectDodge && !parryGuard && iframeDeflectUnlocked(level);
        return parryGuard || iframeDeflect;
    }

    private static GuardOutcome requirePerfectDefenseCombo(LivingEntity victim, GuardOutcome outcome) {
        if ((outcome == GuardOutcome.PERFECT_BLOCK || outcome == GuardOutcome.PARRY)
                && !hasPerfectDefenseCombo(victim)) {
            return GuardOutcome.NORMAL_BLOCK;
        }
        return outcome;
    }

    public static boolean emitGuardCooldownFeedback(LivingEntity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        long now = entity.tickCount;
        long lastFx = entity.getPersistentData().getLong("jjkbrp_guard_notready_fx");
        if (now - lastFx < 8L) {
            return true;
        }
        entity.getPersistentData().putLong("jjkbrp_guard_notready_fx", now);
        playGuardNotReadyFeedback(level, entity);
        return true;
    }

    private static void suppressBaseGuardAnimation(LivingEntity entity, int ticks) {
        if (entity == null) {
            return;
        }
        long until = entity.tickCount + Math.max(1, ticks);
        CompoundTag data = entity.getPersistentData();
        data.putLong(ComboConstants.KEY_SUPPRESS_BASE_GUARD_ANIM_UNTIL,
                Math.max(data.getLong(ComboConstants.KEY_SUPPRESS_BASE_GUARD_ANIM_UNTIL), until));
    }

    public static GuardOutcome handleEarlyPerfectGuard(LivingEntity victim, DamageSource damageSource) {
        if (victim == null || damageSource == null) return GuardOutcome.NONE;
        if (!(victim.level() instanceof ServerLevel level)) return GuardOutcome.NONE;
        if (!isGuarding(victim)) return GuardOutcome.NONE;

        CombatFeelConfig.Guard guardConfig = CombatFeelConfig.snapshot(level).guard();
        if (!hasValidGuardStart(victim)) {
            return GuardOutcome.NONE;
        }
        CombatFeelTypes.GuardProfile profile = guardProfile(victim, guardConfig);
        long guardStart = victim.getPersistentData().getLong(ComboConstants.KEY_GUARD_START_TICK);
        int guardDeltaTicks = (int) (victim.tickCount - guardStart);
        GuardOutcome outcome = classify(true, guardDeltaTicks, profile.perfectWindowTicks(),
                profile.parryWindowTicks(), guardConfig.perfectBlockEnabled(), guardConfig.parryEnabled(),
                profile.parryUnlocked(), false);
        outcome = requirePerfectDefenseCombo(victim, outcome);
        if (outcome != GuardOutcome.PERFECT_BLOCK && outcome != GuardOutcome.PARRY) {
            return GuardOutcome.NONE;
        }

        Entity source = damageSource.getEntity();
        Entity directSource = damageSource.getDirectEntity();
        Entity projectileSource = deflectableSource(damageSource);
        boolean incomingSkillDamage = isIncomingSkillDamage(damageSource);

        if (incomingSkillDamage) {
            if (outcome == GuardOutcome.PARRY
                    && isDeflectableProjectileLike(projectileSource)
                    && guardConfig.projectileDeflectEnabled()
                    && hasDeflectCounterCombo(victim)
                    && trySpendAndDeflectProjectile(level, victim, projectileSource, guardConfig, true)) {
                return outcome;
            }
            // A projectile/technique that cannot be redirected must pass through to LivingHurtEvent,
            // where it is reduced instead of being negated by the perfect guard attack hook.
            return GuardOutcome.NONE;
        }

        if (outcome == GuardOutcome.PERFECT_BLOCK && guardConfig.parryEnabled()
                && !profile.parryUnlocked() && guardDeltaTicks <= profile.parryWindowTicks()) {
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.GUARD_BRANCH_LOCKED);
            return outcome;
        }

        if (outcome != GuardOutcome.PARRY) {
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
            return outcome;
        }

        LivingEntity meleeAttacker = meleeAutoCounterAttacker(damageSource, victim, source, directSource);
        if (meleeAttacker != null) {
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
            suppressBaseGuardAnimation(victim, 16);
            if (guardConfig.autoCounterEnabled()
                    && hasDeflectCounterCombo(victim)
                    && ComboHandler.triggerAutoCounter(level, victim, meleeAttacker, profile.autoCounterHits())) {
                spendDeflectCounterCombo(victim);
                emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.AUTO_COUNTER);
            }
        } else if (isLikelyRangedTechniqueDamage(damageSource, source instanceof LivingEntity living ? living : null)) {
            return GuardOutcome.NONE;
        } else {
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
        }
        return outcome;
    }

    /**
     * Server-side orchestration of a guarded hit: classifies the guard by timing, mutates the
     * {@link LivingHurtEvent}, fires Auto_Counter / Projectile_Deflect on a parry, emits feedback, and
     * queues the guard while it is on cooldown.
     *
     * <p>Safe to call unconditionally from {@code MartialCombatEvents.onLivingHurt}: it no-ops on the
     * client, when the perfect-block gamerule is disabled, or when the victim is not actually guarding.</p>
     *
     * @param event  the hurt event being resolved
     * @param victim the guarding entity taking the hit
     * @param source the attacking entity (may be {@code null} for environmental damage)
     * @return the classified {@link GuardOutcome} (e.g. {@link GuardOutcome#PERFECT_BLOCK} /
     *         {@link GuardOutcome#PARRY}) so callers can award defensive XP; {@link GuardOutcome#NONE}
     *         for every no-op path (client side, gamerule disabled, not guarding)
     */
    public static GuardOutcome handleGuardedHit(LivingHurtEvent event, LivingEntity victim, Entity source) {
        if (event == null || victim == null) return GuardOutcome.NONE;
        if (!(victim.level() instanceof ServerLevel level)) return GuardOutcome.NONE;
        if (!isGuarding(victim)) return GuardOutcome.NONE;

        CombatFeelConfig.Guard guardConfig = CombatFeelConfig.snapshot(level).guard();
        if (!hasValidGuardStart(victim)) {
            return GuardOutcome.NORMAL_BLOCK;
        }

        CombatFeelTypes.GuardProfile profile = guardProfile(victim, guardConfig);

        long guardStart = victim.getPersistentData().getLong(ComboConstants.KEY_GUARD_START_TICK);
        int guardDeltaTicks = (int) (victim.tickCount - guardStart);

        // An ALREADY-ACTIVE guard (isGuarding(victim) confirmed above) always blocks by TIMING. The
        // COOLDOWN_TIME_GUARD effect only gates RE-ACTIVATING a guard (see queueGuardRequest /
        // StartGuardProcedureMixin); it must NOT disable an active guard's block/perfect-block/parry.
        // So we pass onCooldown=false here regardless of the guard cooldown effect.
        GuardOutcome outcome = classify(true, guardDeltaTicks, profile.perfectWindowTicks(), profile.parryWindowTicks(),
                guardConfig.perfectBlockEnabled(), guardConfig.parryEnabled(), profile.parryUnlocked(), false);
        outcome = requirePerfectDefenseCombo(victim, outcome);

        // Diagnostics (gated by jjkbrpMartialDebugEnabled): surfaces the exact classification so testing can
        // tell apart NORMAL_BLOCK / PERFECT_BLOCK / PARRY and confirm whether the parry branch is unlocked.
        if (victim instanceof ServerPlayer dbgPlayer
                && AddonGameRules.enabled(level, AddonGameRules.MARTIAL_DEBUG_ENABLED)) {
            dbgPlayer.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "\u00a7e[Guard] " + outcome + " \u00a77delta=" + guardDeltaTicks
                            + " parryW=" + profile.parryWindowTicks() + " perfW=" + profile.perfectWindowTicks()
                            + " parryUnlocked=" + profile.parryUnlocked()), false);
        }

        // Unreachable from the active-guard path now that onCooldown is always false above; kept as a
        // harmless guard against future refactors. The queue-on-START path stays in StartGuardProcedureMixin.
        if (outcome == GuardOutcome.ON_COOLDOWN) {
            queueGuardRequest(victim);
            return outcome;
        }
        if (outcome == GuardOutcome.NONE) {
            return outcome;
        }

        float incomingDamage = event.getAmount();

        if (outcome == GuardOutcome.NORMAL_BLOCK) {
            // The BASE MOD already fully handles a plain (non-perfect) block in WhenEntityTakesDamageProcedure
            // (LivingAttackEvent): it cancels the original hit and re-deals (damage - storedDamage, where
            // storedDamage = 9 + guardAmp*6 scaled by Strength) and plays its own guard FX. Re-applying the
            // addon's block ratio here reduced the damage a SECOND time (double-reduction) and stacked a
            // duplicate block sound/particles. So a normal block is left entirely to the base mod; the addon
            // only layers the perfect-block / parry / deflect mechanics (below) on top.
            return outcome;
        }

        Entity projectileSource = deflectableSource(event.getSource());
        boolean incomingSkillDamage = isIncomingSkillDamage(event.getSource());
        if (incomingSkillDamage) {
            boolean deflected = outcome == GuardOutcome.PARRY
                    && isDeflectableProjectileLike(projectileSource)
                    && guardConfig.projectileDeflectEnabled()
                    && hasDeflectCounterCombo(victim)
                    && trySpendAndDeflectProjectile(level, victim, projectileSource, guardConfig, false);
            float remainingDamage = deflected
                    ? 0.0f
                    : (float) (incomingDamage * guardConfig.overpowerProjectileDamageRemainingRatio());
            event.setAmount(remainingDamage);
            event.setCanceled(remainingDamage <= 0.0f);
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
            if (outcome == GuardOutcome.PERFECT_BLOCK && guardConfig.parryEnabled()
                    && !profile.parryUnlocked() && guardDeltaTicks <= profile.parryWindowTicks()) {
                emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.GUARD_BRANCH_LOCKED);
            }
            return outcome;
        }

        if (outcome != GuardOutcome.PARRY) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
            // Guard_Branch unlock indicator: a player below PARRY_UNLOCK_LEVEL who timed the parry window
            // correctly is downgraded to PERFECT_BLOCK above (damage still negated, preservation 3.7/3.8).
            // Emit a distinct, observable "parry still locked" signal so the player can tell this apart from
            // an ordinary perfect block (Requirements 2.7, 2.8).
            if (outcome == GuardOutcome.PERFECT_BLOCK && guardConfig.parryEnabled()
                    && !profile.parryUnlocked() && guardDeltaTicks <= profile.parryWindowTicks()) {
                emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.GUARD_BRANCH_LOCKED);
            }
            return outcome;
        }

        // Parry consequences
        Entity directSource = event.getSource().getDirectEntity();
        {
            LivingEntity meleeAttacker = meleeAutoCounterAttacker(event.getSource(), victim, source, directSource);
            if (meleeAttacker == null) {
                if (guardConfig.projectileDeflectEnabled()
                        && isLikelyRangedTechniqueDamage(event.getSource(),
                        source instanceof LivingEntity living ? living : null)) {
                    event.setAmount((float) (incomingDamage
                            * guardConfig.overpowerProjectileDamageRemainingRatio()));
                    event.setCanceled(false);
                    emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
                    return outcome;
                }
                return GuardOutcome.NONE;
            }
            event.setAmount(0.0f);
            event.setCanceled(true);
            emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.PERFECT_BLOCK);
            // Physical melee parry -> Auto_Counter Light_Chain.
            suppressBaseGuardAnimation(victim, 16);
            if (guardConfig.autoCounterEnabled()
                    && hasDeflectCounterCombo(victim)
                    && ComboHandler.triggerAutoCounter(level, victim, meleeAttacker, profile.autoCounterHits())) {
                spendDeflectCounterCombo(victim);
                emitFeedback(level, victim, CombatFeelTypes.CombatFeedbackType.AUTO_COUNTER);
            }
        }
        return outcome;
    }

    /**
     * Applies the mastery-level projectile deflect consequence on a
     * <b>Perfect_Dodge</b> i-frame negate. Dodge deflect is intentionally stricter than guard parry
     * and only unlocks at max Guard Refinement. The dodge i-frame already negated the damage
     * (the caller cancels the hit); this only adds the projectile response. No-op when locked/disabled.
     *
     * <p>Current projectile deflect resolves immediately. If a held reflect animation is added later,
     * this hook is the extension point for a catch, hold, and launch-back sequence.</p>
     */
    public static void applyPerfectDodgeParry(LivingEntity victim, Entity source, Entity directSource) {
        if (victim == null || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        CombatFeelConfig.Guard cfg = CombatFeelConfig.snapshot(level).guard();
        if (!cfg.parryEnabled() || !iframeDeflectUnlocked(victim)) {
            return;
        }
        Entity projectileSource = isDeflectableProjectileLike(directSource)
                ? directSource
                : (isDeflectableProjectileLike(source) ? source : null);
        if (isDeflectableProjectileLike(projectileSource)) {
            if (cfg.projectileDeflectEnabled()
                    && hasDeflectCounterCombo(victim)
                    && trySpendAndDeflectProjectile(level, victim, projectileSource, cfg, false)) {
                return;
            }
            return;
        }
        // Perfect dodge i-frames are evasive, not a melee parry. They may deflect a real projectile above,
        // but they must not start the beatdown-style melee counter chain.
    }

    private static LivingEntity meleeAutoCounterAttacker(DamageSource damageSource, LivingEntity victim,
                                                         Entity source, Entity directSource) {
        if (!(source instanceof LivingEntity attacker) || attacker == victim) {
            return null;
        }
        if (directSource != null && directSource != source && directSource != attacker) {
            return null;
        }
        if (isLikelyRangedTechniqueDamage(damageSource, attacker)) {
            return null;
        }
        return attacker;
    }

    private static boolean isLikelyRangedTechniqueDamage(DamageSource damageSource, LivingEntity attacker) {
        if (attacker == null) {
            return false;
        }
        if (ComboHandler.isMartialPhysicalRangeAttack(attacker)
                || attacker.getPersistentData().getBoolean(ComboConstants.KEY_INTERNAL_STRIKE)) {
            return false;
        }
        CompoundTag data = attacker.getPersistentData();
        boolean hasRange = data.contains("Range") && data.getDouble("Range") > 0.0D;
        boolean hasProjectileType = data.contains("projectile_type")
                && Math.abs(data.getDouble("projectile_type")) > 1.0e-6D;
        boolean hasEffect = data.contains("effect") && Math.abs(data.getDouble("effect")) > 1.0e-6D;
        boolean domainAttack = data.getBoolean("DomainAttack");
        String msg = damageSource == null ? "" : damageSource.getMsgId();
        boolean curseDamage = msg != null && msg.toLowerCase(java.util.Locale.ROOT).contains("curse");
        return domainAttack || curseDamage || hasRange || hasProjectileType || hasEffect;
    }

    private static boolean hasValidGuardStart(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        long guardStart = entity.getPersistentData().getLong(ComboConstants.KEY_GUARD_START_TICK);
        return hasValidGuardStart(guardStart, entity.tickCount);
    }

    static boolean hasValidGuardStart(long guardStartTick, int entityTick) {
        return guardStartTick > 0L && guardStartTick <= entityTick;
    }

    private static boolean isIncomingSkillDamage(DamageSource damageSource) {
        if (damageSource == null) {
            return false;
        }
        if (isDeflectableProjectileLike(deflectableSource(damageSource))) {
            return true;
        }
        Entity source = damageSource.getEntity();
        return source instanceof LivingEntity living && isLikelyRangedTechniqueDamage(damageSource, living);
    }

    /**
     * Deflect (or fall back to reducing) a parried projectile.
     *
     * <ul>
     *     <li>{@code power <= threshold}: hold the projectile briefly, push its path sideways past
     *         the defender while preserving speed, and negate this hit's damage.</li>
     *     <li>{@code power > threshold}: do not deflect; the caller already negated the parry damage, so
     *         this only marks the projectile as untracked. (Damage reduction for the over-threshold case
     *         is handled by the normal-block path.)</li>
     * </ul>
     *
     * <p>A {@code null} projectile is treated as a perfect block (no-op here, no NPE). Non-{@code Projectile}
     * sources never reach this method.</p>
     *
     * @param parrier               the entity performing the parry
     * @param projectile            the projectile being parried (may be {@code null})
     * @param deflectPowerThreshold the Deflect_Power_Threshold
     * @return {@code true} if the projectile was deflected, {@code false} otherwise
     */
    private static boolean deflectProjectile(LivingEntity parrier, Projectile projectile,
                                             double deflectPowerThreshold) {
        return deflectProjectileLike(parrier, projectile, deflectPowerThreshold);
    }

    private static boolean deflectProjectileLike(LivingEntity parrier, Entity projectileEntity,
                                                 double deflectPowerThreshold) {
        if (parrier == null || projectileEntity == null) return false;
        if (!(parrier.level() instanceof ServerLevel level)) return false;
        if (!isDeflectableProjectileLike(projectileEntity)) return false;

        if (!canDeflect(projectileLikePower(projectileEntity), deflectPowerThreshold)) {
            return false;
        }

        Vec3 current = projectileLikeVelocity(projectileEntity);
        double speed = current.length();
        if (speed < 1.0e-3) {
            speed = 1.0;
        }

        int sideSign = parrier.getRandom().nextBoolean() ? 1 : -1;
        Vec3 redirected = glancingDeflectVelocity(parrier, current, speed, sideSign);
        Vec3 release = glancingDeflectReleasePosition(parrier, projectileEntity, redirected, sideSign);
        projectileEntity.teleportTo(release.x, release.y, release.z);
        projectileEntity.getPersistentData().putBoolean("Stop", false);
        projectileEntity.getPersistentData().putBoolean(KEY_DEFLECT_HOLDING, false);
        projectileEntity.getPersistentData().putString(KEY_DEFLECT_SAFE_TARGET_UUID, parrier.getStringUUID());
        projectileEntity.getPersistentData().putLong(KEY_DEFLECT_SAFE_UNTIL, level.getGameTime() + 16L);
        projectileEntity.setDeltaMovement(redirected);
        setProjectileLikePower(projectileEntity, redirected);
        syncScriptedProjectileAfterDeflect(projectileEntity, redirected);
        orientProjectileLike(projectileEntity, redirected);
        projectileEntity.hasImpulse = true;
        projectileEntity.hurtMarked = true;
        keepDeflectPose(parrier);
        ComboHandler.playNamedEntityAnimation(level, parrier, deflectAnimation(parrier), true);
        parrier.getPersistentData().putLong(ComboConstants.KEY_ANIMATION_CLEAR_TICK,
                Math.max(parrier.getPersistentData().getLong(ComboConstants.KEY_ANIMATION_CLEAR_TICK),
                        level.getGameTime() + DEFLECT_ANIMATION_LOCK_TICKS));
        return true;
    }

    private static void spendDeflectCounterCombo(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        spendDeflectCounterCombo(entity.getPersistentData());
    }

    static int comboPoolForCost(CompoundTag data) {
        if (data == null) {
            return 0;
        }
        return Math.max(0, data.contains(ComboConstants.KEY_COMBO_COUNT)
                ? data.getInt(ComboConstants.KEY_COMBO_COUNT)
                : data.getInt(ComboConstants.KEY_HIT_COUNT));
    }

    static int spendDeflectCounterCombo(CompoundTag data) {
        if (data == null) {
            return 0;
        }
        int combo = Math.max(0, comboPoolForCost(data) - DEFLECT_COUNTER_COMBO_COST);
        data.putInt(ComboConstants.KEY_COMBO_COUNT, combo);
        return combo;
    }

    private static String deflectAnimation(LivingEntity entity) {
        return entity != null && entity.getRandom().nextBoolean()
                ? ANIM_GUARD_DEFLECT_R
                : ANIM_GUARD_DEFLECT_L;
    }

    private static void keepDeflectPose(LivingEntity parrier) {
        if (parrier == null) {
            return;
        }
        parrier.setShiftKeyDown(false);
        parrier.setSprinting(false);
        parrier.setSwimming(false);
        parrier.setPose(net.minecraft.world.entity.Pose.STANDING);
        parrier.getPersistentData().putBoolean("PRESS_Z", false);
        if (parrier instanceof ServerPlayer player) {
            ModNetworking.sendSneakSuppress(player, DEFLECT_ANIMATION_LOCK_TICKS * 50 + 250);
        }
        suppressBaseGuardAnimation(parrier, DEFLECT_ANIMATION_LOCK_TICKS);
        parrier.getPersistentData().putLong(ComboConstants.KEY_ANIMATION_CLEAR_TICK,
                Math.max(parrier.getPersistentData().getLong(ComboConstants.KEY_ANIMATION_CLEAR_TICK),
                        parrier.level().getGameTime() + DEFLECT_ANIMATION_LOCK_TICKS));
    }

    private static Entity deflectableSource(DamageSource source) {
        if (source == null) {
            return null;
        }
        Entity direct = source.getDirectEntity();
        if (isDeflectableProjectileLike(direct)) {
            return direct;
        }
        Entity ownerOrSource = source.getEntity();
        return isDeflectableProjectileLike(ownerOrSource) ? ownerOrSource : null;
    }

    public static void tickDelayedDeflects(ServerLevel level) {
        // Deflect is immediate now; this hook is retained for callers from older tick paths.
    }

    private static Vec3 glancingDeflectVelocity(LivingEntity parrier, Vec3 originalVelocity, double originalSpeed,
                                                int sideSign) {
        Vec3 back = rearwardDeflectDirection(parrier, originalVelocity);
        Vec3 side = sideDeflectDirection(back, sideSign);
        double speed = Math.max(0.35, originalSpeed);
        double vertical = originalVelocity == null ? 0.0 : Math.max(-0.18, Math.min(0.22, originalVelocity.y * 0.2));
        Vec3 direction = back.scale(0.92).add(side.scale(0.24)).add(0.0, 0.04 + vertical, 0.0);
        if (direction.lengthSqr() < 1.0e-6) {
            direction = back;
        }
        return direction.normalize().scale(speed);
    }

    private static Vec3 glancingDeflectReleasePosition(LivingEntity parrier, Entity projectileEntity,
                                                       Vec3 redirected, int sideSign) {
        if (projectileEntity == null) {
            return Vec3.ZERO;
        }
        if (parrier == null) {
            return projectileEntity.position();
        }
        Vec3 back = rearwardDeflectDirection(parrier, redirected);
        Vec3 side = sideDeflectDirection(back, sideSign);
        Vec3 projectilePos = projectileEntity.position();
        Vec3 defenderCenter = parrier.position().add(0.0, Math.max(0.75, parrier.getBbHeight() * 0.58), 0.0);
        double sideOffset = Math.max(0.9, parrier.getBbWidth() * 0.5 + 0.75);
        double[] backOffsets = {1.15, 1.7, 2.25};
        for (double backOffset : backOffsets) {
            Vec3 candidate = defenderCenter.add(back.scale(backOffset)).add(side.scale(sideOffset)).add(0.0, 0.08, 0.0);
            if (isClearDeflectRelease(projectileEntity, candidate)) {
                return candidate;
            }
        }
        Vec3 fallback = defenderCenter.add(back.scale(backOffsets[0])).add(side.scale(sideOffset)).add(0.0, 0.08, 0.0);
        if (projectilePos.distanceToSqr(defenderCenter) <= 4.0) {
            return fallback;
        }
        return projectilePos.add(back.scale(0.75)).add(side.scale(0.35));
    }

    private static Vec3 rearwardDeflectDirection(LivingEntity parrier, Vec3 fallbackVelocity) {
        if (parrier != null) {
            Vec3 look = parrier.getLookAngle();
            Vec3 horizontalLook = new Vec3(look.x, 0.0, look.z);
            if (horizontalLook.lengthSqr() > 1.0e-6) {
                return horizontalLook.normalize().scale(-1.0);
            }
        }
        Vec3 fallback = fallbackVelocity == null ? Vec3.ZERO : new Vec3(fallbackVelocity.x, 0.0, fallbackVelocity.z);
        if (fallback.lengthSqr() > 1.0e-6) {
            return fallback.normalize();
        }
        return new Vec3(0.0, 0.0, 1.0);
    }

    private static Vec3 sideDeflectDirection(Vec3 back, int sideSign) {
        Vec3 base = back == null || back.lengthSqr() < 1.0e-6 ? new Vec3(0.0, 0.0, 1.0) : back.normalize();
        return new Vec3(-base.z, 0.0, base.x).normalize().scale(sideSign >= 0 ? 1.0 : -1.0);
    }

    private static boolean isClearDeflectRelease(Entity projectileEntity, Vec3 candidate) {
        if (projectileEntity == null || candidate == null || projectileEntity.level() == null) {
            return false;
        }
        Vec3 delta = candidate.subtract(projectileEntity.position());
        return projectileEntity.level().noCollision(projectileEntity, projectileEntity.getBoundingBox().move(delta));
    }

    private static boolean isDeflectableProjectileLike(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (isGojoLimitlessProjectile(entity)) {
            return false;
        }
        if (entity instanceof Projectile
                || isJjcRangedAmmo(entity)
                || entity instanceof BloodBallEntity
                || entity instanceof BulletBloodProjectileEntity
                || entity instanceof BulletBallProjectileEntity
                || entity instanceof BulletCannonProjectileEntity
                || entity instanceof BulletCursePowerProjectileEntity
                || entity instanceof BulletEyeEntity
                || entity instanceof BulletFlameProjectileEntity
                || entity instanceof BulletHumanProjectileEntity
                || entity instanceof BulletKitchenKnifeEntity
                || entity instanceof BulletKnifeEntity
                || entity instanceof BulletNailEntity
                || entity instanceof BulletPistolEntity
                || entity instanceof BulletSkeletonProjectileEntity
                || entity instanceof BulletSkullEntity
                || entity instanceof BulletToothEntity
                || entity instanceof EnergyBallWhiteEntity
                || entity instanceof EntityAttackSlashEntity
                || entity instanceof EntityEyeRantaEntity
                || entity instanceof EntitySkullEntity
                || entity instanceof EntitySlashEntity
                || entity instanceof FlameArrowEntity
                || entity instanceof GarudaBallEntity
                || entity instanceof IceSpearEntity
                || entity instanceof IceSpear2Entity
                || entity instanceof LiquidMetalEntity
                || entity instanceof MeteorEntity
                || entity instanceof BodyRepelEntity
                || entity instanceof PureLoveCannonEntity
                || entity instanceof ProjectileSlashEntity
                || entity instanceof RedEntity
                || entity instanceof PurpleEntity
                || entity instanceof RockFragmentEntity
                || entity instanceof WoodenBall1Entity
                || entity instanceof BloodShardEntity) {
            return true;
        }
        if (entity instanceof LivingEntity) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.contains("Damage")) {
            return true;
        }
        boolean hasPowerNbt = data.contains("x_power") || data.contains("y_power") || data.contains("z_power")
                || data.contains("OWNER_UUID") || data.contains("owner") || data.contains("cnt6");
        return hasPowerNbt && projectileLikeVelocity(entity).lengthSqr() > 1.0e-6;
    }

    private static boolean isGojoLimitlessProjectile(Entity entity) {
        return entity instanceof BlueEntity;
    }

    private static boolean isJjcRangedAmmo(Entity entity) {
        if (entity == null) {
            return false;
        }
        TagKey<EntityType<?>> rangedAmmoTag =
                TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge", "ranged_ammo"));
        return entity.getType().is(rangedAmmoTag);
    }

    private static double projectileLikePower(Entity entity) {
        if (entity == null) {
            return 0.0;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.contains("Damage")) {
            return Math.max(0.0, data.getDouble("Damage"));
        }
        if (entity instanceof Projectile projectile) {
            return projectilePower(projectile);
        }
        double speed = projectileLikeVelocity(entity).length();
        return speed > 1.0e-3 ? speed : 1.0;
    }

    private static Vec3 projectileLikeVelocity(Entity entity) {
        if (entity == null) {
            return Vec3.ZERO;
        }
        Vec3 current = entity.getDeltaMovement();
        if (current.lengthSqr() > 1.0e-6) {
            return current;
        }
        CompoundTag data = entity.getPersistentData();
        Vec3 nbtPower = new Vec3(data.getDouble("x_power"), data.getDouble("y_power"), data.getDouble("z_power"));
        return nbtPower.lengthSqr() > 1.0e-6 ? nbtPower : current;
    }

    private static void setProjectileLikePower(Entity entity, Vec3 power) {
        if (entity == null || power == null) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        data.putDouble("x_power", power.x);
        data.putDouble("y_power", power.y);
        data.putDouble("z_power", power.z);
        if (data.contains("cnt6")) {
            data.putDouble("cnt6", Math.max(1.0, data.getDouble("cnt6")));
        }
    }

    private static void syncScriptedProjectileAfterDeflect(Entity entity, Vec3 power) {
        if (entity == null || power == null || power.lengthSqr() < 1.0e-6) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        Vec3 direction = power.normalize();
        double speed = Math.max(0.35, power.length());
        if (entity instanceof BodyRepelEntity) {
            data.putDouble("x_pos", power.x);
            data.putDouble("y_pos", power.y);
            data.putDouble("z_pos", power.z);
        } else if (shouldSyncPositionNbt(entity, data)) {
            data.putDouble("x_pos", entity.getX());
            data.putDouble("y_pos", entity.getY());
            data.putDouble("z_pos", entity.getZ());
        }
        if (entity instanceof BloodShardEntity shard) {
            shard.redirectFlight(power);
        }
    }

    private static boolean shouldSyncPositionNbt(Entity entity, CompoundTag data) {
        if (entity == null || data == null) {
            return false;
        }
        if (!(data.contains("x_pos") || data.contains("y_pos") || data.contains("z_pos"))) {
            return false;
        }
        return !(entity instanceof LivingEntity)
                || entity instanceof PureLoveCannonEntity;
    }

    private static void orientProjectileLike(Entity entity, Vec3 direction) {
        if (entity == null || direction == null || direction.lengthSqr() < 1.0e-6) {
            return;
        }
        Vec3 norm = direction.normalize();
        double horizontal = Math.sqrt(norm.x * norm.x + norm.z * norm.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(norm.z, norm.x)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(norm.y, horizontal)));
        entity.setYRot(yaw);
        entity.setXRot(pitch);
        entity.yRotO = yaw;
        entity.xRotO = pitch;
    }

    /** Effective "power" of a projectile: arrow base damage if available, else its speed-based estimate. */
    private static double projectilePower(Projectile projectile) {
        if (projectile instanceof AbstractArrow arrow) {
            return arrow.getBaseDamage();
        }
        // Fall back to a velocity-derived estimate for non-arrow projectiles.
        return projectile.getDeltaMovement().length();
    }

    /**
     * Emit distinct VFX + sound for a guard outcome, keyed by {@link CombatFeelTypes.CombatFeedbackType}
     * so each combat event (normal block, perfect block, auto-counter, projectile deflect) is visually and
     * audibly distinguishable (Requirements 2.7, 2.8; Property 30).
     */
    private static void emitFeedback(ServerLevel level, LivingEntity entity,
                                     CombatFeelTypes.CombatFeedbackType type) {
        if (level == null || entity == null || type == null) {
            return;
        }
        double y = entity.getY() + entity.getBbHeight() * 0.6;
        switch (type) {
            case NORMAL_BLOCK -> {
                level.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK,
                        SoundSource.PLAYERS, 0.45f, 1.0f);
                level.sendParticles(ParticleTypes.CRIT, entity.getX(), y, entity.getZ(),
                        4, 0.35, 0.35, 0.35, 0.1);
            }
            case PERFECT_BLOCK -> {
                level.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BLOCK,
                        SoundSource.PLAYERS, 1.15f, 0.82f);
                level.playSound(null, entity.blockPosition(), SoundEvents.ANVIL_LAND,
                        SoundSource.PLAYERS, 0.45f, 1.45f);
                level.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT,
                        SoundSource.PLAYERS, 0.85f, 0.72f);
                level.sendParticles(ParticleTypes.ENCHANTED_HIT, entity.getX(), y, entity.getZ(),
                        18, 0.35, 0.35, 0.35, 0.28);
            }
            case AUTO_COUNTER -> {
                level.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 1.05f, 1.15f);
                level.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                        SoundSource.PLAYERS, 0.9f, 0.82f);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK,
                        entity.getX(), entity.getY() + entity.getBbHeight() * 0.7, entity.getZ(),
                        10, 0.45, 0.25, 0.45, 0.0);
            }
            case PROJECTILE_DEFLECT -> {
                level.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BLOCK,
                        SoundSource.PLAYERS, 1.0f, 0.72f);
                level.playSound(null, entity.blockPosition(), SoundEvents.TRIDENT_RETURN,
                        SoundSource.PLAYERS, 0.9f, 0.72f);
                level.playSound(null, entity.blockPosition(), SoundEvents.ANVIL_PLACE,
                        SoundSource.PLAYERS, 0.35f, 1.65f);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        entity.getX(), entity.getY() + entity.getBbHeight() * 0.7, entity.getZ(),
                        22, 0.4, 0.3, 0.4, 0.14);
            }
            case GUARD_BRANCH_LOCKED -> {
                // Distinct from PERFECT_BLOCK: a duller, lower "locked" chime + smoky/portal puff so the
                // player can observe the parry branch is still locked (Requirements 2.7, 2.8).
                level.playSound(null, entity.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.get(),
                        SoundSource.PLAYERS, 0.55f, 0.7f);
                level.sendParticles(ParticleTypes.SMOKE,
                        entity.getX(), entity.getY() + entity.getBbHeight() * 0.85, entity.getZ(),
                        6, 0.25, 0.2, 0.25, 0.01);
            }
            default -> { }
        }
    }

    /** Feedback signalling the guard fired while on cooldown and was only queued. */
    private static void playGuardNotReadyFeedback(ServerLevel level, LivingEntity entity) {
        level.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                SoundSource.PLAYERS, 0.5f, 0.55f);
    }
}
