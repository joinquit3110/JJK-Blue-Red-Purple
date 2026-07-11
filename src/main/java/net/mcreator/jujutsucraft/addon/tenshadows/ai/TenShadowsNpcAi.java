package net.mcreator.jujutsucraft.addon.tenshadows.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsActivation;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsTargeting;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.FallRecoveryController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.water.PiercingWaterController;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowHoundEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi.OrochiEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiEntity;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiShibuyaEntity;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Player-like shift-variant decisions for the two base Megumi NPCs. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TenShadowsNpcAi {
    private static final String KEY_NEXT_DECISION = "jjkbrp_ts_npc_next_decision";
    private static final String KEY_NEXT_CAST = "jjkbrp_ts_npc_next_cast";
    private static final String KEY_CHANNEL_MOVE = "jjkbrp_ts_npc_channel_move";
    private static final String KEY_CHANNEL_TARGET = "jjkbrp_ts_npc_channel_target";

    private static final int CAST_CHANCE_PERCENT = 46;
    private static final int MIN_DECISION_DELAY = 14;
    private static final int DECISION_DELAY_VARIANCE = 15;
    private static final int MIN_SHARED_CAST_DELAY = 55;
    private static final int SHARED_CAST_DELAY_VARIANCE = 40;

    private TenShadowsNpcAi() {
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (!(living instanceof Mob npc) || !isMegumi(npc)
                || !(npc.level() instanceof ServerLevel level)) {
            return;
        }

        CompoundTag data = npc.getPersistentData();
        if (!TenShadowsRules.enabled(level, TenShadowsRules.NPC_AI)) {
            if (data.contains(KEY_CHANNEL_MOVE)) {
                releaseChannelInput(data, level.getGameTime());
            }
            return;
        }
        initializeDefensiveStance(data);
        if (!npc.isAlive() || npc.isNoAi()) {
            releaseChannelInput(data, level.getGameTime());
            return;
        }
        if (maintainChannel(level, npc, data)) {
            return;
        }
        FallRecoveryController.Result recovery = FallRecoveryController.tickNpc(npc);
        if (recovery.activeCover() != FallRecoveryController.Cover.NONE || recovery.activated()) {
            delayBaseTechniqueDecision(data, 2.0D);
            return;
        }

        long now = level.getGameTime();
        if (now < data.getLong(KEY_NEXT_DECISION)) {
            return;
        }
        data.putLong(KEY_NEXT_DECISION, now + MIN_DECISION_DELAY
                + npc.getRandom().nextInt(DECISION_DELAY_VARIANCE));
        if (hasBlockingVariant(level, npc)) {
            delayBaseTechniqueDecision(data, 2.0D);
            return;
        }
        if (now < data.getLong(KEY_NEXT_CAST) || isBaseTechniqueBusy(data)) {
            return;
        }

        LivingEntity target = validCombatTarget(level, npc);
        if (target == null || npc.getRandom().nextInt(100) >= CAST_CHANCE_PERCENT) {
            return;
        }

        TenShadowsMove move = chooseMove(npc, target);
        if (move == null) {
            return;
        }
        faceTarget(npc, target);
        if (!TenShadowsActivation.activateNpc(level, npc, move, target)) {
            return;
        }

        data.putLong(KEY_NEXT_CAST, now + MIN_SHARED_CAST_DELAY
                + npc.getRandom().nextInt(SHARED_CAST_DELAY_VARIANCE));
        delayBaseTechniqueDecision(data, 30.0D);
        faceTarget(npc, target);
        if (isChannelMove(move)) {
            beginChannel(data, move, target, now);
        } else {
            releaseChannelInput(data, now);
        }
    }

    private static boolean isMegumi(LivingEntity living) {
        return living instanceof FushiguroMegumiEntity
                || living instanceof FushiguroMegumiShibuyaEntity;
    }

    private static void initializeDefensiveStance(CompoundTag data) {
        if (!data.contains(TenShadowsTargeting.KEY_STANCE)) {
            // Zero is defensive; the explicit key lets TenShadowsBehavior apply NPC passives immediately.
            data.putInt(TenShadowsTargeting.KEY_STANCE, 0);
        }
    }

    private static boolean isBaseTechniqueBusy(CompoundTag data) {
        return Math.abs(data.getDouble("skill")) > 1.0E-6D
                || Math.abs(data.getDouble("cnt1")) > 1.0E-6D;
    }

    @Nullable
    private static LivingEntity validCombatTarget(ServerLevel level, Mob npc) {
        LivingEntity target = npc.getTarget();
        double range = Math.max(8.0D, TenShadowsRules.value(npc, TenShadowsRules.AIM_RANGE, 100));
        if (target == null || !target.isAlive() || target.isRemoved() || target.level() != level
                || target.distanceToSqr(npc) > range * range || target == npc || npc.isAlliedTo(target)
                || TenShadowsData.isOwnedBy(target, npc)) {
            return null;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return null;
        }
        return target;
    }

    @Nullable
    private static TenShadowsMove chooseMove(Mob npc, LivingEntity target) {
        double distance = Math.sqrt(npc.distanceToSqr(target));
        List<WeightedMove> choices = new ArrayList<>(8);
        addChoice(npc, choices, TenShadowsMove.SHADOW_HOUNDS, distance >= 6.0D ? 14 : 6);
        addChoice(npc, choices, TenShadowsMove.RABBIT_SURF,
                distance >= 5.0D && distance <= 30.0D ? 8 : 3);
        addChoice(npc, choices, TenShadowsMove.ELEPHANT_STOMP, distance <= 24.0D ? 12 : 4);
        addChoice(npc, choices, TenShadowsMove.PIERCING_WATER, distance >= 12.0D ? 14 : 2);
        addChoice(npc, choices, TenShadowsMove.OROCHI_GRAB, distance <= 26.0D ? 13 : 4);
        addChoice(npc, choices, TenShadowsMove.TOAD_TRAP, distance <= 32.0D ? 10 : 3);
        addChoice(npc, choices, TenShadowsMove.OX_CHARGE, distance >= 8.0D ? 14 : 4);
        addChoice(npc, choices, TenShadowsMove.OX_RIDE, distance >= 14.0D ? 8 : 2);
        if (choices.isEmpty()) {
            return null;
        }

        int totalWeight = choices.stream().mapToInt(WeightedMove::weight).sum();
        int roll = npc.getRandom().nextInt(totalWeight);
        for (WeightedMove choice : choices) {
            roll -= choice.weight();
            if (roll < 0) {
                return choice.move();
            }
        }
        return choices.get(choices.size() - 1).move();
    }

    private static void addChoice(Mob npc, List<WeightedMove> choices, TenShadowsMove move, int weight) {
        if (weight > 0 && featureEnabled(npc, move) && TenShadowsCosts.isTamed(npc, move)
                && !TenShadowsCosts.onCooldown(npc, move)) {
            choices.add(new WeightedMove(move, weight));
        }
    }

    private static boolean featureEnabled(Entity source, TenShadowsMove move) {
        return switch (move) {
            case SHADOW_HOUNDS -> TenShadowsRules.enabled(source, TenShadowsRules.DOG_HOUNDS);
            case RABBIT_SURF -> TenShadowsRules.enabled(source, TenShadowsRules.RABBIT_SURF);
            case ELEPHANT_STOMP -> TenShadowsRules.enabled(source, TenShadowsRules.ELEPHANT_STOMP);
            case PIERCING_WATER -> TenShadowsRules.enabled(source, TenShadowsRules.PIERCING_WATER);
            case OROCHI_GRAB -> TenShadowsRules.enabled(source, TenShadowsRules.OROCHI);
            case TOAD_TRAP -> TenShadowsRules.enabled(source, TenShadowsRules.TOAD_TRAP);
            case OX_CHARGE -> TenShadowsRules.enabled(source, TenShadowsRules.OX_CHARGE);
            case OX_RIDE -> TenShadowsRules.enabled(source, TenShadowsRules.OX_RIDE);
            default -> false;
        };
    }

    private static boolean maintainChannel(ServerLevel level, Mob npc, CompoundTag data) {
        if (!data.contains(KEY_CHANNEL_MOVE)) {
            return false;
        }
        TenShadowsMove move;
        try {
            move = TenShadowsMove.valueOf(data.getString(KEY_CHANNEL_MOVE));
        } catch (IllegalArgumentException ignored) {
            releaseChannelInput(data, level.getGameTime());
            return false;
        }

        long now = level.getGameTime();
        boolean active = switch (move) {
            case RABBIT_SURF -> hasOwned(level, npc, RabbitWaveEntity.class, null);
            case PIERCING_WATER -> PiercingWaterController.isActive(npc);
            case OROCHI_GRAB -> hasOwned(level, npc, OrochiEntity.class, null);
            case OX_RIDE -> hasOwned(level, npc, OxEntity.class, OxEntity.MODE_RIDE);
            default -> false;
        };
        if (!active) {
            releaseChannelInput(data, now);
            return false;
        }

        data.putBoolean(TenShadowsData.KEY_INPUT_CROUCH, true);
        data.putLong(TenShadowsData.KEY_INPUT_TICK, now);
        delayBaseTechniqueDecision(data, 2.0D);
        LivingEntity target = channelTarget(level, data);
        if (target != null && target.isAlive()) {
            faceTarget(npc, target);
        }
        return true;
    }

    private static void beginChannel(CompoundTag data, TenShadowsMove move, LivingEntity target, long now) {
        data.putString(KEY_CHANNEL_MOVE, move.name());
        data.putUUID(KEY_CHANNEL_TARGET, target.getUUID());
        data.putBoolean(TenShadowsData.KEY_INPUT_CROUCH, true);
        data.putLong(TenShadowsData.KEY_INPUT_TICK, now);
    }

    private static void releaseChannelInput(CompoundTag data, long now) {
        data.remove(KEY_CHANNEL_MOVE);
        data.remove(KEY_CHANNEL_TARGET);
        data.putBoolean(TenShadowsData.KEY_INPUT_CROUCH, false);
        data.putLong(TenShadowsData.KEY_INPUT_TICK, now);
    }

    private static void delayBaseTechniqueDecision(CompoundTag data, double ticks) {
        data.putDouble("cnt_x", Math.min(data.getDouble("cnt_x"), -Math.max(1.0D, ticks)));
    }

    @Nullable
    private static LivingEntity channelTarget(ServerLevel level, CompoundTag data) {
        if (!data.hasUUID(KEY_CHANNEL_TARGET)) {
            return null;
        }
        UUID id = data.getUUID(KEY_CHANNEL_TARGET);
        Entity entity = level.getEntity(id);
        return entity instanceof LivingEntity living && !living.isRemoved() ? living : null;
    }

    private static boolean hasBlockingVariant(ServerLevel level, Mob owner) {
        if (PiercingWaterController.isActive(owner)) {
            return true;
        }
        AABB search = owner.getBoundingBox().inflate(searchRadius(owner));
        if (!level.getEntitiesOfClass(ShadowHoundEntity.class, search,
                entity -> TenShadowsData.isOwnedBy(entity, owner)).isEmpty()
                || !level.getEntitiesOfClass(OrochiEntity.class, search,
                entity -> TenShadowsData.isOwnedBy(entity, owner)).isEmpty()
                || !level.getEntitiesOfClass(OxEntity.class, search,
                entity -> TenShadowsData.isOwnedBy(entity, owner)).isEmpty()
                || !level.getEntitiesOfClass(RabbitWaveEntity.class, search,
                entity -> TenShadowsData.isOwnedBy(entity, owner)).isEmpty()
                || !level.getEntitiesOfClass(TongueEntity.class, search,
                entity -> TenShadowsData.isOwnedBy(entity, owner)).isEmpty()) {
            return true;
        }
        return !level.getEntitiesOfClass(MaxElephantEntity.class, search,
                entity -> ElephantController.isVariant(entity) && TenShadowsData.isOwnedBy(entity, owner)).isEmpty();
    }

    private static <T extends Entity> boolean hasOwned(ServerLevel level, Mob owner, Class<T> type,
                                                        @Nullable Integer mode) {
        AABB search = owner.getBoundingBox().inflate(searchRadius(owner));
        return !level.getEntitiesOfClass(type, search, entity -> {
            if (!TenShadowsData.isOwnedBy(entity, owner)) {
                return false;
            }
            return mode == null || entity instanceof OxEntity ox && ox.constructMode() == mode;
        }).isEmpty();
    }

    private static double searchRadius(Mob owner) {
        return Mth.clamp(TenShadowsRules.value(owner, TenShadowsRules.AIM_RANGE, 100) + 32.0D,
                160.0D, 512.0D);
    }

    private static void faceTarget(Mob npc, LivingEntity target) {
        Vec3 delta = target.getEyePosition().subtract(npc.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float)(Mth.atan2(-delta.x, delta.z) * Mth.RAD_TO_DEG);
        float pitch = (float)(-(Mth.atan2(delta.y, Math.max(1.0E-5D, horizontal)) * Mth.RAD_TO_DEG));
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setXRot(Mth.clamp(pitch, -85.0F, 85.0F));
    }

    private static boolean isChannelMove(TenShadowsMove move) {
        return move == TenShadowsMove.RABBIT_SURF || move == TenShadowsMove.PIERCING_WATER
                || move == TenShadowsMove.OROCHI_GRAB || move == TenShadowsMove.OX_RIDE;
    }

    private record WeightedMove(TenShadowsMove move, int weight) {
    }
}
