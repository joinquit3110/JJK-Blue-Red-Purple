package net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi;

import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsConstructEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Fixed-root Great Serpent variant that extends, bites, holds, and returns one target. */
public final class OrochiEntity extends TenShadowsConstructEntity {
    private static final EntityDataAccessor<Float> HEAD_DISTANCE = SynchedEntityData.defineId(
            OrochiEntity.class, EntityDataSerializers.FLOAT);
    public static final int PHASE_ERUPT = 0;
    public static final int PHASE_LUNGE = 1;
    public static final int PHASE_HOLD = 2;
    public static final int PHASE_DRAG = 3;

    private static final int MANIFEST_TICKS = 7;
    private static final int DRAG_TICKS = 12;
    private static final double INITIAL_HEAD_HEIGHT = 1.05D;
    private static final double DEFAULT_LUNGE_SPEED = 1.15D;
    private static final float DEFAULT_BREAK_HARDNESS = 3.0F;
    private static final double DEFAULT_TARGET_DRIFT = 4.0D;
    private static final double INITIAL_FORWARD_RUN = 1.65D;

    private Vec3 eruptOrigin = Vec3.ZERO;
    private Vec3 headPosition = Vec3.ZERO;
    private Vec3 lungeAim = Vec3.ZERO;
    private Vec3 dragOrigin = Vec3.ZERO;
    private double biteDamagePerSecond = 4.0D;
    private double pullDistance = 2.5D;
    private double lungeSpeed = 1.15D;
    private double maximumTargetDrift = 4.0D;
    private float maximumBreakHardness = 3.0F;
    private int breakBudget = 12;
    private int remainingBreakBudget = 12;
    private int holdDuration = 80;
    private int phaseTicks;
    private int lungeTicks;
    private int maximumLungeTicks = 80;
    private Vec3 lastTargetPosition = Vec3.ZERO;
    private int pathAxis = -1;
    private int lastPathAxis = -1;
    private double pathRunRemaining;
    private double initialForwardRemaining;
    private double initialTargetDistance;

    public OrochiEntity(EntityType<? extends OrochiEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(HEAD_DISTANCE, 0.25F);
    }

    /** Rendered distance from the fixed manifestation root to the independently moving head. */
    public float headDistance() {
        return Math.max(0.25F, entityData.get(HEAD_DISTANCE));
    }

    /** Begins the channel. All tuning values are supplied by the caller, normally from gamerules. */
    public static OrochiEntity begin(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
                                     Vec3 fallbackAim, int breakBudget, int holdDuration,
                                     double biteDamagePerSecond, double pullDistance) {
        return begin(level, owner, target, fallbackAim, biteDamagePerSecond, pullDistance,
                breakBudget, holdDuration, DEFAULT_LUNGE_SPEED, DEFAULT_BREAK_HARDNESS, DEFAULT_TARGET_DRIFT);
    }

    /** Full movement and obstruction-tuning overload for tests and non-standard callers. */
    public static OrochiEntity begin(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
                                     Vec3 fallbackAim, double biteDamagePerSecond, double pullDistance,
                                     int breakBudget, int holdDuration, double lungeSpeed,
                                     float maximumBreakHardness, double maximumTargetDrift) {
        OrochiEntity orochi = TenShadowsEntities.OROCHI.get().create(level);
        if (orochi == null) {
            return null;
        }
        Vec3 forward = TenShadowsData.horizontalLook(owner);
        Vec3 origin = findManifestationRoot(level, owner, forward);
        orochi.setOwner(owner);
        orochi.setTargetEntity(target);
        TenShadowsData.markOwned(orochi, owner, 5);
        orochi.eruptOrigin = origin;
        // The manifestation never moves: its tail/root stays in front of the caster while the
        // independently synced head grows out of that point toward the victim.
        // Keep the tail rooted at the manifestation point, but start the biting head above the
        // floor. Centering the old head hitbox on the tail made it consume its break budget on the
        // ground beneath the caster and cancel before the model could visibly extend.
        orochi.headPosition = origin.add(0.0D, INITIAL_HEAD_HEIGHT, 0.0D);
        orochi.lungeAim = fallbackAim;
        orochi.biteDamagePerSecond = Math.max(0.0D, biteDamagePerSecond);
        orochi.pullDistance = Math.max(0.5D, pullDistance);
        orochi.breakBudget = Math.max(0, breakBudget);
        orochi.remainingBreakBudget = orochi.breakBudget;
        orochi.holdDuration = Math.max(1, holdDuration);
        orochi.lungeSpeed = Math.max(0.15D, lungeSpeed);
        orochi.maximumBreakHardness = Math.max(0.0F, maximumBreakHardness);
        orochi.maximumTargetDrift = Math.max(1.0D, maximumTargetDrift);
        Vec3 initialAim = target != null && target.isAlive()
                ? target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D)
                : fallbackAim;
        Vec3 initialDelta = initialAim.subtract(orochi.headPosition);
        orochi.initialTargetDistance = initialDelta.length();
        orochi.initialForwardRemaining = Math.min(INITIAL_FORWARD_RUN, orochi.initialTargetDistance);
        orochi.maximumLungeTicks = OrochiMotion.orthogonalLungeTimeout(
                initialDelta.x, initialDelta.y, initialDelta.z, orochi.lungeSpeed);
        orochi.lastTargetPosition = target == null ? Vec3.ZERO : target.position();
        orochi.setPos(origin.x, origin.y, origin.z);
        orochi.setYRot(owner.getYRot());
        orochi.setYBodyRot(owner.getYRot());
        orochi.moveHeadTo(orochi.headPosition);
        if (!level.addFreshEntity(orochi)) {
            orochi.discard();
            return null;
        }
        level.sendParticles(ParticleTypes.SQUID_INK, origin.x, origin.y + 0.16D, origin.z,
                18, 0.68D, 0.16D, 0.68D, 0.012D);
        level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                origin.x, origin.y + 0.34D, origin.z, 20, 0.58D, 0.48D, 0.58D, 0.018D);
        return orochi;
    }

    private static Vec3 findManifestationRoot(ServerLevel level, LivingEntity owner, Vec3 forward) {
        Vec3 source = owner.position().add(forward.scale(1.4D)).add(0.0D, 0.75D, 0.0D);
        Vec3 bottom = new Vec3(source.x, level.getMinBuildHeight() - 1.0D, source.z);
        HitResult hit = level.clip(new ClipContext(source, bottom, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        double y = hit.getType() == HitResult.Type.MISS ? owner.getY() + 0.08D
                : hit.getLocation().y + 0.04D;
        return new Vec3(source.x, y, source.z);
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel)) {
            discard();
            return;
        }
        LivingEntity owner = owner();
        if (owner == null || !owner.isAlive()
                || (constructMode() != PHASE_DRAG && !isCrouchHeld(owner))) {
            cancel(serverLevel);
            return;
        }
        if (constructMode() != PHASE_DRAG && !TenShadowsCosts.drainPerSecond(owner,
                TenShadowsRules.value(owner, TenShadowsRules.OROCHI_DRAIN, 20))) {
            cancel(serverLevel);
            return;
        }

        emitBodyAura(serverLevel);
        switch (constructMode()) {
            case PHASE_ERUPT -> tickErupt(serverLevel, owner);
            case PHASE_LUNGE -> tickLunge(serverLevel, owner);
            case PHASE_HOLD -> tickHold(serverLevel, owner);
            case PHASE_DRAG -> tickDrag(serverLevel, owner);
            default -> cancel(serverLevel);
        }
    }

    private void tickErupt(ServerLevel level, LivingEntity owner) {
        float progress = Mth.clamp((float) ++phaseTicks / (float) MANIFEST_TICKS, 0.0F, 1.0F);
        LivingEntity target = targetEntity();
        if (target != null && target.isAlive()) {
            lungeAim = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        }
        faceFromRoot(lungeAim.subtract(eruptOrigin), owner);
        moveHeadTo(headPosition);
        setConstructProgress(progress);
        level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                eruptOrigin.x, eruptOrigin.y + 0.28D, eruptOrigin.z,
                4, 0.46D, 0.22D, 0.46D, 0.01D);
        if (phaseTicks >= MANIFEST_TICKS) {
            level.sendParticles(ParticleTypes.SQUID_INK,
                    eruptOrigin.x, eruptOrigin.y + 0.22D, eruptOrigin.z,
                    12, 0.56D, 0.2D, 0.56D, 0.018D);
            if (target != null && target.isAlive()) {
                lungeAim = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
            }
            phaseTicks = 0;
            setConstructMode(PHASE_LUNGE);
        }
    }

    private void tickLunge(ServerLevel level, LivingEntity owner) {
        LivingEntity target = targetEntity();
        if (target != null) {
            if (!isValidTarget(owner, target)) {
                cancel(level);
                return;
            }
            if (lastTargetPosition.lengthSqr() > 1.0E-8D
                    && target.position().distanceToSqr(lastTargetPosition)
                    > maximumTargetDrift * maximumTargetDrift) {
                // Do not let a fixed-root manifestation snap across the world after a teleport.
                cancel(level);
                return;
            }
            lastTargetPosition = target.position();
            lungeAim = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        }

        if (++lungeTicks > maximumLungeTicks) {
            cancel(level);
            return;
        }

        Vec3 delta = lungeAim.subtract(headPosition);
        if (delta.lengthSqr() <= 0.01D) {
            moveHeadTo(lungeAim);
            if (target != null) {
                beginHold(level, target);
            } else {
                cancel(level);
            }
            return;
        }
        phaseTicks++;
        double currentSpeed = OrochiMotion.distanceScaledSpeed(
                lungeSpeed, initialTargetDistance, delta.length());
        Vec3 step = initialForwardRemaining > 1.0E-5D
                ? forwardOpeningStep(delta, currentSpeed) : orthogonalStep(delta, currentSpeed);
        Vec3 nextHead = headPosition.add(step);
        AABB sweptHead = headSweep(headPosition, nextHead);
        int broken = TenShadowsData.breakBlocks(level, this, sweptHead, remainingBreakBudget, maximumBreakHardness);
        remainingBreakBudget -= broken;
        if (!level.noCollision(this, headBox(nextHead))) {
            cancel(level);
            return;
        }

        moveHeadTo(nextHead);
        setConstructProgress(1.0F - (float) (delta.length() / Math.max(1.0D, lungeAim.distanceTo(eruptOrigin))));

        if (target == null) {
            LivingEntity contact = level.getEntitiesOfClass(LivingEntity.class, sweptHead.inflate(0.9D),
                    candidate -> TenShadowsData.canDamage(owner, candidate)).stream().findFirst().orElse(null);
            if (contact != null) {
                setTargetEntity(contact);
                beginHold(level, contact);
            }
        } else if (headBox(headPosition).inflate(1.0D).intersects(target.getBoundingBox())) {
            // Finish the final short run at the aimed bite point instead of grabbing from a visible gap.
            moveHeadTo(lungeAim);
            beginHold(level, target);
        }
    }

    private Vec3 forwardOpeningStep(Vec3 delta, double currentSpeed) {
        double distance = delta.length();
        if (distance <= 1.0E-8D) {
            initialForwardRemaining = 0.0D;
            return Vec3.ZERO;
        }
        double amount = Math.min(Math.min(currentSpeed, initialForwardRemaining), distance);
        initialForwardRemaining -= amount;
        return delta.scale(amount / distance);
    }

    private Vec3 orthogonalStep(Vec3 delta, double currentSpeed) {
        double distance = delta.length();
        if (distance <= 1.0E-8D) {
            return Vec3.ZERO;
        }
        if (pathRunRemaining <= 1.0E-5D || axisMagnitude(delta, pathAxis) <= 0.05D) {
            pathAxis = OrochiMotion.chooseOrthogonalAxis(delta.x, delta.y, delta.z, lastPathAxis);
            lastPathAxis = pathAxis;
            pathRunRemaining = OrochiMotion.readableRunLength(axisMagnitude(delta, pathAxis));
        }
        double remaining = axisComponent(delta, pathAxis);
        double magnitude = Math.min(Math.min(currentSpeed, Math.abs(remaining)), pathRunRemaining);
        double amount = Math.copySign(magnitude, remaining);
        pathRunRemaining -= magnitude;
        if (Math.abs(remaining) - magnitude <= 0.05D) {
            pathRunRemaining = 0.0D;
        }
        return switch (pathAxis) {
            case OrochiMotion.AXIS_X -> new Vec3(amount, 0.0D, 0.0D);
            case OrochiMotion.AXIS_Y -> new Vec3(0.0D, amount, 0.0D);
            default -> new Vec3(0.0D, 0.0D, amount);
        };
    }

    private static double axisMagnitude(Vec3 value, int axis) {
        return Math.abs(axisComponent(value, axis));
    }

    private static double axisComponent(Vec3 value, int axis) {
        return switch (axis) {
            case OrochiMotion.AXIS_X -> value.x;
            case OrochiMotion.AXIS_Y -> value.y;
            case OrochiMotion.AXIS_Z -> value.z;
            default -> 0.0D;
        };
    }

    private void beginHold(ServerLevel level, LivingEntity target) {
        ToadCombatController.breakTrapForVictim(target);
        noPhysics = true;
        phaseTicks = 0;
        setConstructMode(PHASE_HOLD);
        attachTarget(target);
        double hitY = target.getY() + target.getBbHeight() * 0.5D;
        level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                target.getX(), hitY, target.getZ(), 10, 0.48D, 0.42D, 0.48D, 0.025D);
        level.sendParticles(ParticleTypes.CLOUD, target.getX(), hitY, target.getZ(),
                12, 0.54D, 0.44D, 0.54D, 0.08D);
        level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), hitY, target.getZ(),
                1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    private void tickHold(ServerLevel level, LivingEntity owner) {
        LivingEntity target = targetEntity();
        if (!isValidTarget(owner, target) || target.distanceToSqr(biteAnchor()) > maximumTargetDrift * maximumTargetDrift) {
            cancel(level);
            return;
        }
        attachTarget(target);
        phaseTicks++;
        setConstructProgress((float) phaseTicks / (float) holdDuration);
        if (phaseTicks % 10 == 0 && biteDamagePerSecond > 0.0D) {
            target.invulnerableTime = 0;
            TenShadowsDamage.applyFinalCurseHit(level, this, target,
                    biteDamagePerSecond * 0.5D, 0.0D, true);
            double damageY = target.getY() + target.getBbHeight() * 0.55D;
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                    target.getX(), damageY, target.getZ(), 3, 0.22D, 0.18D, 0.22D, 0.02D);
            level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), damageY, target.getZ(),
                    1, 0.12D, 0.12D, 0.12D, 0.008D);
        }
        if (phaseTicks >= holdDuration) {
            dragOrigin = headPosition;
            phaseTicks = 0;
            setConstructMode(PHASE_DRAG);
        }
    }

    private void tickDrag(ServerLevel level, LivingEntity owner) {
        LivingEntity target = targetEntity();
        if (!isValidTarget(owner, target) || target.distanceToSqr(biteAnchor()) > maximumTargetDrift * maximumTargetDrift) {
            cancel(level);
            return;
        }
        float progress = Mth.clamp((float) ++phaseTicks / (float) DRAG_TICKS, 0.0F, 1.0F);
        Vec3 destination = owner.position().add(TenShadowsData.horizontalLook(owner).scale(pullDistance));
        Vec3 next = dragOrigin.lerp(destination, progress * progress * (3.0D - 2.0D * progress));
        moveHeadTo(next);
        attachTarget(target);
        setConstructProgress(progress);
        if (phaseTicks >= DRAG_TICKS) {
            Vec3 safeDestination = owner.position().add(TenShadowsData.horizontalLook(owner).scale(pullDistance));
            target.teleportTo(safeDestination.x, safeDestination.y + 0.1D, safeDestination.z);
            target.setDeltaMovement(Vec3.ZERO);
            target.fallDistance = 0.0F;
            finish(level);
        }
    }

    private void attachTarget(LivingEntity target) {
        Vec3 anchor = biteAnchor();
        target.teleportTo(anchor.x, anchor.y - target.getBbHeight() * 0.35D, anchor.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0F;
    }

    private Vec3 biteAnchor() {
        return headPosition;
    }

    private void moveHeadTo(Vec3 next) {
        Vec3 direction = next.subtract(eruptOrigin);
        faceFromRoot(direction, null);
        headPosition = next;
        entityData.set(HEAD_DISTANCE, (float) Math.max(0.25D, direction.length()));
    }

    private void faceFromRoot(Vec3 direction, @Nullable LivingEntity fallbackOwner) {
        if (direction.lengthSqr() <= 1.0E-6D) {
            if (fallbackOwner == null) {
                return;
            }
            direction = TenShadowsData.horizontalLook(fallbackOwner);
        }
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        setYRot((float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F);
        setYBodyRot(getYRot());
        setXRot((float) (-(Mth.atan2(direction.y, horizontal) * Mth.RAD_TO_DEG)));
    }

    private AABB headBox(Vec3 center) {
        return AABB.ofSize(center, 1.8D, 1.7D, 1.8D);
    }

    private AABB headSweep(Vec3 from, Vec3 to) {
        return new AABB(from, to).inflate(0.9D, 0.85D, 0.9D);
    }

    private boolean isCrouchHeld(LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        long inputTick = data.getLong(TenShadowsData.KEY_INPUT_TICK);
        if (inputTick > 0L && Math.abs(level().getGameTime() - inputTick) <= 4L) {
            return data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH);
        }
        return owner instanceof net.minecraft.world.entity.player.Player
                ? owner.isShiftKeyDown() : data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH);
    }

    private boolean isValidTarget(LivingEntity owner, @Nullable LivingEntity target) {
        return target != null && target.isAlive() && !target.isRemoved() && target.level() == level()
                && TenShadowsData.canDamage(owner, target);
    }

    private void emitBodyAura(ServerLevel level) {
        if ((tickCount & 1) == 0) {
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                    headPosition.x, headPosition.y, headPosition.z,
                    constructMode() == PHASE_LUNGE ? 2 : 1,
                    0.18D, 0.18D, 0.18D, 0.008D);
        }
        if (tickCount % 3 == 0) {
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                    eruptOrigin.x, eruptOrigin.y + 0.24D, eruptOrigin.z,
                    2, 0.38D, 0.14D, 0.38D, 0.008D);
        }
    }

    private void cancel(ServerLevel level) {
        level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                headPosition.x, headPosition.y, headPosition.z,
                12, 0.56D, 0.48D, 0.56D, 0.025D);
        level.sendParticles(ParticleTypes.SQUID_INK, eruptOrigin.x, eruptOrigin.y + 0.18D, eruptOrigin.z,
                10, 0.52D, 0.22D, 0.52D, 0.012D);
        startChannelCooldown();
        discard();
    }

    private void finish(ServerLevel level) {
        level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),
                headPosition.x, headPosition.y, headPosition.z,
                18, 0.68D, 0.56D, 0.68D, 0.03D);
        level.sendParticles(ParticleTypes.SQUID_INK, eruptOrigin.x, eruptOrigin.y + 0.18D, eruptOrigin.z,
                14, 0.62D, 0.28D, 0.62D, 0.015D);
        startChannelCooldown();
        discard();
    }

    private void startChannelCooldown() {
        LivingEntity owner = owner();
        if (owner != null) {
            TenShadowsCosts.startCooldown(owner, TenShadowsMove.OROCHI_GRAB);
        }
    }

    public int remainingBreakBudget() {
        return remainingBreakBudget;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        putVec(tag, "TsOrochiErupt", eruptOrigin);
        putVec(tag, "TsOrochiHead", headPosition);
        putVec(tag, "TsOrochiAim", lungeAim);
        putVec(tag, "TsOrochiDrag", dragOrigin);
        tag.putDouble("TsOrochiDps", biteDamagePerSecond);
        tag.putDouble("TsOrochiPull", pullDistance);
        tag.putDouble("TsOrochiSpeed", lungeSpeed);
        tag.putDouble("TsOrochiDrift", maximumTargetDrift);
        tag.putFloat("TsOrochiHardness", maximumBreakHardness);
        tag.putInt("TsOrochiBreakBudget", breakBudget);
        tag.putInt("TsOrochiBreakRemaining", remainingBreakBudget);
        tag.putInt("TsOrochiDuration", holdDuration);
        tag.putInt("TsOrochiPhaseTicks", phaseTicks);
        tag.putInt("TsOrochiLungeTicks", lungeTicks);
        tag.putInt("TsOrochiLungeMax", maximumLungeTicks);
        tag.putInt("TsOrochiPathAxis", pathAxis);
        tag.putInt("TsOrochiLastPathAxis", lastPathAxis);
        tag.putDouble("TsOrochiPathRunRemaining", pathRunRemaining);
        tag.putDouble("TsOrochiInitialForwardRemaining", initialForwardRemaining);
        tag.putDouble("TsOrochiInitialTargetDistance", initialTargetDistance);
        putVec(tag, "TsOrochiLastTarget", lastTargetPosition);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        eruptOrigin = getVec(tag, "TsOrochiErupt");
        headPosition = getVec(tag, "TsOrochiHead");
        lungeAim = getVec(tag, "TsOrochiAim");
        dragOrigin = getVec(tag, "TsOrochiDrag");
        biteDamagePerSecond = Math.max(0.0D, tag.getDouble("TsOrochiDps"));
        pullDistance = Math.max(0.5D, tag.getDouble("TsOrochiPull"));
        lungeSpeed = Math.max(0.15D, tag.getDouble("TsOrochiSpeed"));
        maximumTargetDrift = Math.max(1.0D, tag.getDouble("TsOrochiDrift"));
        maximumBreakHardness = Math.max(0.0F, tag.getFloat("TsOrochiHardness"));
        breakBudget = Math.max(0, tag.getInt("TsOrochiBreakBudget"));
        remainingBreakBudget = Math.max(0, tag.getInt("TsOrochiBreakRemaining"));
        holdDuration = Math.max(1, tag.getInt("TsOrochiDuration"));
        phaseTicks = Math.max(0, tag.getInt("TsOrochiPhaseTicks"));
        lungeTicks = Math.max(0, tag.getInt("TsOrochiLungeTicks"));
        maximumLungeTicks = Math.max(30, tag.getInt("TsOrochiLungeMax"));
        pathAxis = tag.contains("TsOrochiPathAxis") ? tag.getInt("TsOrochiPathAxis") : -1;
        lastPathAxis = tag.contains("TsOrochiLastPathAxis") ? tag.getInt("TsOrochiLastPathAxis") : -1;
        pathRunRemaining = Math.max(0.0D, tag.getDouble("TsOrochiPathRunRemaining"));
        initialForwardRemaining = Math.max(0.0D, tag.getDouble("TsOrochiInitialForwardRemaining"));
        initialTargetDistance = Math.max(0.0D, tag.getDouble("TsOrochiInitialTargetDistance"));
        lastTargetPosition = getVec(tag, "TsOrochiLastTarget");
        moveHeadTo(headPosition);
    }

    private static void putVec(CompoundTag tag, String key, Vec3 value) {
        tag.putDouble(key + "X", value.x);
        tag.putDouble(key + "Y", value.y);
        tag.putDouble(key + "Z", value.z);
    }

    private static Vec3 getVec(CompoundTag tag, String key) {
        return new Vec3(tag.getDouble(key + "X"), tag.getDouble(key + "Y"), tag.getDouble(key + "Z"));
    }
}
