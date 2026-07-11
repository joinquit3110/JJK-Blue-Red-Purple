package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.MartialSkills;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.StartGuardProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

public final class TenShadowsBehavior {
    private static final String KEY_DOG_DEFENSE_CD = "jjkbrp_ts_dog_defense_cd";

    private TenShadowsBehavior() {
    }

    public static void tick(LivingEntity owner) {
        if (owner == null || !(owner.level() instanceof ServerLevel level)
                || !TenShadowsRules.enabled(owner, TenShadowsRules.BEHAVIOR)) {
            return;
        }
        LivingEntity ally = TenShadowsTargeting.protectedAlly(owner);
        LivingEntity anchor = ally != null && ally.isAlive() ? ally : owner;
        List<Mob> summons = ownedSummonsNear(level, owner, anchor, 128.0D);
        boolean offensive = TenShadowsTargeting.offensive(owner);
        int range = TenShadowsRules.value(owner,
                offensive ? TenShadowsRules.OFFENSIVE_RANGE : TenShadowsRules.DEFENSIVE_REACT,
                offensive ? 24 : 10);
        for (Mob summon : summons) {
            LivingEntity currentTarget = summon.getTarget();
            if (currentTarget != null && (!TenShadowsData.isHostile(owner, currentTarget)
                    || currentTarget.distanceToSqr(anchor) > range * (double)range)) {
                summon.setTarget(null);
                summon.getNavigation().stop();
            }
            boolean deer = isType(summon, "round_deer");
            LivingEntity healTarget = anchor.getHealth() < anchor.getMaxHealth() ? anchor : owner;
            if (!offensive && TenShadowsRules.enabled(owner, TenShadowsRules.DEER_DEFENSE)
                    && deer && healTarget.getHealth() < healTarget.getMaxHealth()) {
                summon.setTarget(null);
                followAnchor(summon, anchor, TenShadowsRules.value(owner, TenShadowsRules.DEFENSIVE_NEAR, 6));
                if (owner.tickCount % 20 == 0) {
                    healTarget.heal(TenShadowsRules.value(owner, TenShadowsRules.DEER_HEAL_TENTHS, 10) / 10.0F);
                }
                continue;
            }

            LivingEntity locked = TenShadowsTargeting.lockedTarget(owner);
            LivingEntity target = isValidPriorityTarget(owner, anchor, locked, range)
                    ? locked
                    : offensive ? nearestHostile(level, owner, summon.position(), range)
                    : defensiveTarget(owner, anchor, level, range);
            if (target != null) {
                summon.setTarget(target);
            } else if (!offensive) {
                summon.setTarget(null);
            }
            followAnchor(summon, anchor, TenShadowsRules.value(owner, TenShadowsRules.DEFENSIVE_NEAR, 6));
        }
    }

    public static boolean interceptDamage(LivingEntity protectedEntity, DamageSource source, float amount) {
        if (protectedEntity == null || !(protectedEntity.level() instanceof ServerLevel level)) {
            return false;
        }
        LivingEntity owner = ownerProtecting(level, protectedEntity);
        if (owner == null || TenShadowsTargeting.offensive(owner)
                || !TenShadowsRules.enabled(owner, TenShadowsRules.BEHAVIOR)) {
            return false;
        }
        List<Mob> summons = ownedSummonsNear(level, owner, protectedEntity, 32.0D);
        long now = level.getGameTime();
        Mob dog = summons.stream().filter(e -> isType(e, "divine_dog_white") || isType(e, "divine_dog_black")
                || isType(e, "divine_dog_totality")).findFirst().orElse(null);
        boolean projectile = isProjectile(source);
        if (dog != null && TenShadowsRules.enabled(owner, TenShadowsRules.DOG_DEFENSE)
                && now >= owner.getPersistentData().getLong(KEY_DOG_DEFENSE_CD)
                && defenseReady(protectedEntity, projectile)) {
            owner.getPersistentData().putLong(KEY_DOG_DEFENSE_CD, now
                    + TenShadowsRules.value(owner, TenShadowsRules.DOG_DEFENSE_CD, 40));
            dog.setDeltaMovement(protectedEntity.position().subtract(dog.position()).normalize().scale(0.8D).add(0.0D, 0.25D, 0.0D));
            dog.hasImpulse = true;
            if (projectile) {
                grantDogDodge(protectedEntity, source);
            } else {
                StartGuardProcedure.execute(level, protectedEntity);
                protectedEntity.invulnerableTime = Math.max(protectedEntity.invulnerableTime, 10);
            }
            return true;
        }
        Mob rabbit = summons.stream().filter(e -> isType(e, "rabbit_escape")).findFirst().orElse(null);
        if (rabbit != null && TenShadowsRules.enabled(owner, TenShadowsRules.RABBIT_DEFENSE)) {
            Entity attacker = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
            Vec3 direction = attacker == null
                    ? TenShadowsData.horizontalLook(protectedEntity)
                    : attacker.position().subtract(protectedEntity.position());
            if (direction.lengthSqr() > 1.0E-6D) {
                direction = direction.normalize();
            }
            Vec3 wall = protectedEntity.position().add(direction.scale(1.15D));
            rabbit.teleportTo(wall.x, wall.y, wall.z);
            level.sendParticles(ParticleTypes.POOF, wall.x, wall.y + rabbit.getBbHeight() * 0.5D, wall.z,
                    18, 1.1D, 0.8D, 0.35D, 0.03D);
            rabbit.hurt(source, amount);
            return true;
        }
        Mob blocker = summons.stream().filter(e -> e.distanceToSqr(protectedEntity) <= 64.0D)
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(protectedEntity))).orElse(null);
        if (blocker != null) {
            blocker.hurt(source, amount);
            Entity attacker = source.getEntity();
            if (attacker != null) {
                Vec3 between = protectedEntity.position().add(attacker.position()).scale(0.5D);
                blocker.teleportTo(between.x, between.y, between.z);
            }
            return true;
        }
        return false;
    }

    public static List<Mob> ownedSummons(ServerLevel level, LivingEntity owner, double radius) {
        LivingEntity ally = TenShadowsTargeting.protectedAlly(owner);
        LivingEntity anchor = ally != null && ally.isAlive() ? ally : owner;
        return ownedSummonsNear(level, owner, anchor, radius);
    }

    /** Applies the same stance gate immediately when base AI tries to acquire a target. */
    public static boolean allowsTarget(LivingEntity owner, Mob summon, LivingEntity candidate) {
        if (owner == null || summon == null || candidate == null || !TenShadowsData.isHostile(owner, candidate)) {
            return false;
        }
        LivingEntity ally = TenShadowsTargeting.protectedAlly(owner);
        LivingEntity anchor = ally != null && ally.isAlive() ? ally : owner;
        int range = TenShadowsRules.value(owner,
                TenShadowsTargeting.offensive(owner) ? TenShadowsRules.OFFENSIVE_RANGE
                        : TenShadowsRules.DEFENSIVE_REACT,
                TenShadowsTargeting.offensive(owner) ? 24 : 10);
        return candidate.distanceToSqr(anchor) <= range * (double)range;
    }

    private static List<Mob> ownedSummonsNear(ServerLevel level, LivingEntity owner,
                                               LivingEntity anchor, double radius) {
        LinkedHashSet<Mob> summons = new LinkedHashSet<>(level.getEntitiesOfClass(Mob.class,
                owner.getBoundingBox().inflate(radius),
                e -> TenShadowsData.isBaseSummon(e) && TenShadowsData.isOwnedBy(e, owner)));
        if (anchor != owner) {
            summons.addAll(level.getEntitiesOfClass(Mob.class, anchor.getBoundingBox().inflate(radius),
                    e -> TenShadowsData.isBaseSummon(e) && TenShadowsData.isOwnedBy(e, owner)));
        }
        return List.copyOf(summons);
    }

    @Nullable
    private static LivingEntity ownerProtecting(ServerLevel level, LivingEntity protectedEntity) {
        if (protectedEntity.getPersistentData().getBoolean(TenShadowsTargeting.KEY_REVEAL)
                || protectedEntity.getPersistentData().contains(TenShadowsTargeting.KEY_STANCE)) {
            return protectedEntity;
        }
        return level.getEntitiesOfClass(LivingEntity.class, protectedEntity.getBoundingBox().inflate(128.0D),
                candidate -> candidate != protectedEntity
                        && candidate.getPersistentData().hasUUID(TenShadowsTargeting.KEY_ALLY)
                        && TenShadowsTargeting.protectedAlly(candidate) == protectedEntity)
                .stream().findFirst().orElse(null);
    }

    @Nullable
    private static LivingEntity defensiveTarget(LivingEntity owner, LivingEntity anchor, ServerLevel level, int range) {
        LivingEntity anchorAttacker = anchor.getLastHurtByMob();
        if (anchorAttacker != null && anchorAttacker.isAlive()
                && TenShadowsData.isHostile(owner, anchorAttacker)
                && anchorAttacker.distanceToSqr(anchor) <= range * range) {
            return anchorAttacker;
        }
        LivingEntity hurt = owner.getLastHurtMob();
        if (hurt != null && hurt.isAlive() && TenShadowsData.isHostile(owner, hurt)
                && hurt.distanceToSqr(anchor) <= range * range) {
            return hurt;
        }
        LivingEntity anchorHurt = anchor.getLastHurtMob();
        if (anchorHurt != null && anchorHurt.isAlive() && TenShadowsData.isHostile(owner, anchorHurt)
                && anchorHurt.distanceToSqr(anchor) <= range * range) {
            return anchorHurt;
        }
        return nearestHostile(level, owner, anchor.position(), range);
    }

    @Nullable
    private static LivingEntity nearestHostile(ServerLevel level, LivingEntity owner, Vec3 point, double range) {
        AABB box = AABB.ofSize(point, range * 2.0D, range * 2.0D, range * 2.0D);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> TenShadowsData.isHostile(owner, e)).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(point))).orElse(null);
    }

    private static void followAnchor(Mob summon, LivingEntity anchor, double nearRadius) {
        double distance = summon.distanceToSqr(anchor);
        if (distance > 48.0D * 48.0D) {
            Vec3 behind = anchor.position().subtract(TenShadowsData.horizontalLook(anchor).scale(2.0D));
            summon.teleportTo(behind.x, behind.y, behind.z);
        } else if (distance > nearRadius * nearRadius && summon.getTarget() == null) {
            summon.getNavigation().moveTo(anchor, 1.2D);
        }
    }

    private static boolean isType(Entity entity, String path) {
        var id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id != null && path.equals(id.getPath());
    }

    private static boolean isValidPriorityTarget(LivingEntity owner, LivingEntity anchor,
                                                 @Nullable LivingEntity target, double range) {
        return target != null && target.isAlive() && TenShadowsData.isHostile(owner, target)
                && target.distanceToSqr(anchor) <= range * range;
    }

    private static boolean isProjectile(DamageSource source) {
        return source.getDirectEntity() instanceof Projectile || source.is(DamageTypeTags.IS_PROJECTILE);
    }

    private static boolean defenseReady(LivingEntity protectedEntity, boolean projectile) {
        if (projectile) {
            return protectedEntity.getPersistentData().getLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL)
                    <= protectedEntity.tickCount;
        }
        return !protectedEntity.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get());
    }

    private static void grantDogDodge(LivingEntity protectedEntity, DamageSource source) {
        int iframeTicks = AddonGameRules.positiveInt(protectedEntity,
                AddonGameRules.MARTIAL_DODGE_IFRAME_TICKS, 10);
        int baseCooldown = AddonGameRules.positiveInt(protectedEntity,
                AddonGameRules.MARTIAL_DODGE_COOLDOWN_TICKS, 20);
        int cooldownTicks = MartialSkills.effectiveDodgeCooldown(protectedEntity, baseCooldown, 0);
        cooldownTicks = Math.max(0, cooldownTicks - 2 * MartialSkills.getLevel(protectedEntity,
                MartialSkills.Skill.DODGE_CONDITIONING));
        protectedEntity.getPersistentData().putLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL,
                protectedEntity.tickCount + cooldownTicks);
        protectedEntity.getPersistentData().putLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL,
                protectedEntity.tickCount + iframeTicks);
        protectedEntity.invulnerableTime = Math.max(protectedEntity.invulnerableTime, iframeTicks);
        AddonGlowManager.applyIframeGlow(protectedEntity, iframeTicks);

        Entity threat = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        Vec3 away = threat == null ? TenShadowsData.horizontalLook(protectedEntity).scale(-1.0D)
                : protectedEntity.position().subtract(threat.position());
        away = new Vec3(away.x, 0.0D, away.z);
        if (away.lengthSqr() < 1.0E-6D) {
            away = TenShadowsData.horizontalLook(protectedEntity).scale(-1.0D);
        } else {
            away = away.normalize();
        }
        Vec3 current = protectedEntity.getDeltaMovement();
        protectedEntity.setDeltaMovement(away.x * 0.8D, Math.max(current.y, 0.15D), away.z * 0.8D);
        protectedEntity.hasImpulse = true;
        protectedEntity.hurtMarked = true;
    }
}
