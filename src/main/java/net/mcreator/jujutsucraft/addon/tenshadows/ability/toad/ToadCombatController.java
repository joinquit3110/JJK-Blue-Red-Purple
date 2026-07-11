package net.mcreator.jujutsucraft.addon.tenshadows.ability.toad;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsBlockPolicy;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsTargeting;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Long/jab tongue attacks plus the three-Toad tongue trap. */
public final class ToadCombatController {
    private static final String KEY_LAST_LONG = "jjkbrp_ts_toad_last_long";
    private static final String KEY_LAST_JAB = "jjkbrp_ts_toad_last_jab";
    private static final String KEY_BARRAGE_SEQUENCE = "jjkbrp_ts_toad_barrage_sequence";
    private static final String KEY_BASE_ATTACK_ELIGIBLE_TICK = "jjkbrp_ts_toad_attack_eligible_tick";
    private static final String KEY_BASE_ATTACK_ELIGIBLE = "jjkbrp_ts_toad_attack_eligible";
    private static final String KEY_BARRAGE_ALLOWED = "jjkbrp_ts_toad_barrage_allowed";
    private static final String KEY_TRAP_GROUP = "jjkbrp_ts_toad_trap_group";
    private static final String KEY_TRAP_EXPIRES = "jjkbrp_ts_toad_trap_expires";
    private static final String KEY_TRAP_TARGET = "jjkbrp_ts_toad_trap_target";

    private ToadCombatController() {
    }

    public enum AttackKind {
        LONG,
        BARRAGE_JAB
    }

    public record AttackConfig(double longReach, double jabReach, double damageFraction,
                               int longCooldownTicks, int jabCadenceTicks) {
        public static final AttackConfig DEFAULT = new AttackConfig(9.0D, 4.5D, 0.5D, 10, 3);

        public AttackConfig {
            longReach = Math.max(0.5D, longReach);
            jabReach = Math.max(0.5D, jabReach);
            damageFraction = Math.max(0.0D, damageFraction);
            longCooldownTicks = Math.max(1, longCooldownTicks);
            jabCadenceTicks = Math.max(1, jabCadenceTicks);
        }
    }

    public interface Hooks {
        Hooks DEFAULT = new Hooks() {
            @Override
            public boolean canHit(ServerLevel level, LivingEntity rider, LivingEntity target) {
                return canTongueHit(rider, target);
            }

            @Override
            public boolean damage(ServerLevel level, ToadEntity toad, LivingEntity target, float damage) {
                LivingEntity owner = TenShadowsData.ownerOf(toad);
                if (owner != null && isNeutralVanillaTarget(owner, target)) {
                    return target.hurt(toad.damageSources().mobAttack(toad), damage);
                }
                return TenShadowsDamage.applyFinalCurseHit(level, toad, target, damage, 0.0D, true);
            }
        };

        default boolean canHit(ServerLevel level, LivingEntity rider, LivingEntity target) {
            return TenShadowsData.canDamage(rider, target);
        }

        default boolean damage(ServerLevel level, ToadEntity toad, LivingEntity target, float damage) {
            return TenShadowsDamage.applyFinalCurseHit(level, toad, target, damage, 0.0D, true);
        }

        default void onMiss(LivingEntity rider, AttackKind kind) {
        }
    }

    public record AttackResult(boolean consumed, boolean hit, LivingEntity target, float damage) {
        public static final AttackResult NOT_CONSUMED = new AttackResult(false, false, null, 0.0F);
    }

    /** Core-facing attack entry point; true means the rider's own attack animation should be cancelled. */
    public static boolean attack(LivingEntity rider, boolean barrage) {
        if (rider == null || !(rider.getVehicle() instanceof ToadEntity toad)
                || !ToadRideController.isControlledRide(rider)
                || !TenShadowsRules.enabled(rider, TenShadowsRules.TOAD_TONGUE)) {
            return false;
        }
        AttackConfig cfg = configFor(rider, 10, 4);
        return attack(toad, rider, barrage ? AttackKind.BARRAGE_JAB : AttackKind.LONG, cfg,
                Hooks.DEFAULT).consumed();
    }

    private static AttackConfig configFor(LivingEntity rider, int longCooldownTicks, int jabCadenceTicks) {
        return new AttackConfig(
                TenShadowsRules.value(rider, TenShadowsRules.TOAD_LONG_REACH_TENTHS, 90) / 10.0D,
                TenShadowsRules.value(rider, TenShadowsRules.TOAD_JAB_REACH_TENTHS, 45) / 10.0D,
                TenShadowsRules.value(rider, TenShadowsRules.TOAD_TONGUE_DAMAGE_PERCENT, 50) / 100.0D,
                longCooldownTicks, jabCadenceTicks);
    }

    /** Routes the original mod's Attack/Knockback/Barrage procedures without duplicating their counters. */
    public static boolean attackFromBaseProcedure(Entity entity) {
        if (!(entity instanceof LivingEntity rider) || rider.level().isClientSide) {
            return false;
        }
        // Target selection owns the base Attack fallback. Let its RangeAttack hook confirm the aim
        // instead of consuming the move as a tongue strike.
        if (rider.getPersistentData().getInt(TenShadowsTargeting.KEY_AIM_MODE)
                != TenShadowsTargeting.AIM_NONE) {
            return false;
        }
        if (!(rider.getVehicle() instanceof ToadEntity toad) || !ToadRideController.isControlledRide(rider)
                || !TenShadowsRules.enabled(rider, TenShadowsRules.TOAD_TONGUE)) {
            return false;
        }
        if (!capturedBaseAttackIsUsable(rider)) {
            suppressBaseCharge(rider);
            return true;
        }
        double barrageCounter = rider.getPersistentData().getDouble("cnt5");
        AttackKind kind = barrageCounter > 0.0D
                ? AttackKind.BARRAGE_JAB : AttackKind.LONG;
        // The original procedures own COOLDOWN_TIME_COMBAT and barrage cadence. The long strike is
        // latched for the base attack's full procedure window, while each scheduled barrage jab passes.
        // AttackContinue already decides exactly which barrage ticks are real hits. Do not thin that
        // authoritative cadence a second time inside the Toad replacement.
        boolean consumed = attack(toad, rider, kind,
                configFor(rider, 10, kind == AttackKind.BARRAGE_JAB ? 1 : 4), Hooks.DEFAULT).consumed();
        if (consumed && kind == AttackKind.LONG) {
            finishBaseAttack(rider);
        } else if (consumed) {
            suppressBaseCharge(rider);
        }
        return consumed;
    }

    /** Captures player cooldown state before the original procedure applies its own cooldown effect. */
    public static boolean captureBaseAttackEligibility(Entity entity) {
        if (!(entity instanceof LivingEntity rider) || !isControlledToadAttack(rider)) {
            return false;
        }
        CompoundTag data = rider.getPersistentData();
        boolean barrage = data.getDouble("cnt5") > 0.0D;
        boolean usable = barrage ? data.getBoolean(KEY_BARRAGE_ALLOWED) : !hasCombatCooldown(rider);
        data.putLong(KEY_BASE_ATTACK_ELIGIBLE_TICK, rider.level().getGameTime());
        data.putBoolean(KEY_BASE_ATTACK_ELIGIBLE, usable);
        if (!usable) {
            suppressBaseCharge(rider);
        }
        return !usable;
    }

    /** Rejects a newly-held Barrage if the player could not start a normal physical move. */
    public static boolean blockBarrageWhileCoolingDown(Entity entity) {
        if (!(entity instanceof LivingEntity rider) || !isControlledToadAttack(rider)) {
            return false;
        }
        CompoundTag data = rider.getPersistentData();
        if (data.getDouble("cnt5") <= 0.0D) {
            data.putBoolean(KEY_BARRAGE_ALLOWED, !hasCombatCooldown(rider));
        }
        boolean blocked = !data.getBoolean(KEY_BARRAGE_ALLOWED);
        if (blocked) {
            suppressBaseCharge(rider);
        }
        return blocked;
    }

    private static boolean capturedBaseAttackIsUsable(LivingEntity rider) {
        CompoundTag data = rider.getPersistentData();
        long now = rider.level().getGameTime();
        if (data.getLong(KEY_BASE_ATTACK_ELIGIBLE_TICK) == now) {
            return data.getBoolean(KEY_BASE_ATTACK_ELIGIBLE);
        }
        return data.getDouble("cnt5") > 0.0D
                ? data.getBoolean(KEY_BARRAGE_ALLOWED) : !hasCombatCooldown(rider);
    }

    private static boolean isControlledToadAttack(LivingEntity rider) {
        return rider.getVehicle() instanceof ToadEntity && ToadRideController.isControlledRide(rider)
                && TenShadowsRules.enabled(rider, TenShadowsRules.TOAD_TONGUE);
    }

    private static boolean hasCombatCooldown(LivingEntity rider) {
        return rider.hasEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
    }

    public static AttackResult attack(ToadEntity toad, LivingEntity rider, AttackKind kind,
                                      AttackConfig config, Hooks hooks) {
        if (toad == null || rider == null || kind == null || rider.getVehicle() != toad
                || !toad.isAlive()) {
            return AttackResult.NOT_CONSUMED;
        }
        AttackConfig cfg = config == null ? AttackConfig.DEFAULT : config;
        Hooks callbacks = hooks == null ? Hooks.DEFAULT : hooks;
        CompoundTag data = toad.getPersistentData();
        long now = toad.level().getGameTime();
        String cooldownKey = kind == AttackKind.LONG ? KEY_LAST_LONG : KEY_LAST_JAB;
        int cooldown = kind == AttackKind.LONG ? cfg.longCooldownTicks() : cfg.jabCadenceTicks();
        long previousAttack = data.getLong(cooldownKey);
        if (data.contains(cooldownKey) && now - previousAttack < cooldown) {
            return new AttackResult(true, false, null, 0.0F);
        }
        data.putLong(cooldownKey, now);

        double reach = kind == AttackKind.LONG ? cfg.longReach() : cfg.jabReach();
        ServerLevel level = (ServerLevel)toad.level();
        toad.setYRot(rider.getYRot());
        toad.setYHeadRot(rider.getYRot());
        toad.setYBodyRot(rider.getYRot());
        boolean barrage = kind == AttackKind.BARRAGE_JAB;
        double yawOffset = 0.0D;
        int sequence = 0;
        if (barrage) {
            sequence = now - previousAttack > 8L ? 0 : data.getInt(KEY_BARRAGE_SEQUENCE);
            yawOffset = barrageYawOffset(sequence);
            data.putInt(KEY_BARRAGE_SEQUENCE, sequence + 1);
        } else {
            data.remove(KEY_BARRAGE_SEQUENCE);
        }
        Vec3 aimedEnd = tongueAimEnd(level, toad, rider, reach, yawOffset, barrage);
        LivingEntity target = findTongueTarget(level, toad, rider, aimedEnd, callbacks);
        ToadRideController.playTongueAnimation(toad, barrage, sequence);
        toad.level().playSound(null, toad.blockPosition(), SoundEvents.FROG_TONGUE,
                SoundSource.NEUTRAL, kind == AttackKind.LONG ? 1.0F : 0.65F,
                kind == AttackKind.LONG ? 0.72F : 1.25F);
        if (target != null) {
            aimedEnd = target.getBoundingBox().getCenter();
        }
        TongueEntity.spawnStrike(level, rider, toad, target, aimedEnd,
                barrage ? 4 : 10, reach + 2.0D);
        if (rider instanceof Player player && kind == AttackKind.LONG) {
            player.resetAttackStrengthTicker();
        }
        if (target == null) {
            callbacks.onMiss(rider, kind);
            return new AttackResult(true, false, null, 0.0F);
        }

        double baseDamage = toad.getAttribute(Attributes.ATTACK_DAMAGE) == null
                ? 1.0D : toad.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float damage = (float) Math.max(0.0D, baseDamage * cfg.damageFraction());
        boolean hit = callbacks.damage(level, toad, target, damage);
        if (hit && kind == AttackKind.LONG) {
            ComboHandler.onDelegatedPhysicalHitLanded(level, rider, target);
        }
        if (hit) {
            Vec3 impact = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.ITEM_SLIME, impact.x, impact.y, impact.z,
                    barrage ? 5 : 10, 0.3D, 0.25D, 0.3D, 0.055D);
            level.sendParticles(ParticleTypes.POOF, impact.x, impact.y, impact.z,
                    barrage ? 3 : 6, 0.25D, 0.2D, 0.25D, 0.04D);
            level.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH,
                    SoundSource.NEUTRAL, barrage ? 0.45F : 0.75F, barrage ? 1.3F : 0.82F);
        }
        return new AttackResult(true, hit, target, hit ? damage : 0.0F);
    }

    /** Spawns three base Toads and one independently damageable TongueEntity per Toad. */
    public static boolean spawnTrap(ServerLevel level, LivingEntity owner, LivingEntity target,
                                    double ringRadius, double tongueHealth, int duration) {
        if (level == null || owner == null || target == null || !target.isAlive()) {
            return false;
        }
        UUID group = UUID.randomUUID();
        List<ToadEntity> toads = new ArrayList<>();
        List<TongueEntity> tongues = new ArrayList<>();
        double radius = Math.max(6.0D, ringRadius);
        int timeoutTicks = Math.max(0, duration);
        long expires = timeoutTicks == 0 ? 0L : level.getGameTime() + timeoutTicks;

        for (int i = 0; i < 3; i++) {
            double angle = Math.PI * 2.0D * i / 3.0D;
            double x = target.getX() + Math.cos(angle) * radius;
            double z = target.getZ() + Math.sin(angle) * radius;
            double y = groundY(level, target, x, z);
            Entity raw = JujutsucraftModEntities.TOAD.get().create(level, null, null,
                    BlockPos.containing(x, y, z), MobSpawnType.MOB_SUMMONED, false, false);
            if (!(raw instanceof ToadEntity toad)) {
                cleanup(toads, tongues);
                return false;
            }
            float yaw = (float) (Math.toDegrees(Math.atan2(target.getZ() - z, target.getX() - x)) - 90.0D);
            toad.moveTo(x, y, z, yaw, 0.0F);
            TenShadowsData.markOwned(toad, owner, 6);
            CompoundTag data = toad.getPersistentData();
            data.putUUID(KEY_TRAP_GROUP, group);
            data.putUUID(KEY_TRAP_TARGET, target.getUUID());
            if (expires > 0L) {
                data.putLong(KEY_TRAP_EXPIRES, expires);
            }
            data.putDouble("cnt_follow", -1_000_000.0D);
            data.putDouble("cnt_x", -1_000_000.0D);
            data.putDouble("skill", -1_000.0D);
            data.putBoolean("flag_despawn", false);
            toad.setNoAi(true);
            toad.setNoGravity(true);
            toad.setInvulnerable(true);
            if (!level.addFreshEntity(toad)) {
                toad.discard();
                cleanup(toads, tongues);
                return false;
            }
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                    toad.getX(), toad.getY() + toad.getBbHeight() * 0.45D, toad.getZ(),
                    18, 0.7D, 0.5D, 0.7D, 0.035D);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                    toad.getX(), toad.getY() + 0.25D, toad.getZ(), 14,
                    0.6D, 0.32D, 0.6D, 0.055D);
            if (i == 0) {
                level.playSound(null, toad.blockPosition(),
                        net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsSounds.SHADOW_LAUNCH.get(),
                        SoundSource.PLAYERS, 1.0F, 0.76F);
            }
            toad.getEntityData().set(ToadEntity.SHOOT, true);
            toad.setAnimation("empty");
            toads.add(toad);

            TongueEntity tongue = TongueEntity.spawn(level, owner, toad, target, (float) tongueHealth,
                    timeoutTicks, radius + 6.0D);
            if (tongue == null) {
                cleanup(toads, tongues);
                return false;
            }
            tongue.setGroupId(group);
            tongues.add(tongue);
        }
        // Claim the victim immediately so same-tick knockback or hard control can dismiss the trap.
        TongueEntity.maintainFreeze(target, group, target.position());
        return true;
    }

    /** Keeps trap Toads active until every tether is broken or an invalid-state safety cleanup fires. */
    public static boolean tickTagged(ToadEntity toad) {
        if (toad == null || !(toad.level() instanceof ServerLevel level) || !isTrapToad(toad)) {
            return false;
        }
        CompoundTag data = toad.getPersistentData();
        UUID group = data.hasUUID(KEY_TRAP_GROUP) ? data.getUUID(KEY_TRAP_GROUP) : null;
        UUID targetId = data.hasUUID(KEY_TRAP_TARGET) ? data.getUUID(KEY_TRAP_TARGET) : null;
        Entity target = targetId == null ? null : level.getEntity(targetId);
        LivingEntity livingTarget = target instanceof LivingEntity living ? living : null;
        boolean tongueAlive = group != null && !level.getEntitiesOfClass(TongueEntity.class,
                toad.getBoundingBox().inflate(128.0D), tongue -> tongue.isAlive()
                        && tongue.groupId().filter(group::equals).isPresent()).isEmpty();
        long expires = data.getLong(KEY_TRAP_EXPIRES);
        boolean timedOut = expires > 0L && level.getGameTime() >= expires;
        if (timedOut || livingTarget == null || !livingTarget.isAlive() || !tongueAlive) {
            releaseTrapGroup(level, group, livingTarget);
            return true;
        }
        toad.setDeltaMovement(Vec3.ZERO);
        toad.setNoAi(true);
        toad.setNoGravity(true);
        toad.setInvulnerable(true);
        if (toad.getHealth() < toad.getMaxHealth()) {
            dismissTrapToadOnHit(toad);
            return true;
        }
        toad.setTarget(null);
        toad.getNavigation().stop();
        double dx = target.getX() - toad.getX();
        double dz = target.getZ() - toad.getZ();
        float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        toad.setYRot(yaw);
        toad.setYHeadRot(yaw);
        toad.setYBodyRot(yaw);
        boolean ownTongueAlive = level.getEntitiesOfClass(TongueEntity.class,
                toad.getBoundingBox().inflate(128.0D), tongue -> tongue.isAlive()
                        && tongue.anchorId().filter(toad.getUUID()::equals).isPresent()).stream().findAny().isPresent();
        toad.getEntityData().set(ToadEntity.SHOOT, ownTongueAlive);
        toad.setAnimation("empty");
        return true;
    }

    /** Tongue melee is direct physical aim: passive vanilla mobs are valid, ownership/allies are not. */
    static boolean canTongueHit(LivingEntity rider, LivingEntity target) {
        if (rider == null || target == null || target == rider || !target.isAlive()
                || TenShadowsData.isOwnedBy(target, rider)
                || rider.isAlliedTo(target) || target.isAlliedTo(rider)
                || TenShadowsTargeting.protectedAlly(rider) == target) {
            return false;
        }
        return TenShadowsData.canDamage(rider, target) || isNeutralVanillaTarget(rider, target);
    }

    private static boolean isNeutralVanillaTarget(LivingEntity owner, LivingEntity target) {
        return owner != null && target != null && !(target instanceof Player)
                && "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace())
                && !TenShadowsData.isHostile(owner, target)
                && !owner.isAlliedTo(target) && !target.isAlliedTo(owner)
                && !TenShadowsData.isOwnedBy(target, owner);
    }

    public static boolean isTrapToad(Entity entity) {
        return entity instanceof ToadEntity && entity.getPersistentData().hasUUID(KEY_TRAP_GROUP);
    }

    /** A hit removes that trap Toad and its tether; the final tether releases immediately. */
    public static boolean dismissTrapToadOnHit(ToadEntity toad) {
        if (toad == null || !(toad.level() instanceof ServerLevel level) || !isTrapToad(toad)) {
            return false;
        }
        CompoundTag data = toad.getPersistentData();
        UUID group = data.getUUID(KEY_TRAP_GROUP);
        UUID targetId = data.hasUUID(KEY_TRAP_TARGET) ? data.getUUID(KEY_TRAP_TARGET) : null;
        level.getEntitiesOfClass(TongueEntity.class, worldBounds(level),
                        tongue -> tongue.anchorId().filter(toad.getUUID()::equals).isPresent())
                .forEach(ToadCombatController::dismissTrapEntity);
        dismissTrapEntity(toad, true);

        if (!hasLiveTrapTongue(level, group)) {
            Entity target = targetId == null ? null : level.getEntity(targetId);
            releaseTrapGroup(level, group, target instanceof LivingEntity living ? living : null);
        }
        return true;
    }

    /** Directly breaking the final tongue releases the victim on that tick. */
    public static void onTrapTongueRemoved(TongueEntity removed) {
        if (removed == null || !(removed.level() instanceof ServerLevel level)) {
            return;
        }
        UUID group = removed.groupId().orElse(null);
        LivingEntity target = removed.heldTarget();
        Entity anchor = removed.anchorEntity();
        if (anchor instanceof ToadEntity toad && isTrapToad(toad)) {
            dismissTrapEntity(toad, true);
        }
        if (group == null || hasLiveTrapTongueExcept(level, group, removed)) {
            return;
        }
        releaseTrapGroup(level, group, target);
    }

    /** Clears stale victim freeze if all tethers vanished without reaching their normal callback. */
    public static void cleanupBrokenTrapForVictim(LivingEntity victim) {
        if (victim == null || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        UUID group = TongueEntity.frozenGroup(victim).orElse(null);
        if (group == null) {
            return;
        }
        boolean liveTether = !level.getEntitiesOfClass(TongueEntity.class,
                victim.getBoundingBox().inflate(192.0D), tongue -> tongue.isAlive()
                        && tongue.groupId().filter(group::equals).isPresent()).isEmpty();
        if (!liveTether) {
            breakTrapForVictim(victim);
        }
    }

    /** Stronger displacement and hard-control effects interrupt every Toad trap on this victim. */
    public static boolean breakTrapForVictim(LivingEntity victim) {
        if (victim == null || !(victim.level() instanceof ServerLevel victimLevel)) {
            return false;
        }
        Set<UUID> groups = new LinkedHashSet<>();
        TongueEntity.frozenGroup(victim).ifPresent(groups::add);
        victimLevel.getEntitiesOfClass(TongueEntity.class, victim.getBoundingBox().inflate(192.0D),
                        tongue -> tongue.constructMode() == TongueEntity.MODE_TRAP
                                && tongue.targetId().filter(victim.getUUID()::equals).isPresent())
                .forEach(tongue -> tongue.groupId().ifPresent(groups::add));
        if (groups.isEmpty()) {
            return false;
        }
        for (UUID group : groups) {
            TongueEntity.releaseFreeze(victim, group);
        }
        for (ServerLevel trapLevel : victimLevel.getServer().getAllLevels()) {
            for (UUID group : groups) {
                discardTrapGroup(trapLevel, group);
            }
        }
        return true;
    }

    private static LivingEntity findTongueTarget(ServerLevel level, ToadEntity toad, LivingEntity rider,
                                                  Vec3 end, Hooks hooks) {
        Vec3 origin = TongueEntity.mouthPoint(toad, 1.0F);
        AABB query = new AABB(origin, end).inflate(1.0D);
        return level.getEntitiesOfClass(LivingEntity.class, query,
                        target -> target != rider && target != rider.getVehicle() && target.isAlive()
                                && hooks.canHit(level, rider, target)
                                && target.getBoundingBox().inflate(0.45D).clip(origin, end).isPresent())
                .stream().min(Comparator.comparingDouble(target -> target.distanceToSqr(origin))).orElse(null);
    }

    /** The visible tongue stops at the first solid block instead of always using a hardcoded length. */
    private static Vec3 tongueAimEnd(ServerLevel level, ToadEntity toad, LivingEntity rider,
                                     double reach, double yawOffsetDegrees, boolean barrage) {
        Vec3 origin = TongueEntity.mouthPoint(toad, 1.0F);
        Vec3 look = forwardAim(toad.getYRot(), rider.getXRot(), yawOffsetDegrees);
        Vec3 maximum = origin.add(look.scale(Math.max(0.5D, reach)));
        Vec3 traceStart = origin;
        int breakBudget = barrage ? 1 : 2;
        float maximumHardness = barrage ? 0.25F : 1.5F;
        while (true) {
            HitResult hit = level.clip(new ClipContext(traceStart, maximum, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, rider));
            if (!(hit instanceof BlockHitResult blockHit)) {
                return maximum;
            }
            BlockPos pos = blockHit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            float hardness = state.getDestroySpeed(level, pos);
            if (breakBudget-- <= 0 || hardness < 0.0F || hardness > maximumHardness
                    || !TenShadowsBlockPolicy.breakBlock(level, pos, rider, maximumHardness)) {
                return blockHit.getLocation();
            }
            level.sendParticles(ParticleTypes.POOF, blockHit.getLocation().x, blockHit.getLocation().y,
                    blockHit.getLocation().z, barrage ? 3 : 7, 0.22D, 0.22D, 0.22D, 0.04D);
            level.playSound(null, pos, SoundEvents.FROG_TONGUE, SoundSource.NEUTRAL,
                    barrage ? 0.35F : 0.55F, barrage ? 1.35F : 0.78F);
            traceStart = blockHit.getLocation().add(look.scale(0.08D));
            if (traceStart.distanceToSqr(maximum) < 0.04D) {
                return maximum;
            }
        }
    }

    static Vec3 forwardAim(float toadYaw, float riderPitch, double yawOffsetDegrees) {
        double yaw = Math.toRadians(toadYaw + yawOffsetDegrees);
        double pitch = Math.toRadians(Math.max(-60.0F, Math.min(60.0F, riderPitch)));
        double horizontal = Math.cos(pitch);
        return new Vec3(-Math.sin(yaw) * horizontal, -Math.sin(pitch),
                Math.cos(yaw) * horizontal).normalize();
    }

    private static double groundY(ServerLevel level, LivingEntity target, double x, double z) {
        Vec3 start = new Vec3(x, target.getY() + 5.0D, z);
        Vec3 end = new Vec3(x, target.getY() - 12.0D, z);
        HitResult hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, target));
        return hit.getType() == HitResult.Type.MISS ? target.getY() : hit.getLocation().y + 0.05D;
    }

    /** AttackWeakPunch normally advances these counters; the tongue replacement completes immediately. */
    private static void finishBaseAttack(LivingEntity rider) {
        CompoundTag data = rider.getPersistentData();
        data.putDouble("skill", 0.0D);
        data.putDouble("cnt1", 0.0D);
        data.putDouble("cnt2", 0.0D);
        data.putDouble("cnt6", 0.0D);
        data.putBoolean("PRESS_Z", false);
        data.putBoolean("attack", true);
    }

    /** Prevents the original held attack from leaking charge particles/state into Toad Barrage. */
    private static void suppressBaseCharge(LivingEntity rider) {
        CompoundTag data = rider.getPersistentData();
        data.putBoolean("PRESS_Z", false);
        data.putDouble("cnt6", 0.0D);
    }

    static double barrageYawOffset(int sequence) {
        double[] fan = {-18.0D, 18.0D, -9.0D, 9.0D, 0.0D};
        return fan[Math.floorMod(sequence, fan.length)];
    }

    private static Vec3 rotateYaw(Vec3 direction, double radians) {
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        return new Vec3(direction.x * cosine - direction.z * sine, direction.y,
                direction.x * sine + direction.z * cosine).normalize();
    }

    private static void cleanup(List<ToadEntity> toads, List<TongueEntity> tongues) {
        tongues.forEach(ToadCombatController::dismissTrapEntity);
        toads.forEach(ToadCombatController::dismissTrapEntity);
    }

    private static void discardTrapGroup(ServerLevel level, UUID group) {
        if (group == null) {
            return;
        }
        AABB world = worldBounds(level);
        level.getEntitiesOfClass(ToadEntity.class, world, toad -> toad.getPersistentData().hasUUID(KEY_TRAP_GROUP)
                && group.equals(toad.getPersistentData().getUUID(KEY_TRAP_GROUP)))
                .forEach(ToadCombatController::dismissTrapEntity);
        level.getEntitiesOfClass(TongueEntity.class, world,
                tongue -> tongue.groupId().filter(group::equals).isPresent())
                .forEach(ToadCombatController::dismissTrapEntity);
    }

    private static boolean hasLiveTrapTongue(ServerLevel level, UUID group) {
        if (group == null) {
            return false;
        }
        AABB world = worldBounds(level);
        return !level.getEntitiesOfClass(TongueEntity.class, world,
                tongue -> tongue.isAlive() && tongue.groupId().filter(group::equals).isPresent()).isEmpty();
    }

    private static boolean hasLiveTrapTongueExcept(ServerLevel level, UUID group, TongueEntity removed) {
        if (group == null) {
            return false;
        }
        AABB world = worldBounds(level);
        return !level.getEntitiesOfClass(TongueEntity.class, world,
                tongue -> tongue != removed && tongue.isAlive()
                        && tongue.groupId().filter(group::equals).isPresent()).isEmpty();
    }

    private static AABB worldBounds(ServerLevel level) {
        return new AABB(-30_000_000.0D, level.getMinBuildHeight(), -30_000_000.0D,
                30_000_000.0D, level.getMaxBuildHeight(), 30_000_000.0D);
    }

    private static void releaseTrapGroup(ServerLevel level, UUID group, LivingEntity target) {
        if (target != null) {
            TongueEntity.releaseFreeze(target, group);
        }
        discardTrapGroup(level, group);
    }

    private static void dismissTrapEntity(Entity entity) {
        dismissTrapEntity(entity, false);
    }

    private static void dismissTrapEntity(Entity entity, boolean struck) {
        if (entity != null && entity.level() instanceof ServerLevel level) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                    entity.getX(), entity.getY() + entity.getBbHeight() * 0.42D, entity.getZ(),
                    entity instanceof ToadEntity ? 16 : 6, 0.55D, 0.38D, 0.55D, 0.035D);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                    entity.getX(), entity.getY() + 0.2D, entity.getZ(),
                    entity instanceof ToadEntity ? 12 : 5, 0.45D, 0.25D, 0.45D, 0.05D);
            if (entity instanceof ToadEntity) {
                if (struck) {
                    level.sendParticles(ParticleTypes.ITEM_SLIME,
                            entity.getX(), entity.getY() + entity.getBbHeight() * 0.45D, entity.getZ(),
                            18, 0.55D, 0.42D, 0.55D, 0.09D);
                    level.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                            entity.getX(), entity.getY() + entity.getBbHeight() * 0.55D, entity.getZ(),
                            6, 0.4D, 0.3D, 0.4D, 0.08D);
                    level.playSound(null, entity.blockPosition(), SoundEvents.FROG_HURT,
                            SoundSource.PLAYERS, 0.95F, 0.82F);
                    level.playSound(null, entity.blockPosition(), SoundEvents.SLIME_HURT,
                            SoundSource.PLAYERS, 0.65F, 1.1F);
                } else {
                    level.playSound(null, entity.blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                            SoundSource.PLAYERS, 0.55F, 0.82F);
                }
            }
        }
        if (entity != null) {
            entity.discard();
        }
    }
}
