package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

import java.util.UUID;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsTechniqueText;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.entity.RabbitEscapeEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Per-owner fall recovery state machine. Taming, CE and cooldown gates are supplied by the caller. */
public final class FallRecoveryController {
    private static final String KEY_ACTIVE = "jjkbrp_ts_fall_active";
    private static final String KEY_SUMMON = "jjkbrp_ts_fall_summon";
    private static final String KEY_USED_THIS_AIRTIME = "jjkbrp_ts_fall_used";
    private static final int SINGLE_SHIFT_COMMIT_TICKS = 4;

    private FallRecoveryController() {
    }

    public enum Cover {
        NONE,
        NUE,
        RABBIT,
        ELEPHANT
    }

    public enum EndReason {
        LANDED,
        RELEASED,
        SUMMON_LOST,
        SPAWN_FAILED
    }

    public record Availability(boolean nueTamed, boolean rabbitTamed, boolean elephantTamed) {
        public static final Availability NONE = new Availability(false, false, false);
    }

    public record Input(boolean shiftHeld, boolean doubleShift, float fallDistance) {
        public static Input from(LivingEntity owner, boolean shiftHeld, boolean doubleShift) {
            return new Input(shiftHeld, doubleShift, owner == null ? 0.0F : owner.fallDistance);
        }
    }

    public record RabbitConfig(double speed, double liftHeight, int duration, float damage, float knockback,
                               int blockBudget, float maxHardness) {
        public static final RabbitConfig DEFAULT_FALL_COVER = new RabbitConfig(0.75D, 3.0D, 100,
                0.0F, 0.0F, 0, 0.0F);
    }

    public record Config(double minFallDistance, double minGroundClearance, double clearanceProbeDistance,
                         NueRideController.Config nue, ElephantController.Config elephant,
                         RabbitConfig rabbit) {
        public static final Config DEFAULT = new Config(4.0D, 6.0D, 64.0D,
                NueRideController.Config.DEFAULT, ElephantController.Config.DEFAULT,
                RabbitConfig.DEFAULT_FALL_COVER);

        public Config {
            minFallDistance = Math.max(0.0D, minFallDistance);
            minGroundClearance = Math.max(0.0D, minGroundClearance);
            clearanceProbeDistance = Math.max(minGroundClearance, clearanceProbeDistance);
            nue = nue == null ? NueRideController.Config.DEFAULT : nue;
            elephant = elephant == null ? ElephantController.Config.DEFAULT : elephant;
            rabbit = rabbit == null ? RabbitConfig.DEFAULT_FALL_COVER : rabbit;
        }
    }

    public interface Callbacks {
        Callbacks ALLOW = new Callbacks() {
        };

        /** Called before spawning. Core should atomically check gamerule, cooldown and CE here. */
        default boolean tryActivate(LivingEntity owner, Cover cover) {
            return true;
        }

        default void onSpawn(LivingEntity owner, Cover cover, Entity summon) {
        }

        default void onEnd(LivingEntity owner, Cover cover, EndReason reason) {
        }
    }

    public record Result(Cover activeCover, boolean activated, boolean ended) {
        public static final Result IDLE = new Result(Cover.NONE, false, false);
    }

    /** Ready-to-wire player entry point using the rework gamerules, input packet and cost service. */
    public static Result tickPlayer(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return Result.IDLE;
        }
        if (!TenShadowsRules.enabled(player, TenShadowsRules.FALL_COVER)) {
            if (isActive(player)) {
                cancel(level, player, Callbacks.ALLOW);
            }
            return Result.IDLE;
        }
        CompoundTag data = player.getPersistentData();
        long now = level.getGameTime();
        boolean freshInput = now - data.getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L;
        boolean shiftHeld = freshInput
                ? data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH) : player.isShiftKeyDown();
        boolean doubleShift = data.getBoolean("jjkbrp_ts_double_crouch");
        data.remove("jjkbrp_ts_double_crouch");

        Availability availability = new Availability(
                TenShadowsCosts.hasAdvancement(player, "jujutsucraft:skill_nue"),
                TenShadowsCosts.hasAdvancement(player, "jujutsucraft:skill_rabbit_escape"),
                TenShadowsCosts.hasAdvancement(player, "jujutsucraft:skill_max_elephant"));
        Config config = rulesConfig(player);
        Callbacks callbacks = rulesCallbacks();
        return tick(level, player, new Input(shiftHeld, doubleShift, player.fallDistance), availability,
                config, callbacks, ElephantController.Hooks.DEFAULT);
    }

    /** Lets Megumi NPCs make the same airborne recovery decision without requiring keyboard input. */
    public static Result tickNpc(LivingEntity owner) {
        if (owner == null || !(owner.level() instanceof ServerLevel level)) {
            return Result.IDLE;
        }
        if (!TenShadowsRules.enabled(owner, TenShadowsRules.FALL_COVER)) {
            if (isActive(owner)) {
                cancel(level, owner, Callbacks.ALLOW);
            }
            return Result.IDLE;
        }
        CompoundTag data = owner.getPersistentData();
        boolean active = isActive(owner);
        boolean falling = owner.getDeltaMovement().y < -0.05D && !owner.onGround();
        boolean nueTamed = data.getDouble("TenShadowsTechnique4") > 0.0D;
        boolean rabbitTamed = data.getDouble("TenShadowsTechnique8") > 0.0D;
        boolean elephantTamed = data.getDouble("TenShadowsTechnique7") > 0.0D;
        boolean doubleShift = !active && falling && elephantTamed && owner.getRandom().nextInt(3) == 0;
        boolean held = active || falling;
        long now = level.getGameTime();
        data.putBoolean(TenShadowsData.KEY_INPUT_CROUCH, held);
        data.putLong(TenShadowsData.KEY_INPUT_TICK, now);

        Result result = tick(level, owner, new Input(held, doubleShift, owner.fallDistance),
                new Availability(nueTamed, rabbitTamed, elephantTamed), rulesConfig(owner),
                rulesCallbacks(), ElephantController.Hooks.DEFAULT);
        if (!isActive(owner)) {
            data.putBoolean(TenShadowsData.KEY_INPUT_CROUCH, false);
            data.putLong(TenShadowsData.KEY_INPUT_TICK, now);
        }
        return result;
    }

    private static Config rulesConfig(LivingEntity owner) {
        return new Config(
                TenShadowsRules.value(owner, TenShadowsRules.FALL_DISTANCE_TENTHS, 40) / 10.0D,
                6.0D, 64.0D,
                new NueRideController.Config(
                        TenShadowsRules.value(owner, TenShadowsRules.NUE_SPEED_PERCENT, 300) / 100.0D,
                        TenShadowsRules.value(owner, TenShadowsRules.NUE_VERTICAL_TENTHS, 5) / 10.0D,
                        0.55D, 0.42D),
                new ElephantController.Config(
                        TenShadowsDamage.procedureDamage(owner,
                                TenShadowsDamage.SourceProfile.MAX_ELEPHANT,
                                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_CATCH_DAMAGE, 24)),
                        TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_CATCH_RADIUS, 4),
                        TenShadowsDamage.procedureDamage(owner,
                                TenShadowsDamage.SourceProfile.MAX_ELEPHANT,
                                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_DAMAGE, 30)),
                        TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_RADIUS, 5),
                        1.65D, TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_HEIGHT, 32),
                        TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_CATCH_STAND, 30), 20, 0.85D),
                RabbitConfig.DEFAULT_FALL_COVER);
    }

    private static Callbacks rulesCallbacks() {
        return new Callbacks() {
            @Override
            public boolean tryActivate(LivingEntity owner, Cover cover) {
                if (cover == Cover.ELEPHANT) {
                    return TenShadowsRules.enabled(owner, TenShadowsRules.ELEPHANT_CATCH)
                            && TenShadowsCosts.tryStart(owner, TenShadowsMove.ELEPHANT_CATCH);
                }
                return TenShadowsCosts.tryStart(owner, TenShadowsMove.FALL_COVER);
            }

            @Override
            public void onEnd(LivingEntity owner, Cover cover, EndReason reason) {
                if (reason == EndReason.SPAWN_FAILED) {
                    TenShadowsCosts.rollbackStart(owner, cover == Cover.ELEPHANT
                            ? TenShadowsMove.ELEPHANT_CATCH : TenShadowsMove.FALL_COVER);
                }
            }
        };
    }

    public static Result tick(ServerLevel level, LivingEntity owner, Input input, Availability availability,
                              Config config, Callbacks callbacks, ElephantController.Hooks elephantHooks) {
        if (level == null || owner == null || !owner.isAlive()) {
            return Result.IDLE;
        }
        Input controls = input == null ? Input.from(owner, owner.isShiftKeyDown(), false) : input;
        Availability tamed = excludeAlreadySummoned(level, owner,
                availability == null ? Availability.NONE : availability);
        Config cfg = config == null ? Config.DEFAULT : config;
        Callbacks hooks = callbacks == null ? Callbacks.ALLOW : callbacks;
        CompoundTag data = owner.getPersistentData();
        Cover active = cover(data.getInt(KEY_ACTIVE));

        if (owner.onGround() && active != Cover.ELEPHANT) {
            data.remove(KEY_USED_THIS_AIRTIME);
            if (active != Cover.NONE) {
                end(level, owner, active, EndReason.LANDED, hooks);
                return new Result(Cover.NONE, false, true);
            }
            return Result.IDLE;
        }

        if (active != Cover.NONE) {
            return tickActive(level, owner, controls, active, cfg, hooks, elephantHooks);
        }
        // Offensive/normal rides are mutually exclusive with the automatic mid-air cover state.
        if (owner.isPassenger()) {
            return Result.IDLE;
        }
        boolean doubleShiftCatch = controls.doubleShift() && tamed.elephantTamed();
        if (!controls.shiftHeld() || data.getBoolean(KEY_USED_THIS_AIRTIME) && !doubleShiftCatch
                || owner.getDeltaMovement().y >= -0.05D || !meetsHeightGate(level, owner, controls, cfg)) {
            return Result.IDLE;
        }

        // Let a quick second tap win before committing the first tap to Nue/Rabbit cover.
        long edgeTick = data.getLong(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK);
        if (!controls.doubleShift() && edgeTick > 0L
                && level.getGameTime() - edgeTick < SINGLE_SHIFT_COMMIT_TICKS) {
            return Result.IDLE;
        }

        if (RabbitWaveEntity.hasActiveWave(owner)) {
            return Result.IDLE;
        }
        Cover selected = select(level, controls.doubleShift(), tamed);
        if (selected == Cover.NONE || !hooks.tryActivate(owner, selected)) {
            return Result.IDLE;
        }
        Entity summon = spawn(level, owner, selected, cfg);
        if (summon == null) {
            hooks.onEnd(owner, selected, EndReason.SPAWN_FAILED);
            return Result.IDLE;
        }
        data.putInt(KEY_ACTIVE, selected.ordinal());
        data.putUUID(KEY_SUMMON, summon.getUUID());
        data.putBoolean(KEY_USED_THIS_AIRTIME, true);
        owner.fallDistance = 0.0F;
        hooks.onSpawn(owner, selected, summon);
        if (selected == Cover.ELEPHANT) {
            TenShadowsTechniqueText.show(owner, TenShadowsMove.ELEPHANT_CATCH);
        } else {
            TenShadowsTechniqueText.showFallCover(owner, selected == Cover.NUE);
        }
        return new Result(selected, true, false);
    }

    public static boolean isActive(LivingEntity owner) {
        return owner != null && cover(owner.getPersistentData().getInt(KEY_ACTIVE)) != Cover.NONE;
    }

    /** True only for the summon UUID latched by the owner's current airborne recovery. */
    public static boolean ownsSummon(LivingEntity owner, Entity candidate) {
        if (owner == null || candidate == null || !isActive(owner)) {
            return false;
        }
        CompoundTag data = owner.getPersistentData();
        return data.hasUUID(KEY_SUMMON) && candidate.getUUID().equals(data.getUUID(KEY_SUMMON));
    }

    public static boolean shouldSuppressShiftDismount(LivingEntity rider) {
        return rider != null && isActive(rider) && rider.getVehicle() != null;
    }

    public static void cancel(ServerLevel level, LivingEntity owner, Callbacks callbacks) {
        if (owner == null) {
            return;
        }
        Cover active = cover(owner.getPersistentData().getInt(KEY_ACTIVE));
        if (active != Cover.NONE) {
            end(level, owner, active, EndReason.RELEASED, callbacks == null ? Callbacks.ALLOW : callbacks);
        }
    }

    private static Result tickActive(ServerLevel level, LivingEntity owner, Input input, Cover active,
                                     Config cfg, Callbacks callbacks, ElephantController.Hooks elephantHooks) {
        if (active != Cover.ELEPHANT && !input.shiftHeld()) {
            end(level, owner, active, EndReason.RELEASED, callbacks);
            return new Result(Cover.NONE, false, true);
        }
        Entity summon = resolveSummon(level, owner);
        if (summon == null || !summon.isAlive()) {
            end(level, owner, active, EndReason.SUMMON_LOST, callbacks);
            return new Result(Cover.NONE, false, true);
        }

        owner.fallDistance = 0.0F;
        if (active == Cover.NUE && summon instanceof NueEntity nue) {
            NueRideController.RecoveryStatus status = NueRideController.tickRecovery(level, nue, owner,
                    true, cfg.nue());
            if (status != NueRideController.RecoveryStatus.ACTIVE) {
                end(level, owner, active, status == NueRideController.RecoveryStatus.LANDED
                        ? EndReason.LANDED : EndReason.SUMMON_LOST, callbacks);
                return new Result(Cover.NONE, false, true);
            }
        } else if (active == Cover.ELEPHANT && summon instanceof MaxElephantEntity) {
            // Variant elephants are advanced by MovementGameplayEvents on their own entity tick.
            owner.fallDistance = 0.0F;
        } else if (active != Cover.RABBIT || !(summon instanceof RabbitWaveEntity rabbit)
                || !rabbit.isFallCover()) {
            end(level, owner, active, EndReason.SUMMON_LOST, callbacks);
            return new Result(Cover.NONE, false, true);
        }
        return new Result(active, false, false);
    }

    private static Entity spawn(ServerLevel level, LivingEntity owner, Cover cover, Config cfg) {
        return switch (cover) {
            case NUE -> NueRideController.spawnRecoveryNue(level, owner, cfg.nue());
            case RABBIT -> {
                RabbitConfig rabbit = cfg.rabbit();
                yield RabbitWaveEntity.spawnFallCover(level, owner, rabbit.speed(), rabbit.liftHeight(),
                        rabbit.duration(), rabbit.damage(), rabbit.knockback(), rabbit.blockBudget(),
                        rabbit.maxHardness());
            }
            case ELEPHANT -> ElephantController.spawnCatch(level, owner, cfg.elephant());
            case NONE -> null;
        };
    }

    private static Cover select(ServerLevel level, boolean doubleShift, Availability tamed) {
        if (doubleShift) {
            return tamed.elephantTamed() ? Cover.ELEPHANT : Cover.NONE;
        }
        return chooseStandardCover(tamed, level.getRandom().nextBoolean());
    }

    /** Uses one unbiased random bit when both covers are available; exposed for deterministic tests. */
    public static Cover chooseStandardCover(Availability tamed, boolean chooseNue) {
        Availability available = tamed == null ? Availability.NONE : tamed;
        if (available.nueTamed() && available.rabbitTamed()) {
            return chooseNue ? Cover.NUE : Cover.RABBIT;
        }
        if (available.nueTamed()) {
            return Cover.NUE;
        }
        return available.rabbitTamed() ? Cover.RABBIT : Cover.NONE;
    }

    public static Availability withoutActiveBaseSummons(Availability availability,
                                                         boolean nueSummoned, boolean rabbitSummoned) {
        Availability available = availability == null ? Availability.NONE : availability;
        return new Availability(available.nueTamed() && !nueSummoned,
                available.rabbitTamed() && !rabbitSummoned, available.elephantTamed());
    }

    private static Availability excludeAlreadySummoned(ServerLevel level, LivingEntity owner,
                                                        Availability availability) {
        boolean nueSummoned = false;
        boolean rabbitSummoned = false;
        for (Entity entity : level.getAllEntities()) {
            if (!entity.isAlive() || !TenShadowsData.isBaseSummon(entity)
                    || !TenShadowsData.isOwnedBy(entity, owner)) {
                continue;
            }
            nueSummoned |= entity instanceof NueEntity;
            rabbitSummoned |= entity instanceof RabbitEscapeEntity;
            if (nueSummoned && rabbitSummoned) {
                break;
            }
        }
        return withoutActiveBaseSummons(availability, nueSummoned, rabbitSummoned);
    }

    private static boolean meetsHeightGate(ServerLevel level, LivingEntity owner, Input input, Config cfg) {
        if (input.fallDistance() > cfg.minFallDistance()) {
            return true;
        }
        Vec3 start = owner.position().add(0.0D, 0.1D, 0.0D);
        Vec3 end = start.add(0.0D, -cfg.clearanceProbeDistance(), 0.0D);
        HitResult hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        double clearance = hit.getType() == HitResult.Type.MISS
                ? cfg.clearanceProbeDistance() : start.distanceTo(hit.getLocation());
        return clearance > cfg.minGroundClearance();
    }

    private static Entity resolveSummon(ServerLevel level, LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        if (!data.hasUUID(KEY_SUMMON)) {
            return null;
        }
        UUID id = data.getUUID(KEY_SUMMON);
        return level.getEntity(id);
    }

    private static void end(ServerLevel level, LivingEntity owner, Cover cover, EndReason reason,
                            Callbacks callbacks) {
        Entity summon = level == null ? null : resolveSummon(level, owner);
        boolean rabbitFinished = false;
        boolean nueFinished = false;
        if (cover == Cover.RABBIT && summon instanceof RabbitWaveEntity rabbit) {
            rabbitFinished = true;
            rabbit.finishFromController(owner);
        } else if (cover == Cover.RABBIT) {
            RabbitWaveEntity.ensureRiderReleaseAnimation(owner);
        } else if (cover == Cover.NUE && summon instanceof NueEntity nue) {
            nueFinished = NueRideController.finishRecoveryNue(nue, owner, reason == EndReason.LANDED);
            if (!nueFinished) {
                TenShadowsPlayerAnimations.clear(owner);
            }
        } else if (cover == Cover.NUE) {
            TenShadowsPlayerAnimations.clear(owner);
        }
        if (!rabbitFinished && !nueFinished && summon != null && summon.isAlive()) {
            if (owner.getVehicle() == summon) {
                TenShadowsRideControl.dismountByController(owner);
            }
            summon.discard();
        }
        owner.fallDistance = 0.0F;
        owner.getPersistentData().remove(KEY_ACTIVE);
        owner.getPersistentData().remove(KEY_SUMMON);
        callbacks.onEnd(owner, cover, reason);
    }

    private static Cover cover(int id) {
        return id > 0 && id < Cover.values().length ? Cover.values()[id] : Cover.NONE;
    }
}
