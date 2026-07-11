package net.mcreator.jujutsucraft.addon.tenshadows;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.water.PiercingWaterController;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowHoundEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi.OrochiEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

public final class TenShadowsActivation {
    private static final int INPUT_FRESH_TICKS = 5;
    private static final int SHIFT_CAST_LATCH_TICKS = 20;

    private TenShadowsActivation() {
    }

    public static boolean intercept(LevelAccessor world, Entity casterEntity) {
        if (!(world instanceof ServerLevel level) || !(casterEntity instanceof LivingEntity caster)
                || !shiftVariantRequested(caster) || !TenShadowsRules.enabled(caster, TenShadowsRules.MASTER)) {
            return false;
        }
        int skill = (int)Math.round(caster.getPersistentData().getDouble("skill"));
        TenShadowsMove move = resolve(skill, caster);
        if (move == null) {
            clearShiftCast(caster);
            return false;
        }
        if (!featureEnabled(caster, move)) {
            clearShiftCast(caster);
            return false;
        }
        double aimRange = castAimRange(caster, move);
        TenShadowsTargeting.CastAim castAim = usesRedAim(move)
                ? TenShadowsTargeting.resolveCastAim(caster, aimRange)
                : new TenShadowsTargeting.CastAim(null, TenShadowsTargeting.aimPoint(caster, aimRange));
        LivingEntity target = castAim.target();
        if (move == TenShadowsMove.TOAD_TRAP && target == null) {
            TenShadowsCosts.refundOriginalCastCost(caster);
            TenShadowsCosts.rollbackOriginalCastCooldown(caster);
            TenShadowsMessages.error(caster, "No RED hostile is available for the Toad trap");
            clearExecution(caster);
            return true;
        }
        if (alreadyActive(level, caster, move)) {
            TenShadowsCosts.refundOriginalCastCost(caster);
            TenShadowsCosts.rollbackOriginalCastCooldown(caster);
            clearExecution(caster);
            return true;
        }
        if (!TenShadowsCosts.tryStartFromOriginalCast(caster, move)) {
            TenShadowsCosts.rollbackOriginalCastCooldown(caster);
            clearExecution(caster);
            return true;
        }
        if (!executeStartedMove(level, caster, move, target, castAim.point())) {
            TenShadowsCosts.rollbackStart(caster, move);
            TenShadowsCosts.rollbackOriginalCastCooldown(caster);
            TenShadowsMessages.error(caster, "The shikigami failed to manifest");
        } else {
            TenShadowsTechniqueText.show(caster, move);
        }
        return true;
    }

    private static boolean executeStartedMove(ServerLevel level, LivingEntity caster,
                                              TenShadowsMove move, LivingEntity target, Vec3 aim) {
        seedHeldInput(caster);
        boolean started;
        try {
            started = switch (move) {
            case SHADOW_HOUNDS -> {
                double damage = TenShadowsDamage.blackDogBarrageHit(caster,
                        TenShadowsRules.value(caster, TenShadowsRules.DOG_DAMAGE_PERCENT, 150));
                yield ShadowHoundEntity.spawnBarrage(level, caster, target, aim, damage,
                        TenShadowsRules.value(caster, TenShadowsRules.DOG_ZONE_RADIUS_TENTHS, 30) / 10.0D,
                        TenShadowsRules.value(caster, TenShadowsRules.DOG_ZONE_DURATION, 120));
            }
            case RABBIT_SURF -> RabbitWaveEntity.spawnSurf(level, caster,
                    TenShadowsRules.value(caster, TenShadowsRules.RABBIT_LIFT, 10),
                    TenShadowsRules.value(caster, TenShadowsRules.RABBIT_DURATION, 120),
                    TenShadowsRules.value(caster, TenShadowsRules.RABBIT_SPEED_HUNDREDTHS, 120) / 100.0D,
                    TenShadowsRules.value(caster, TenShadowsRules.RABBIT_DAMAGE, 8),
                    TenShadowsRules.value(caster, TenShadowsRules.RABBIT_HARDNESS_TENTHS, 15) / 10.0F,
                    false) != null;
            case ELEPHANT_STOMP -> ElephantController.spawnStomp(level, caster, target, aim,
                    TenShadowsRules.value(caster, TenShadowsRules.ELEPHANT_HEIGHT, 32),
                    TenShadowsDamage.procedureDamage(caster,
                            TenShadowsDamage.SourceProfile.MAX_ELEPHANT,
                            TenShadowsRules.value(caster, TenShadowsRules.ELEPHANT_DAMAGE, 30)),
                    TenShadowsRules.value(caster, TenShadowsRules.ELEPHANT_RADIUS, 5)) != null;
            case PIERCING_WATER -> PiercingWaterController.begin(caster);
            case OROCHI_GRAB -> OrochiEntity.begin(level, caster, target, aim,
                    TenShadowsRules.value(caster, TenShadowsRules.OROCHI_BREAK_BUDGET, 12),
                    TenShadowsRules.value(caster, TenShadowsRules.OROCHI_DURATION, 80),
                    TenShadowsDamage.procedureDamage(caster,
                            TenShadowsDamage.SourceProfile.GREAT_SERPENT,
                            TenShadowsRules.value(caster, TenShadowsRules.OROCHI_DPS, 4)),
                    TenShadowsRules.value(caster, TenShadowsRules.OROCHI_PULL_TENTHS, 25) / 10.0D) != null;
            case TOAD_TRAP -> ToadCombatController.spawnTrap(level, caster, target,
                    TenShadowsRules.value(caster, TenShadowsRules.TOAD_TRAP_RADIUS_TENTHS, 60) / 10.0D,
                    TenShadowsRules.value(caster, TenShadowsRules.TOAD_TONGUE_HP, 30),
                    TenShadowsRules.value(caster, TenShadowsRules.TOAD_TRAP_DURATION, 0));
            case OX_CHARGE -> OxEntity.spawnCharge(level, caster, target, aim.subtract(caster.position()),
                    TenShadowsRules.value(caster, TenShadowsRules.OX_SPEED_HUNDREDTHS, 190) / 100.0D,
                    TenShadowsDamage.procedureDamage(caster,
                            TenShadowsDamage.SourceProfile.PIERCING_OX,
                            TenShadowsRules.value(caster, TenShadowsRules.OX_DAMAGE, 20)),
                    TenShadowsRules.value(caster, TenShadowsRules.OX_RADIUS, 64),
                    TenShadowsRules.value(caster, TenShadowsRules.OX_BREAK_BUDGET, 48)) != null;
            case OX_RIDE -> OxEntity.spawnRide(level, caster,
                    TenShadowsRules.value(caster, TenShadowsRules.OX_SPEED_HUNDREDTHS, 190) / 100.0D,
                    TenShadowsDamage.procedureDamage(caster,
                            TenShadowsDamage.SourceProfile.PIERCING_OX,
                            TenShadowsRules.value(caster, TenShadowsRules.OX_DAMAGE, 20)),
                    TenShadowsRules.value(caster, TenShadowsRules.OX_STEER_DEGREES, 5),
                    TenShadowsRules.value(caster, TenShadowsRules.OX_RIDE_BREAK_BUDGET, 192)) != null;
            default -> false;
            };
        } catch (RuntimeException ignored) {
            started = false;
        }
        clearExecution(caster);
        return started;
    }

    public static boolean activateNpc(ServerLevel level, LivingEntity caster, TenShadowsMove move, LivingEntity target) {
        if (level == null || caster == null || move == null) {
            return false;
        }
        int skill = switch (move) {
            case SHADOW_HOUNDS -> 606;
            case RABBIT_SURF -> 612;
            case ELEPHANT_STOMP, PIERCING_WATER -> 611;
            case OROCHI_GRAB -> 609;
            case TOAD_TRAP -> 610;
            case OX_CHARGE, OX_RIDE -> 614;
            default -> 0;
        };
        if (skill == 0 || alreadyActive(level, caster, move) || !featureEnabled(caster, move)
                || (move == TenShadowsMove.TOAD_TRAP && target == null)
                || !TenShadowsCosts.tryStart(caster, move)) {
            return false;
        }
        caster.getPersistentData().putBoolean(TenShadowsData.KEY_INPUT_CROUCH, true);
        caster.getPersistentData().putLong(TenShadowsData.KEY_INPUT_TICK, level.getGameTime());
        caster.getPersistentData().putDouble("skill", skill);
        if (move == TenShadowsMove.PIERCING_WATER || move == TenShadowsMove.OX_RIDE) {
            caster.setXRot(70.0F);
        }
        double range = castAimRange(caster, move);
        Vec3 aim = target != null ? target.getBoundingBox().getCenter()
                : TenShadowsTargeting.aimPoint(caster, range);
        boolean started = executeStartedMove(level, caster, move, target, aim);
        if (!started) {
            TenShadowsCosts.rollbackStart(caster, move);
        } else {
            TenShadowsTechniqueText.show(caster, move);
        }
        return started;
    }

    private static TenShadowsMove resolve(int skill, LivingEntity caster) {
        boolean lookDown = TenShadowsData.isLookingAtFeet(caster,
                TenShadowsRules.value(caster, TenShadowsRules.LOOK_DOWN_PITCH, 55));
        return switch (skill) {
            case 606 -> TenShadowsMove.SHADOW_HOUNDS;
            case 609 -> TenShadowsMove.OROCHI_GRAB;
            case 610 -> TenShadowsMove.TOAD_TRAP;
            case 611 -> lookDown ? TenShadowsMove.PIERCING_WATER : TenShadowsMove.ELEPHANT_STOMP;
            case 612 -> TenShadowsMove.RABBIT_SURF;
            case 614 -> lookDown ? TenShadowsMove.OX_RIDE : TenShadowsMove.OX_CHARGE;
            default -> null;
        };
    }

    private static boolean featureEnabled(Entity caster, TenShadowsMove move) {
        return TenShadowsRules.enabled(caster, switch (move) {
            case SHADOW_HOUNDS -> TenShadowsRules.DOG_HOUNDS;
            case REVEAL -> TenShadowsRules.DOG_REVEAL;
            case FALL_COVER -> TenShadowsRules.FALL_COVER;
            case ELEPHANT_CATCH -> TenShadowsRules.ELEPHANT_CATCH;
            case RABBIT_SURF -> TenShadowsRules.RABBIT_SURF;
            case ELEPHANT_STOMP -> TenShadowsRules.ELEPHANT_STOMP;
            case PIERCING_WATER -> TenShadowsRules.PIERCING_WATER;
            case OROCHI_GRAB -> TenShadowsRules.OROCHI;
            case TOAD_TRAP -> TenShadowsRules.TOAD_TRAP;
            case OX_CHARGE -> TenShadowsRules.OX_CHARGE;
            case OX_RIDE -> TenShadowsRules.OX_RIDE;
        });
    }

    private static boolean usesRedAim(TenShadowsMove move) {
        return move == TenShadowsMove.SHADOW_HOUNDS || move == TenShadowsMove.ELEPHANT_STOMP
                || move == TenShadowsMove.OROCHI_GRAB || move == TenShadowsMove.TOAD_TRAP
                || move == TenShadowsMove.OX_CHARGE;
    }

    private static double castAimRange(LivingEntity caster, TenShadowsMove move) {
        double range = TenShadowsRules.value(caster, TenShadowsRules.AIM_RANGE, 100);
        if (move == TenShadowsMove.OX_CHARGE) {
            range = Math.min(range, TenShadowsRules.value(caster, TenShadowsRules.OX_RADIUS, 64));
        }
        return Math.max(1.0D, range);
    }

    private static boolean alreadyActive(ServerLevel level, LivingEntity caster, TenShadowsMove move) {
        double searchRadius = Math.max(128.0D, TenShadowsRules.value(caster, TenShadowsRules.AIM_RANGE, 100) + 32.0D);
        return switch (move) {
            case PIERCING_WATER -> PiercingWaterController.isActive(caster);
            case RABBIT_SURF -> caster.getVehicle() instanceof RabbitWaveEntity
                    || !level.getEntitiesOfClass(RabbitWaveEntity.class,
                            caster.getBoundingBox().inflate(searchRadius),
                            rabbit -> rabbit.isAlive() && rabbit.ownerId().filter(caster.getUUID()::equals).isPresent())
                            .isEmpty();
            case OROCHI_GRAB -> !level.getEntitiesOfClass(OrochiEntity.class,
                    caster.getBoundingBox().inflate(searchRadius),
                    orochi -> orochi.isAlive() && orochi.ownerId().filter(caster.getUUID()::equals).isPresent())
                    .isEmpty();
            case OX_RIDE -> caster.getVehicle() instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE
                    || !level.getEntitiesOfClass(OxEntity.class, caster.getBoundingBox().inflate(searchRadius),
                            ox -> ox.isAlive() && ox.constructMode() == OxEntity.MODE_RIDE
                                    && ox.ownerId().filter(caster.getUUID()::equals).isPresent()).isEmpty();
            default -> false;
        };
    }

    private static void seedHeldInput(LivingEntity caster) {
        caster.getPersistentData().putBoolean(TenShadowsData.KEY_INPUT_CROUCH, true);
        caster.getPersistentData().putLong(TenShadowsData.KEY_INPUT_TICK, caster.level().getGameTime());
    }

    public static void captureShiftCast(LivingEntity caster) {
        if (caster == null) {
            return;
        }
        long now = caster.level().getGameTime();
        var data = caster.getPersistentData();
        long inputTick = data.contains(TenShadowsData.KEY_INPUT_TICK)
                ? data.getLong(TenShadowsData.KEY_INPUT_TICK) : Long.MIN_VALUE;
        boolean freshInput = isRecent(now, inputTick, INPUT_FRESH_TICKS);
        boolean held = freshInput ? data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH)
                : caster.isShiftKeyDown();
        if (held) {
            data.putLong(TenShadowsData.KEY_SHIFT_CAST_TICK, now);
        } else {
            data.remove(TenShadowsData.KEY_SHIFT_CAST_TICK);
        }
    }

    static boolean shiftVariantRequested(long now, long inputTick, boolean inputCrouch,
            boolean serverCrouch, long castTick, long crouchEdgeTick) {
        boolean freshHeld = isRecent(now, inputTick, INPUT_FRESH_TICKS) && inputCrouch;
        return freshHeld || serverCrouch || isRecent(now, castTick, SHIFT_CAST_LATCH_TICKS)
                || isRecent(now, crouchEdgeTick, SHIFT_CAST_LATCH_TICKS);
    }

    private static boolean shiftVariantRequested(LivingEntity caster) {
        var data = caster.getPersistentData();
        long now = caster.level().getGameTime();
        return shiftVariantRequested(now,
                data.contains(TenShadowsData.KEY_INPUT_TICK)
                        ? data.getLong(TenShadowsData.KEY_INPUT_TICK) : Long.MIN_VALUE,
                data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH), caster.isShiftKeyDown(),
                data.contains(TenShadowsData.KEY_SHIFT_CAST_TICK)
                        ? data.getLong(TenShadowsData.KEY_SHIFT_CAST_TICK) : Long.MIN_VALUE,
                data.contains(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK)
                        ? data.getLong(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK) : Long.MIN_VALUE);
    }

    private static boolean isRecent(long now, long eventTick, int window) {
        return eventTick != Long.MIN_VALUE && now >= eventTick && now - eventTick <= window;
    }

    private static void clearShiftCast(LivingEntity caster) {
        caster.getPersistentData().remove(TenShadowsData.KEY_SHIFT_CAST_TICK);
    }

    private static void clearExecution(LivingEntity caster) {
        caster.getPersistentData().putDouble("skill", 0.0D);
        caster.getPersistentData().putDouble("cnt1", 0.0D);
        clearShiftCast(caster);
    }
}
