package net.mcreator.jujutsucraft.addon.combat;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.mcreator.jujutsucraft.JujutsucraftMod;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.BlueRedPurpleNukeMod;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.mcreator.jujutsucraft.addon.limb.LimbData;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.mcreator.jujutsucraft.addon.limb.RCTLevel3Handler;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.addon.yuta.YutaCopyStore;
import net.minecraft.core.particles.ParticleTypes;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.AntiInfinityProcedure;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.EntityVectorProcedure;
import net.mcreator.jujutsucraft.procedures.PlayAnimationEntity2Procedure;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.mcreator.jujutsucraft.procedures.ReturnEntitySizeProcedure;
import net.mcreator.jujutsucraft.procedures.SetupAnimationsProcedure;
import net.mcreator.jujutsucraft.procedures.GetWeaponSizeProcedure;
import net.mcreator.jujutsucraft.procedures.GetReachProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.network.PacketDistributor;

import java.util.Locale;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.lang.reflect.Method;

import static net.mcreator.jujutsucraft.addon.combat.ComboConstants.*;

/**
 * Core handler for the addon combo / grab / beatdown system.
 * Hooks into the OG combat loop via {@code AttackContinueProcedureMixin} and
 * manages state transitions, damage, VFX, SFX, and XP rewards.
 *
 * <p>Design mirrors the OG pattern: all state is stored in entity PersistentData
 * using {@code jjkbrp_combo_} prefixed keys. Damage goes through the OG
 * {@code DamageFixProcedure} and {@code RangeAttackProcedure} pipeline so
 * Strength, Zone, and other modifiers apply naturally.</p>
 */
public final class ComboHandler {

    private ComboHandler() {}

    enum MartialSkillUseGateAction {
        NONE,
        VICTIM_LOCK,
        QUEUE_GRAB_CONFIRM,
        CONFIRM_GRAB_HOLD,
        ATTACKER_LOCK
    }

    enum MartialExternalPhysicalGateAction {
        ALLOW,
        VICTIM_LOCK,
        ALLOW_GRAB_HOLD_CONFIRM,
        ATTACKER_LOCK
    }

    private static final String TARGET_GRABBED = "jjkbrp_grabbed";
    private static final String TARGET_GRABBED_BY = "jjkbrp_grabbed_by";
    private static final String ATTACKER_GRAB_ANIMATION_PLAYED = "jjkbrp_grab_attacker_animation_played";
    private static final String TARGET_GRAB_ANIMATION_PLAYED = "jjkbrp_grab_victim_animation_played";
    private static final String TARGET_GRAB_HOLD_REFRESH_TICK = "jjkbrp_grab_victim_hold_refresh_tick";
    private static final String TARGET_GRAB_HOLD_REPLAY_TICK = "jjkbrp_grab_victim_hold_replay_tick";
    private static final String KEY_GRAB_CONFIRM_QUEUED = "jjkbrp_grab_confirm_queued";
    private static final String TARGET_LOCK_UNTIL = "jjkbrp_grab_lock_until";
    private static final String TARGET_BEATDOWN_LOCKED = "jjkbrp_beatdown_locked";
    private static final String KEY_NPC_AUTO_GRAB_ACTION = "jjkbrp_npc_auto_grab_action";
    private static final String KEY_NPC_AUTO_GRAB_DELAY = "jjkbrp_npc_auto_grab_delay";
    private static final String KEY_NPC_THROW_ONLY_GRAB = "jjkbrp_npc_throw_only_grab";
    private static final String HAND_MAIN = "main";
    private static final String HAND_OFF = "off";
    private static final String KEY_LAST_PHYSICAL_CONFIRM_TICK_STRICT = "jjkbrp_combo_last_physical_confirm_tick";
    private static final String KEY_RECOVERY_PRESERVE_HITS = "jjkbrp_combo_recovery_preserve_hits";
    private static final String ANIM_PUNCH_RIGHT = "punch_right";
    private static final String ANIM_PUNCH_LEFT = "punch_left";
    private static final int GRAB_ATTACKER_HOLD_POSE_DELAY_TICKS = 4;
    private static final int GRAB_VICTIM_HOLD_POSE_DELAY_TICKS = 6;
    private static final Set<String> JJC_WEAPON_ITEM_IDS = Set.of(
            "jujutsucraft:hammer",
            "jujutsucraft:slaughter_demon",
            "jujutsucraft:sword_okkotsu_yuta",
            "jujutsucraft:sword_black",
            "jujutsucraft:naginata",
            "jujutsucraft:weapon_nanami",
            "jujutsucraft:nyoi_staff",
            "jujutsucraft:mei_mei_axe",
            "jujutsucraft:sword_ogi",
            "jujutsucraft:blazing_courage",
            "jujutsucraft:sword_miwa_kasumi",
            "jujutsucraft:pistol",
            "jujutsucraft:item_bullet",
            "jujutsucraft:mahito_hand_1",
            "jujutsucraft:mahito_hand_2",
            "jujutsucraft:hanami_hand",
            "jujutsucraft:gavel",
            "jujutsucraft:harisen",
            "jujutsucraft:kitchen_knife",
            "jujutsucraft:fester_life_blade",
            "jujutsucraft:daitengu_fan",
            "jujutsucraft:garuda_item_ball",
            "jujutsucraft:garuda_item",
            "jujutsucraft:dragon_bone",
            "jujutsucraft:sickle",
            "jujutsucraft:claws",
            "jujutsucraft:scissors",
            "jujutsucraft:knife",
            "jujutsucraft:sword_shigemo",
            "jujutsucraft:sword_kusakabe",
            "jujutsucraft:g_staff",
            "jujutsucraft:sword_option",
            "jujutsucraft:itadori_arm",
            "jujutsucraft:broom",
            "jujutsucraft:inverted_spear_of_heaven",
            "jujutsucraft:split_soul_katana",
            "jujutsucraft:black_rope",
            "jujutsucraft:playful_cloud",
            "jujutsucraft:sword_of_extermination",
            "jujutsucraft:supreme_martial_solution",
            "jujutsucraft:hiten");
    private static final List<PendingEntityAnimation> PENDING_ENTITY_ANIMATIONS = new ArrayList<>();

    private record PendingEntityAnimation(ResourceKey<Level> dimension, UUID entityId,
                                          String animationName, long playGameTime) {
    }


    // PUBLIC API called from mixin / tick handler


    /**
     * Called every tick from the combo tick handler while the entity is in combat.
     * Manages state machine transitions and executes per-tick logic for each phase.
     */
    public static void tickCombo(LevelAccessor world, Entity entity) {
        if (entity == null || world.isClientSide()) return;
        if (!(entity instanceof LivingEntity living)) return;
        tickAnimationCleanup(world, living);
        if (!AddonGameRules.addonEnabled(world)) return;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return;

        CompoundTag data = entity.getPersistentData();
        long now = living.tickCount;
        if (data.getLong(KEY_LAST_COMBO_TICK) == now) return;
        data.putLong(KEY_LAST_COMBO_TICK, now);
        NpcMartialProfile.clearExpiredCommittedSkillHit(data, now);

        ComboState state = getState(data);
        if (data.getBoolean(KEY_AUTO_COUNTER_ACTIVE)
                && state != ComboState.COUNTER_BEATDOWN) {
            clearAutoCounterState(data);
        }

        switch (state) {
            case IDLE -> tickIdle(world, living, data);
            case LIGHT_CHAIN -> tickLightChain(world, living, data);
            case HEAVY_FINISHER -> tickHeavyFinisher(world, living, data);
            case GRAB_STARTUP -> tickGrabStartup(world, living, data);
            case GRAB_HOLD -> tickGrabHold(world, living, data);
            case GRAB_THROW -> tickGrabThrow(world, living, data);
            case BEATDOWN -> tickBeatdown(world, living, data);
            case BEATDOWN_FINISHER -> tickBeatdownFinisher(world, living, data);
            case RECOVERY -> tickRecovery(world, living, data);
            case COUNTER_BEATDOWN -> tickCounterBeatdown(world, living, data);
        }
        syncMartialIfNeeded(living, false);
    }

    public static void tickDelayedEntityAnimations(ServerLevel level) {
        if (level == null || PENDING_ENTITY_ANIMATIONS.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        Iterator<PendingEntityAnimation> iterator = PENDING_ENTITY_ANIMATIONS.iterator();
        while (iterator.hasNext()) {
            PendingEntityAnimation pending = iterator.next();
            if (!pending.dimension().equals(level.dimension())) {
                continue;
            }
            if (now < pending.playGameTime()) {
                continue;
            }
            Entity entity = level.getEntity(pending.entityId());
            if (entity instanceof LivingEntity living && !entity.isRemoved()) {
                if (isGrabHoldAnimation(pending.animationName())) {
                    CompoundTag data = living.getPersistentData();
                    if (getState(data) != ComboState.GRAB_HOLD
                            || data.getString(KEY_TARGET_UUID).isEmpty()
                            || !data.getBoolean(ATTACKER_GRAB_ANIMATION_PLAYED)) {
                        iterator.remove();
                        continue;
                    }
                    data.putString(KEY_LAST_ANIM_ID, pending.animationName());
                } else if (ANIM_VICTIM_GRAB_1_HOLD.equals(pending.animationName())) {
                    CompoundTag data = living.getPersistentData();
                    if (!data.getBoolean(TARGET_GRABBED)
                            || data.getBoolean(TARGET_BEATDOWN_LOCKED)
                            || !data.getBoolean(TARGET_GRAB_ANIMATION_PLAYED)) {
                        iterator.remove();
                        continue;
                    }
                    data.putString(KEY_LAST_VICTIM_ANIM_ID, ANIM_VICTIM_GRAB_1_HOLD);
                    data.remove(TARGET_GRAB_HOLD_REFRESH_TICK);
                } else if (isSukunaSlashHoldAnimation(pending.animationName())) {
                    CompoundTag data = living.getPersistentData();
                    String sourceAnimation = sukunaSlashAnimationForHold(pending.animationName());
                    ComboState state = getState(data);
                    boolean beatdownHold = state == ComboState.BEATDOWN
                            && sourceAnimation.equals(data.getString(KEY_SUKUNA_CLUSTER_ANIM))
                            && (data.getBoolean(KEY_BEATDOWN_SUKUNA) || isSukunaBeatdown(living));
                    boolean finisherHold = ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD.equals(pending.animationName())
                            && (state == ComboState.BEATDOWN_FINISHER || state == ComboState.RECOVERY)
                            && ANIM_BEATDOWN_SLASH_OVERHEAD_R.equals(data.getString(KEY_LAST_ANIM_ID));
                    if (sourceAnimation.isEmpty() || (!beatdownHold && !finisherHold)) {
                        iterator.remove();
                        continue;
                    }
                    if (finisherHold) {
                        data.putString(KEY_LAST_ANIM_ID, ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD);
                    }
                } else if (ANIM_BEATDOWN_COOLHEAVY_HOLD.equals(pending.animationName())) {
                    CompoundTag data = living.getPersistentData();
                    ComboState state = getState(data);
                    String last = data.getString(KEY_LAST_ANIM_ID);
                    if ((state != ComboState.BEATDOWN_FINISHER && state != ComboState.RECOVERY)
                            || (!ANIM_BEATDOWN_JUMPKICK_R.equals(last)
                            && !ANIM_BEATDOWN_COOLHEAVY_HOLD.equals(last))) {
                        iterator.remove();
                        continue;
                    }
                    data.putString(KEY_LAST_ANIM_ID, ANIM_BEATDOWN_COOLHEAVY_HOLD);
                } else if (ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD.equals(pending.animationName())) {
                    CompoundTag data = living.getPersistentData();
                    String last = data.getString(KEY_LAST_VICTIM_ANIM_ID);
                    if (!ANIM_BEATDOWN_VICTIM_COOLHEAVY.equals(last)
                            && !ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD.equals(last)) {
                        iterator.remove();
                        continue;
                    }
                    data.putString(KEY_LAST_VICTIM_ANIM_ID, ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD);
                }
                dispatchScheduledEntityAnimation(level, living, pending.animationName());
            }
            iterator.remove();
        }
    }

    /**
     * Called after the physical RangeAttack path confirms contact for a player or NPC punch.
     * Routing per the martial-arts design:
     * <ul>
 * <li>during a grab hold every punch is a manual beatdown hit;</li>
 * <li>sneak + punch at 16+ combo hits full beatdown lock;</li>
 * <li>sneak + punch at 12-15 combo hits half-length beatdown lock;</li>
 * <li>sneak + punch at 8-11 combo hits knockback punch (requires Grappler training);</li>
 * <li>otherwise advances the light chain.</li>
     * </ul>
     */
    public static void onPhysicalHitLanded(LevelAccessor world, Entity attacker, double x, double y, double z) {
        onPhysicalHitLanded(world, attacker, null, x, y, z);
    }

    /** Credits a confirmed physical hit performed by a controlled mount to its rider. */
    public static void onDelegatedPhysicalHitLanded(LevelAccessor world, LivingEntity attacker,
                                                     LivingEntity confirmedTarget) {
        if (world == null || attacker == null || confirmedTarget == null) {
            return;
        }
        Vec3 impact = confirmedTarget.getBoundingBox().getCenter();
        onPhysicalHitLanded(world, attacker, confirmedTarget, impact.x, impact.y, impact.z);
    }

    private static void onPhysicalHitLanded(LevelAccessor world, Entity attacker, LivingEntity confirmedTarget,
                                           double x, double y, double z) {
        if (attacker == null || world.isClientSide()) return;
        if (!(attacker instanceof LivingEntity living)) return;
        if (!AddonGameRules.addonEnabled(world)) return;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return;
        if (attacker.getPersistentData().getBoolean(KEY_INTERNAL_STRIKE)) return;

        CompoundTag data = attacker.getPersistentData();
        ComboState state = getState(data);

        if (state == ComboState.GRAB_HOLD) {
            handleGrabPunch(world, living, data);
            return;
        }
        if (state == ComboState.GRAB_THROW) {
            return;
        }

        if (state == ComboState.IDLE || state == ComboState.LIGHT_CHAIN) {
            int hitCount = data.getInt(KEY_HIT_COUNT);
            String physicalSkillId = currentPhysicalSkillId(living);
            boolean sneaking = living.isShiftKeyDown();
            int fullBeatdownThreshold = AddonGameRules.martialBeatdownFullThreshold(world);

            if (sneaking) {
                if (hitCount >= fullBeatdownThreshold
                        && AddonGameRules.enabled(world, AddonGameRules.BEATDOWN_ENABLED)) {
                    if (tryStaggerBeatdown(world, living, data, confirmedTarget)) return;
                } else if (hitCount >= GRAB_SHORT_BEATDOWN_HITS && hitCount < fullBeatdownThreshold
                        && AddonGameRules.enabled(world, AddonGameRules.GRAB_ENABLED)) {
                    if (tryInitiateGrab(world, living, confirmedTarget)) return;
                } else if (hitCount >= GRAB_REQUIRED_HITS && hitCount <= GRAB_KNOCKBACK_MAX_HITS
                        && AddonGameRules.enabled(world, AddonGameRules.GRAB_ENABLED)) {
                    if (tryInitiateGrab(world, living, confirmedTarget)) return;
                }
            }
            advanceLightChain(world, living, data, confirmedTarget, x, y, z,
                    comboIncrementForPhysicalSkill(world, data, physicalSkillId));
            rememberPhysicalSkill(data, physicalSkillId);
        }
        syncMartialIfNeeded(living, true);
    }

    /**
     * Marks the start of a base physical punch. RangeAttackProcedure consumes this
     * marker only if one of the actual hurt calls succeeds.
     */
    public static void markPhysicalAttackStart(LevelAccessor world, Entity attacker) {
        if (attacker == null || world == null || world.isClientSide()) return;
        if (!(attacker instanceof LivingEntity)) return;
        if (!AddonGameRules.addonEnabled(world)) return;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return;

        CompoundTag data = attacker.getPersistentData();
        if (data.getBoolean(KEY_INTERNAL_STRIKE)) return;
        if (isHeldChargeStartup(data, attacker.tickCount)) {
            clearPendingPhysicalAttack(data);
            data.putLong(KEY_DEBUG_LAST_TICK, attacker.tickCount);
            data.putString(KEY_DEBUG_LAST_REASON, "held_charge_startup_ignored");
            data.putString(KEY_DEBUG_LAST_SHAPE, describeRangeShape(attacker));
            return;
        }

        long now = attacker.tickCount;
        boolean alreadyMarkedThisTick = data.getBoolean(KEY_PENDING_PHYSICAL_ATTACK)
                && data.getLong(KEY_PENDING_PHYSICAL_TICK) == now;
        boolean alreadyConfirmedThisTick = data.getLong(KEY_LAST_PHYSICAL_CONFIRM_TICK_STRICT) == now;
        data.putBoolean(KEY_PENDING_PHYSICAL_ATTACK, true);
        if (!alreadyConfirmedThisTick) {
            data.putBoolean(KEY_PENDING_PHYSICAL_CONSUMED, false);
        }
        data.putLong(KEY_PENDING_PHYSICAL_TICK, now);
        data.putLong(KEY_PENDING_PHYSICAL_VALID_UNTIL, now + hitConfirmGraceTicks(attacker));
        if (!alreadyMarkedThisTick) {
            data.putInt(KEY_DEBUG_ATTACK_STARTS, data.getInt(KEY_DEBUG_ATTACK_STARTS) + 1);
        }
        data.putLong(KEY_DEBUG_LAST_TICK, now);
        data.putString(KEY_DEBUG_LAST_REASON, "physical_start");
        data.putString(KEY_DEBUG_LAST_SHAPE, describeRangeShape(attacker));
    }

    /** Closes the active marker but leaves the short recent-hit window available for hurt-event fallback. */
    public static void markPhysicalAttackEnd(Entity attacker) {
        if (attacker == null) return;
        CompoundTag data = attacker.getPersistentData();
        long now = attacker.tickCount;
        if (!data.getBoolean(KEY_PENDING_PHYSICAL_ATTACK)
                && data.getLong(KEY_PENDING_PHYSICAL_TICK) <= 0L) {
            clearPendingBlackFlashProbe(data);
            return;
        }
        data.putBoolean(KEY_PENDING_PHYSICAL_ATTACK, false);
        if (data.getBoolean(KEY_PENDING_PHYSICAL_CONSUMED)) {
            data.putLong(KEY_PENDING_PHYSICAL_VALID_UNTIL, 0L);
            data.putLong(KEY_PENDING_PHYSICAL_TICK, 0L);
            clearPendingBlackFlashProbe(data);
            return;
        }
        data.putLong(KEY_PENDING_PHYSICAL_VALID_UNTIL,
                Math.max(data.getLong(KEY_PENDING_PHYSICAL_VALID_UNTIL), now + hitConfirmGraceTicks(attacker)));
    }

    static boolean isHeldChargeStartup(CompoundTag data) {
        return isHeldChargeStartup(data, Long.MIN_VALUE);
    }

    static boolean isHeldChargeStartup(CompoundTag data, long tick) {
        if (data == null || !data.getBoolean("PRESS_Z")
                || NpcMartialProfile.committedSkillHitActive(data, tick)) {
            return false;
        }
        if (data.getDouble("skill") != 0.0D) {
            return true;
        }
        if (data.getBoolean(ComboConstants.KEY_PENDING_PHYSICAL_ATTACK)) {
            return false;
        }
        return data.getDouble("Damage") > 0.0D
                || data.getDouble("cnt1") > 0.0D
                || data.getDouble("cnt2") > 0.0D
                || data.getDouble("cnt3") > 0.0D
                || data.getDouble("cnt4") > 0.0D
                || data.getDouble("cnt5") > 0.0D
                || data.getDouble("cnt6") > 0.0D;
    }

    static void clearPendingPhysicalAttack(CompoundTag data) {
        if (data == null) return;
        data.putBoolean(KEY_PENDING_PHYSICAL_ATTACK, false);
        data.putBoolean(KEY_PENDING_PHYSICAL_CONSUMED, false);
        data.putLong(KEY_PENDING_PHYSICAL_TICK, 0L);
        data.putLong(KEY_PENDING_PHYSICAL_VALID_UNTIL, 0L);
        clearPendingBlackFlashProbe(data);
    }

    /** Consumes at most one confirmed physical contact per punch execution. */
    public static void onRangeAttackConnected(LevelAccessor world, Entity attacker, Entity target, float amount) {
        if (world == null || attacker == null || target == null || world.isClientSide()) return;
        if (!AddonGameRules.addonEnabled(world)) return;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return;
        boolean physicalShape = isMartialPhysicalRangeAttack(attacker);
        if (!physicalShape) {
            return;
        }
        LivingEntity comboAttacker = resolvePhysicalComboAttacker(world, attacker);
        if (comboAttacker == null) {
            return;
        }
        CompoundTag data = comboAttacker.getPersistentData();
        boolean pendingPunch = data.getBoolean(KEY_PENDING_PHYSICAL_ATTACK);
        boolean implicitNpcPhysical = !pendingPunch
                && isImplicitNpcPhysicalConfirm(comboAttacker, target, amount);

        data.putInt(KEY_DEBUG_RANGE_HITS, data.getInt(KEY_DEBUG_RANGE_HITS) + 1);
        data.putLong(KEY_DEBUG_LAST_TICK, comboAttacker.tickCount);
        data.putString(KEY_DEBUG_LAST_TARGET, target.getName().getString());
        data.putString(KEY_DEBUG_LAST_SHAPE, describeRangeShape(attacker));

        if (data.getBoolean(KEY_INTERNAL_STRIKE)) {
            data.putString(KEY_DEBUG_LAST_REASON, "internal_strike_ignored");
            return;
        }
        if (data.getBoolean(KEY_PENDING_PHYSICAL_CONSUMED)
                && data.getLong(KEY_PENDING_PHYSICAL_TICK) == comboAttacker.tickCount) {
            data.putString(KEY_DEBUG_LAST_REASON, "range_hit_already_consumed");
            return;
        }
        if (data.getLong(KEY_LAST_PHYSICAL_CONFIRM_TICK_STRICT) == comboAttacker.tickCount) {
            data.putString(KEY_DEBUG_LAST_REASON, "physical_confirm_already_this_tick");
            return;
        }
        if (!pendingPunch && !implicitNpcPhysical) {
            data.putString(KEY_DEBUG_LAST_REASON, "range_hit_without_pending");
            return;
        }

        data.putBoolean(KEY_PENDING_PHYSICAL_CONSUMED, true);
        data.putBoolean(KEY_PENDING_PHYSICAL_ATTACK, false);
        clearPendingBlackFlashProbe(data);
        data.putInt(KEY_DEBUG_CONFIRMED_HITS, data.getInt(KEY_DEBUG_CONFIRMED_HITS) + 1);
        data.putLong(KEY_LAST_PHYSICAL_CONFIRM_TICK_STRICT, comboAttacker.tickCount);
        data.putString(KEY_DEBUG_LAST_REASON, implicitNpcPhysical
                ? "confirmed_npc_physical_hit"
                : "confirmed_physical_hit");
        onPhysicalHitLanded(world, comboAttacker, target instanceof LivingEntity targetLiving ? targetLiving : null,
                target.getX(), target.getY(), target.getZ());
    }

    private static boolean isImplicitNpcPhysicalConfirm(LivingEntity attacker, Entity target, float amount) {
        if (attacker == null || target == null || amount <= 0.0f) {
            return false;
        }
        if (attacker instanceof Player) {
            return false;
        }
        if (!hasSetAnimationMethod(attacker)) {
            return false;
        }
        if (attacker.getPersistentData().getBoolean(KEY_INTERNAL_STRIKE)) {
            return false;
        }
        return target instanceof LivingEntity && target != attacker;
    }

    /** Defers the 0.1 Black Flash probe hit so combo activation waits for the real damage hit first. */
    public static void rememberRangeAttackProbeHit(LevelAccessor world, Entity attacker, Entity target, float amount) {
        if (world == null || attacker == null || target == null || world.isClientSide()) return;
        if (!(attacker instanceof LivingEntity) || !(target instanceof LivingEntity)) return;
        CompoundTag data = attacker.getPersistentData();
        if (data.getBoolean(KEY_INTERNAL_STRIKE) || data.getBoolean(KEY_PENDING_PHYSICAL_CONSUMED)) return;
        if (!isMartialPhysicalRangeAttack(attacker)) return;
        if (!data.getBoolean(KEY_PENDING_PHYSICAL_ATTACK)) return;

        data.putBoolean(KEY_PENDING_BF_PROBE_HIT, true);
        data.putLong(KEY_PENDING_BF_PROBE_TICK, attacker.tickCount);
        data.putInt(KEY_PENDING_BF_PROBE_TARGET, target.getId());
        data.putDouble(KEY_PENDING_BF_PROBE_AMOUNT, amount);
        data.putString(KEY_DEBUG_LAST_REASON, "bf_probe_deferred");
    }

    /** Confirms a deferred Black Flash probe only when the real damage call did not already confirm. */
    public static void confirmPendingRangeProbeIfNeeded(LevelAccessor world, Entity attacker) {
        if (world == null || attacker == null || world.isClientSide()) return;
        if (!(attacker instanceof LivingEntity)) return;
        CompoundTag data = attacker.getPersistentData();
        if (!data.getBoolean(KEY_PENDING_BF_PROBE_HIT)) return;
        if (!isMartialPhysicalRangeAttack(attacker) || !data.getBoolean(KEY_PENDING_PHYSICAL_ATTACK)) {
            clearPendingBlackFlashProbe(data);
            return;
        }

        long probeTick = data.getLong(KEY_PENDING_BF_PROBE_TICK);
        if (data.getBoolean(KEY_PENDING_PHYSICAL_CONSUMED)
                || attacker.tickCount - probeTick > hitConfirmGraceTicks(attacker)) {
            clearPendingBlackFlashProbe(data);
            return;
        }

        Entity target = world instanceof ServerLevel serverLevel
                ? serverLevel.getEntity(data.getInt(KEY_PENDING_BF_PROBE_TARGET)) : null;
        float amount = (float)data.getDouble(KEY_PENDING_BF_PROBE_AMOUNT);
        clearPendingBlackFlashProbe(data);
        if (target instanceof LivingEntity) {
            onRangeAttackConnected(world, attacker, target, amount);
        }
    }

    private static void clearPendingBlackFlashProbe(CompoundTag data) {
        if (data == null) return;
        data.putBoolean(KEY_PENDING_BF_PROBE_HIT, false);
        data.remove(KEY_PENDING_BF_PROBE_TICK);
        data.remove(KEY_PENDING_BF_PROBE_TARGET);
        data.remove(KEY_PENDING_BF_PROBE_AMOUNT);
    }

    public static LivingEntity resolvePhysicalComboAttacker(LevelAccessor world, Entity damageEntity) {
        if (damageEntity == null || world == null || world.isClientSide()) {
            return null;
        }
        if (isDomainOrYutaSureHitDamage(damageEntity)) {
            return null;
        }
        if (!isMartialPhysicalRangeAttack(damageEntity)) {
            return null;
        }
        if (damageEntity instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    public static boolean isDomainOrYutaSureHitDamage(Entity damageEntity) {
        if (damageEntity == null) {
            return false;
        }
        CompoundTag data = damageEntity.getPersistentData();
        return data.getBoolean("DomainAttack")
                || data.getBoolean(YutaCopyStore.KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE);
    }

    /** Returns true for the base physical punch RangeAttack shape used by the OG mod. */
    public static boolean isMartialPhysicalRangeAttack(Entity attacker) {
        if (attacker == null) return false;
        CompoundTag data = attacker.getPersistentData();
        if (!data.getBoolean("attack")) return false;
        if (data.getBoolean("DomainAttack")) return false;
        return Math.round(data.getDouble("projectile_type")) == 1L
                && Math.round(data.getDouble("effect")) == 5L;
    }

    /** Returns true while a base physical punch can still be confirmed by a delayed hurt event. */
    public static boolean isRecentPhysicalAttack(Entity attacker) {
        if (attacker == null) return false;
        CompoundTag data = attacker.getPersistentData();
        if (isDomainOrYutaSureHitDamage(attacker)) return false;
        if (data.getBoolean(KEY_PENDING_PHYSICAL_CONSUMED)) return false;
        long until = data.getLong(KEY_PENDING_PHYSICAL_VALID_UNTIL);
        return until >= attacker.tickCount && data.getLong(KEY_PENDING_PHYSICAL_TICK) > 0L;
    }

    public static boolean shouldSuppressBasePhysicalAnimationForMartialAction(Entity attacker) {
        if (!(attacker instanceof LivingEntity living)) return false;
        LevelAccessor world = attacker.level();
        if (world == null || world.isClientSide()) return false;
        if (!AddonGameRules.addonEnabled(world)) return false;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return false;

        CompoundTag data = attacker.getPersistentData();
        ComboState state = getState(data);
        if (state == ComboState.GRAB_STARTUP || state == ComboState.GRAB_HOLD
                || state == ComboState.BEATDOWN || state == ComboState.BEATDOWN_FINISHER
                || state == ComboState.COUNTER_BEATDOWN) {
            return true;
        }

        if ((state == ComboState.IDLE || state == ComboState.LIGHT_CHAIN)
                && living.isShiftKeyDown()
                && data.getInt(KEY_HIT_COUNT) >= GRAB_REQUIRED_HITS
                && AddonGameRules.enabled(world, AddonGameRules.GRAB_ENABLED)
                && MartialSkills.grabUnlocked(attacker)) {
            return true;
        }
        return false;
    }

    public static boolean shouldSuppressOriginalPhysicalKnockback(Entity attacker, Entity target) {
        if (!(attacker instanceof LivingEntity) || !(target instanceof LivingEntity)) return false;
        LevelAccessor world = attacker.level();
        if (world == null || world.isClientSide()) return false;
        if (!AddonGameRules.addonEnabled(world)) return false;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return false;
        if (!isMartialPhysicalRangeAttack(attacker)) return false;

        CompoundTag attackerData = attacker.getPersistentData();
        ComboState state = getState(attackerData);
        if (state == ComboState.GRAB_STARTUP || state == ComboState.GRAB_HOLD
                || state == ComboState.BEATDOWN || state == ComboState.BEATDOWN_FINISHER
                || state == ComboState.COUNTER_BEATDOWN || state == ComboState.RECOVERY) {
            String targetUuid = attackerData.getString(KEY_TARGET_UUID);
            if (targetUuid.isEmpty() || targetUuid.equals(target.getStringUUID())) {
                return true;
            }
        }

        CompoundTag targetData = target.getPersistentData();
        return targetData.getString(TARGET_GRABBED_BY).equals(attacker.getStringUUID())
                && (targetData.getBoolean(TARGET_GRABBED) || targetData.getBoolean(TARGET_BEATDOWN_LOCKED));
    }

    private static int hitConfirmGraceTicks(Entity attacker) {
        return AddonGameRules.nonNegativeInt(attacker, AddonGameRules.MARTIAL_CONFIRM_GRACE_TICKS,
                PHYSICAL_HIT_CONFIRM_GRACE_TICKS);
    }

    /**
     * Legacy grab entry. Normal player flow now resolves the x8/x12/x16 tiers
     * before this can start a hold. Transitions to GRAB_STARTUP
     * if the Grappler branch has been trained (level 1+).
     */
    public static boolean tryInitiateGrab(LevelAccessor world, Entity attacker) {
        return tryInitiateGrab(world, attacker, null);
    }

    /**
     * NPC-only helper used by {@link NpcCombatBrain}. NPCs do not have real player input/combo routing, so
     * their AI can seed the small combo pool required by guard/parry/deflect and martial openers without
     * changing the player thresholds.
     */
    public static void primeNpcMartialResources(LivingEntity entity, int minHits) {
        if (entity == null || entity instanceof Player) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        int hits = Math.min(COMBO_HIT_MAX, Math.max(0, minHits));
        if (data.getInt(KEY_HIT_COUNT) < hits) {
            data.putInt(KEY_HIT_COUNT, hits);
        }
        if (data.getInt(KEY_COMBO_COUNT) < hits) {
            data.putInt(KEY_COMBO_COUNT, hits);
        }
        data.putInt(KEY_DECAY_TIMER, 0);
    }

    /**
     * NPC-only direct opener: lets smart AI start grab / beatdown from neutral combat without waiting for
     * player-style combo thresholds. This preserves the normal player combo gate because callers must be
     * non-player NPCs and all normal grab/beatdown state machine checks still run.
     */
    public static boolean tryNpcMartialOpener(LevelAccessor world, LivingEntity npc, LivingEntity target,
                                              boolean preferBeatdown) {
        if (world == null || world.isClientSide() || npc == null || target == null || npc instanceof Player) {
            return false;
        }
        if (!npc.isAlive() || !target.isAlive() || npc == target || target.level() != npc.level()) {
            return false;
        }
        if (!AddonGameRules.addonEnabled(world)
                || !AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)
                || !AddonGameRules.enabled(world, AddonGameRules.NPC_GRAB_BEATDOWN_ENABLED)
                || !AddonGameRules.enabled(world, AddonGameRules.NPC_DIRECT_MARTIAL_OPENERS_ENABLED)) {
            return false;
        }
        CompoundTag data = npc.getPersistentData();
        ComboState state = getState(data);
        if (state != ComboState.IDLE && state != ComboState.LIGHT_CHAIN) {
            return false;
        }
        if (target.distanceTo(npc) > GRAB_RANGE + 2.0D || isTargetNearDeath(target)) {
            return false;
        }
        if (!canMartialContactTarget(npc, target)) {
            return false;
        }

        faceEntity(npc, target);
        if (preferBeatdown && AddonGameRules.enabled(world, AddonGameRules.BEATDOWN_ENABLED)
                && MartialSkills.beatdownChainUnlocked(npc)) {
            primeNpcMartialResources(npc, AddonGameRules.martialBeatdownFullThreshold(world));
            return tryBeatdownLock(world, npc, data, MartialSkills.staggerBeatdownHits(npc), target, true);
        }

        if (AddonGameRules.enabled(world, AddonGameRules.GRAB_ENABLED)
                && MartialSkills.grabUnlocked(npc)) {
            primeNpcMartialResources(npc, GRAB_REQUIRED_HITS);
            data.putBoolean(KEY_NPC_THROW_ONLY_GRAB, true);
            boolean started = tryInitiateGrab(world, npc, target);
            if (started) {
                data.putBoolean(KEY_NPC_AUTO_GRAB_ACTION, true);
                data.putInt(KEY_NPC_AUTO_GRAB_DELAY, 5 + npc.getRandom().nextInt(4));
            } else {
                data.remove(KEY_NPC_THROW_ONLY_GRAB);
            }
            return started;
        }
        return false;
    }

    /**
     * NPC-only light-chain pressure used by {@link NpcCombatBrain} when the utility brain chooses
     * basic melee. Base JJC NPC melee can stall at point blank while cooldown/pathing state waits
     * for another generated AI tick; this helper gives the addon brain a conservative active
     * punch that still runs through the normal JJC {@link RangeAttackProcedure} damage/guard path.
     * Light-chain state advances only from the normal confirmed-hit callback, so whiffs do not build combo.
     */
    public static boolean tryNpcLightChainStrike(LevelAccessor world, LivingEntity npc, LivingEntity target) {
        if (world == null || world.isClientSide() || npc == null || target == null || npc instanceof Player) {
            return false;
        }
        if (!npc.isAlive() || !target.isAlive() || npc == target || target.level() != npc.level()) {
            return false;
        }
        if (!AddonGameRules.addonEnabled(world)
                || !AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)
                || !AddonGameRules.enabled(world, AddonGameRules.NPC_MARTIAL_COMBO_ENABLED)) {
            return false;
        }

        CompoundTag data = npc.getPersistentData();
        ComboState state = getState(data);
        if (state != ComboState.IDLE && state != ComboState.LIGHT_CHAIN) {
            return false;
        }
        if (data.getBoolean(KEY_INTERNAL_STRIKE) || isTargetNearDeath(target)) {
            return false;
        }

        double reach = Math.max(GRAB_RANGE + 0.75D, npc.getBbWidth() + target.getBbWidth() + 3.0D);
        if (npc.distanceTo(target) > reach) {
            return false;
        }
        if (!LogicAttackProcedure.execute(world, npc, target) || !canMartialContactTarget(npc, target)) {
            return false;
        }

        faceEntity(npc, target);
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }

        int hitBefore = Math.max(0, data.getInt(KEY_HIT_COUNT));
        data.putDouble("Damage", lightChainSwingDamage(hitBefore));
        data.putDouble("knockback", LIGHT_HIT_KNOCKBACK);
        data.putBoolean("attack", true);
        data.putString(KEY_TARGET_UUID, target.getStringUUID());

        Vec3 hitPos = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
        double attackRange = Math.max(1.0D, Math.min(1.75D, getEntityRange(npc)));
        executeConfirmablePhysicalRangeAttack(world, npc, hitPos.x, hitPos.y, hitPos.z, attackRange);
        return true;
    }

    private static boolean tryInitiateGrab(LevelAccessor world, Entity attacker, LivingEntity preferredTarget) {
        if (attacker == null || world.isClientSide()) return false;
        if (!(attacker instanceof LivingEntity living)) return false;
        if (!AddonGameRules.addonEnabled(world)) return false;
        if (!AddonGameRules.enabled(world, AddonGameRules.GRAB_ENABLED)) return false;
        if (!MartialSkills.grabUnlocked(attacker)) return false;

        CompoundTag data = attacker.getPersistentData();
        ComboState state = getState(data);
        int hitCount = data.getInt(KEY_HIT_COUNT);

        if ((state == ComboState.IDLE || state == ComboState.LIGHT_CHAIN) && hitCount >= GRAB_REQUIRED_HITS) {
            if (preferredTarget != null && preferredTarget.isAlive() && preferredTarget != living
                    && preferredTarget.distanceTo(living) <= GRAB_RANGE + 2.0
                    && !canMartialContactTarget(living, preferredTarget)) {
                return false;
            }
            InteractionHand grabHand = resolveUsableGrabHand(living);
            if (grabHand == null) {
                sendNoGrabArmHint(living, data);
                return false;
            }
            clearAutoCounterState(data);
            clearGrabAttackerAnimationState(data);
            setState(data, ComboState.GRAB_STARTUP);
            data.putInt(KEY_TIMER, 0);
            data.putString(KEY_GRAB_HAND, handKey(grabHand));
            data.putInt(KEY_GRAB_START_HITS, hitCount);
            data.putInt(KEY_GRAB_VARIANT, 1 + living.getRandom().nextInt(2));
            data.putBoolean(KEY_BEATDOWN_LONG, false);
            data.putBoolean(KEY_BEATDOWN_SUKUNA, false);
            if (preferredTarget != null && preferredTarget.isAlive() && preferredTarget != living
                    && preferredTarget.distanceTo(living) <= GRAB_RANGE + 2.0
                    && canMartialContactTarget(living, preferredTarget)) {
                data.putString(KEY_TARGET_UUID, preferredTarget.getStringUUID());
                positionGrabVictim(living, preferredTarget);
                applyTargetLock(world, living, preferredTarget, GRAB_STARTUP_TICKS + 8, false);
            } else {
                data.remove(KEY_TARGET_UUID);
            }
            cancelSneakForMartial(living);
            playSound(world, living, SOUND_GRAB_CONNECT, 0.6f, 1.2f);
            syncMartialIfNeeded(living, true);
            return true;
        }
        return false;
    }

    private static boolean startGrabKnockbackThrow(LevelAccessor world, LivingEntity entity,
                                                   LivingEntity target, CompoundTag data) {
        if (target == null || !target.isAlive()) return false;
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return false;
        }
        cancelSneakForMartial(entity);
        positionGrabVictim(entity, target);
        applyTargetLock(world, entity, target, grabThrowImpactTicks(entity, data) + 6, true);
        playGrabKnockbackAnimation(world, entity, target, data);

        setState(data, ComboState.GRAB_THROW);
        data.putInt(KEY_TIMER, 0);
        data.putInt(KEY_GRAB_TICKS, 0);
        syncMartialIfNeeded(entity, true);
        return true;
    }

    private static boolean resolveGrabKnockbackThrow(LevelAccessor world, LivingEntity entity,
                                                     LivingEntity target, CompoundTag data) {
        if (target == null || !target.isAlive()) return false;
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return false;
        }
        double damage = grabKnockbackPunchDamage(entity);
        entity.getPersistentData().putDouble("Damage", damage);
        entity.getPersistentData().putDouble("knockback", grabKnockbackPunchKnockback(entity));
        entity.getPersistentData().putBoolean("attack", true);
        DamageFixProcedure.execute(entity);

        // Single amplifier path (BUG 2 fix, Req 2.3): keep only the OG DamageFixProcedure scaling on
        // this physical hit; do not stack the addon damageDealtMultiplier on top.
        double finalDamage = entity.getPersistentData().getDouble("Damage");
        hurtAsInternal(entity, target, (float) finalDamage);
        prepareForMartialLaunch(entity, target);
        releaseGrabbedTarget(world, entity, data);
        applyThrowKnockbackFromLook(entity, target);
        spawnGrabKnockbackFx(world, entity, target);

        addComboHits(data, COMBO_NORMAL_HIT_INCREMENT);
        data.remove(KEY_LAST_PHYSICAL_SKILL_ID);
        data.putInt(KEY_BEATDOWN_HITS, 0);
        data.putInt(KEY_BEATDOWN_HIT_COUNT, 0);
        data.putInt(KEY_BEATDOWN_MAX, 0);
        playSound(world, target, SOUND_BEATDOWN_FINISH, 0.95f, 0.78f);
        CombatTrainingHandler.grantXp(entity, XpBalance.Action.HEAVY_FINISHER, target.getStringUUID());
        restoreFlowControlCursedEnergy(entity, 2.0);
        applyCooldownTrim(entity);
        enterRecoveryPreservingHits(data);
        syncMartialIfNeeded(entity, true);
        return true;
    }

    /**
     * Shows a periodic hint to players whose grab is still locked behind Grappler training.
     */
    private static void sendNoGrabArmHint(LivingEntity entity, CompoundTag data) {
        if (!(entity instanceof ServerPlayer player)) return;
        long lastHint = data.getLong(KEY_GRAB_HINT_TICK);
        if (player.tickCount - lastHint < 60) return;
        data.putLong(KEY_GRAB_HINT_TICK, player.tickCount);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "\u00a78[\u00a77Martial Arts\u00a78] \u00a7cGrab needs at least one usable arm."), true);
    }

    /**
     * Resets the combo state completely. Called on death, dimension change, logout, etc.
     */
    public static void resetCombo(Entity entity) {
        resetCombo(entity, false);
    }

    public static void resetComboPreservingHits(Entity entity) {
        resetCombo(entity, true);
    }

    private static void resetCombo(Entity entity, boolean preserveHits) {
        if (entity == null) return;
        CompoundTag data = entity.getPersistentData();
        int preservedHits = Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_HIT_COUNT)));
        int preservedCombo = Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_COMBO_COUNT)));
        if (entity instanceof LivingEntity living) {
            stopNamedEntityAnimation(entity.level(), living);
        }
        setState(data, ComboState.IDLE);
        data.putInt(KEY_HIT_COUNT, preserveHits ? preservedHits : 0);
        data.putInt(KEY_COMBO_COUNT, preserveHits ? preservedCombo : 0);
        data.remove(KEY_LAST_PHYSICAL_SKILL_ID);
        data.putInt(KEY_TIMER, 0);
        data.putInt(KEY_DECAY_TIMER, 0);
        data.putInt(KEY_GRAB_TICKS, 0);
        data.putInt(KEY_BEATDOWN_HITS, 0);
        data.putInt(KEY_BEATDOWN_HIT_COUNT, 0);
        data.putInt(KEY_RECOVERY_TIMER, 0);
        data.putBoolean(KEY_BEATDOWN_LONG, false);
        data.putBoolean(KEY_BEATDOWN_SUKUNA, false);
        data.putBoolean(KEY_PENDING_PHYSICAL_ATTACK, false);
        data.putBoolean(KEY_PENDING_PHYSICAL_CONSUMED, false);
        data.putLong(KEY_PENDING_PHYSICAL_TICK, 0L);
        data.putLong(KEY_PENDING_PHYSICAL_VALID_UNTIL, 0L);
        data.putLong(KEY_LAST_PHYSICAL_CONFIRM_TICK_STRICT, 0L);
        data.putLong(KEY_LAST_COMBO_TICK, 0L);
        data.putBoolean(KEY_INTERNAL_STRIKE, false);
        data.putBoolean(KEY_COMBO_TEST_LOCK, false);
        data.remove(KEY_RECOVERY_PRESERVE_HITS);

        clearTerminalCombatState(entity, data);

        // Release grabbed target if any
        releaseGrabbedTarget(entity.level(), entity, data);
        data.remove(KEY_TARGET_UUID);
        data.remove(KEY_GRAB_HAND);
        data.remove(KEY_GRAB_START_HITS);
        data.remove(KEY_GRAB_VARIANT);
        data.remove(KEY_GRAB_CONFIRM_QUEUED);
        data.remove(KEY_NPC_AUTO_GRAB_ACTION);
        data.remove(KEY_NPC_AUTO_GRAB_DELAY);
        data.remove(KEY_NPC_THROW_ONLY_GRAB);
        clearGrabAttackerAnimationState(data);
        data.remove(KEY_BEATDOWN_LONG);
        data.remove(KEY_BEATDOWN_SUKUNA);
        resetBeatdownClusterState(data);
        data.remove(KEY_DODGE_ESCAPE_USED);
        data.remove(ComboConstants.KEY_NPC_CLASH_TRIED);
        clearAutoCounterState(data);
        if (entity instanceof LivingEntity living) {
            syncMartialIfNeeded(living, true);
        }
    }

    private static void clearTerminalCombatState(Entity entity, CompoundTag data) {
        if (entity instanceof LivingEntity living) {
            BeatdownClashSystem.cancelForTerminal(living);
        }
        data.putBoolean(TARGET_GRABBED, false);
        data.putBoolean(TARGET_BEATDOWN_LOCKED, false);
        data.remove(TARGET_GRABBED_BY);
        data.remove(TARGET_LOCK_UNTIL);
        data.remove(KEY_GRABBED_TARGET_UUID);
        data.remove(KEY_BEATDOWN_ATTACKER_UUID);
        data.remove(KEY_BEATDOWN_LOCKED);
        data.remove(KEY_DODGE_COOLDOWN_UNTIL);
        data.remove(KEY_DODGE_IFRAME_UNTIL);
        data.remove(KEY_LAST_SHIFT_TAP_TICK);
        data.remove(KEY_GUARD_QUEUED);
        data.remove(KEY_GUARD_QUEUED_UNTIL);
        data.remove(KEY_CLASH_SESSION_ID);
        data.remove(KEY_BEATDOWN_LAST_ANIM);
        data.remove(KEY_SUKUNA_CLUSTER_ANIM);
        data.putInt(KEY_SUKUNA_CLUSTER_HITS_REMAINING, 0);
        data.remove(KEY_SUKUNA_CLUSTER_HOLD_READY_TICK);
        data.remove(KEY_LAST_ANIM_ID);
        data.remove(KEY_LAST_VICTIM_ANIM_ID);
        data.remove(TARGET_GRAB_ANIMATION_PLAYED);
        data.remove(TARGET_GRAB_HOLD_REFRESH_TICK);
        data.remove(TARGET_GRAB_HOLD_REPLAY_TICK);
    }


    // STATE MACHINE per-tick handlers


    private static void tickIdle(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        // Nothing to do waiting for onPhysicalHitLanded
    }

    private static void tickLightChain(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        if (data.getBoolean(KEY_COMBO_TEST_LOCK)) {
            data.putInt(KEY_DECAY_TIMER, 0);
            if (data.getInt(KEY_HIT_COUNT) <= 0) {
                setState(data, ComboState.IDLE);
            }
            return;
        }

        int decay = data.getInt(KEY_DECAY_TIMER) + 1;
        data.putInt(KEY_DECAY_TIMER, decay);

        // Combo drops if no hit within the (Combo Mastery-extended) decay window
        if (decay > MartialSkills.comboWindowTicks(entity)) {
            int hitCount = data.getInt(KEY_HIT_COUNT);
            if (hitCount >= HEAVY_FINISHER_MIN_HITS) {
                // Long chains end with a heavy finisher reward
                setState(data, ComboState.HEAVY_FINISHER);
                data.putInt(KEY_TIMER, 0);
                playSound(world, entity, SOUND_HEAVY_WINDUP, 0.8f, 0.8f);
            } else {
                // Combo dropped
                dropCombo(world, entity, data);
            }
        }
    }

    private static void tickHeavyFinisher(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int timer = data.getInt(KEY_TIMER) + 1;
        data.putInt(KEY_TIMER, timer);

        // Slowdown during wind-up (mirrors OG MobEffects.f_19597_ pattern)
        if (!entity.level().isClientSide()) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 3, false, false));
        }

        if (timer >= AddonGameRules.martialHeavyFinisherWindupTicks(entity)) {
            executeHeavyFinisher(world, entity, data);
            enterRecovery(data);
        }
    }

    private static void tickGrabStartup(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int timer = data.getInt(KEY_TIMER) + 1;
        data.putInt(KEY_TIMER, timer);
        cancelSneakForMartial(entity);

        if (!MartialSkills.grabUnlocked(entity)) {
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        if (!ensureGrabHandUsable(entity, data)) {
            sendNoGrabArmHint(entity, data);
            dropCombo(world, entity, data);
            return;
        }

        // Lunge forward
        Vec3 look = entity.getLookAngle();
        entity.setDeltaMovement(look.x * 0.4, entity.getDeltaMovement().y, look.z * 0.4);
        LivingEntity primedTarget = resolveTarget(world, data);
        if (primedTarget != null && primedTarget.isAlive()
                && primedTarget.distanceTo(entity) <= GRAB_RANGE + 2.0
                && canMartialContactTarget(entity, primedTarget)) {
            positionGrabVictim(entity, primedTarget);
            applyTargetLock(world, entity, primedTarget, 6, false);
        }

        if (timer >= GRAB_STARTUP_TICKS) {
            // Try to connect grab
            LivingEntity target = primedTarget;
            if (target == null || !target.isAlive() || target.distanceTo(entity) > GRAB_RANGE + 2.0) {
                target = findGrabTarget(world, entity);
            }
            if (target != null) {
                if (isTargetNearDeath(target)) {
                    releaseGrabOnNearDeath(target);
                    dropCombo(world, entity, data);
                    return;
                }
                if (!canMartialContactTarget(entity, target)) {
                    releaseGrabbedTarget(world, entity, data);
                    dropCombo(world, entity, data);
                    return;
                }
                setState(data, ComboState.GRAB_HOLD);
                data.putString(KEY_TARGET_UUID, target.getStringUUID());
                data.putInt(KEY_GRAB_TICKS, 0);
                data.putInt(KEY_BEATDOWN_HITS, 0);
                data.putInt(KEY_BEATDOWN_HIT_COUNT, 0);
                data.putInt(KEY_BEATDOWN_MAX, 0);
                cancelSneakForMartial(entity);
                playSound(world, entity, SOUND_GRAB_CONNECT, 1.0f, 1.0f);
                CombatTrainingHandler.grantXp(entity, XpBalance.Action.GRAB, target.getStringUUID());
                addComboHits(data, COMBO_NORMAL_HIT_INCREMENT);

                positionGrabVictim(entity, target);
                applyTargetLock(world, entity, target, 8, false);
                playGrabHoldAnimation(world, entity, target, data);
                spawnGrabLockVfx(world, entity, target);
                if (data.getBoolean(KEY_GRAB_CONFIRM_QUEUED)) {
                    data.remove(KEY_GRAB_CONFIRM_QUEUED);
                    handleGrabPunch(world, entity, data);
                }
            } else {
                // Grab whiffed
                dropCombo(world, entity, data);
            }
        }
    }

    private static void tickGrabHold(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int grabTicks = data.getInt(KEY_GRAB_TICKS) + 1;
        data.putInt(KEY_GRAB_TICKS, grabTicks);
        cancelSneakForMartial(entity);

        if (!MartialSkills.grabUnlocked(entity)) {
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        LivingEntity target = resolveTarget(world, data);
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (target == null || !target.isAlive() || target.distanceTo(entity) > GRAB_RANGE * 2) {
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }

        if (!ensureGrabHandUsable(entity, data)) {
            sendNoGrabArmHint(entity, data);
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        // Keep target locked in front of attacker
        positionGrabVictim(entity, target);
        applyTargetLock(world, entity, target, 6, false);
        maintainGrabAttackerAnimation(world, entity, data, grabTicks);

        // Slowdown on both
        if (!entity.level().isClientSide()) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 2, false, false));
        }

        if (!(entity instanceof Player) && shouldNpcResolveGrab(data, grabTicks)) {
            data.remove(KEY_NPC_AUTO_GRAB_ACTION);
            data.remove(KEY_NPC_AUTO_GRAB_DELAY);
            handleGrabPunch(world, entity, data);
            return;
        }

        // Timeout (extended by Grappler training) throw target away
        if (grabTicks >= MartialSkills.grabHoldMaxTicks(entity)) {
            releaseGrabbedTarget(world, entity, data);
            Vec3 throwDir = entity.getLookAngle().scale(1.5);
            target.setDeltaMovement(throwDir.x, 0.4, throwDir.z);
            enterRecovery(data);
        }
    }

    private static boolean shouldNpcResolveGrab(CompoundTag data, int grabTicks) {
        if (data == null) {
            return false;
        }
        int delay = data.getBoolean(KEY_NPC_AUTO_GRAB_ACTION)
                ? Math.max(1, data.getInt(KEY_NPC_AUTO_GRAB_DELAY))
                : 10;
        return grabTicks >= delay;
    }

    private static void tickGrabThrow(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int timer = data.getInt(KEY_TIMER) + 1;
        data.putInt(KEY_TIMER, timer);
        cancelSneakForMartial(entity);

        if (!MartialSkills.grabUnlocked(entity)) {
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        LivingEntity target = resolveTarget(world, data);
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (target == null || !target.isAlive()) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }

        if (!ensureGrabHandUsable(entity, data)) {
            sendNoGrabArmHint(entity, data);
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        int impactTick = grabThrowImpactTicks(entity, data);
        if (timer < impactTick) {
            positionThrowVictim(entity, target, timer, impactTick);
            applyTargetLock(world, entity, target, impactTick - timer + 6, true);
            if (!entity.level().isClientSide()) {
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 3, false, false));
            }
            if (timer == 1 || timer % 4 == 0) {
                spawnBeatdownFinisherChargeFx(world, entity, target, timer);
            }
            return;
        }

        resolveGrabKnockbackThrow(world, entity, target, data);
    }

    /**
     * Handles a manual punch while holding a grab. The first punch is always
     * allowed; chaining further punches requires the Beatdown training branch.
     */
    private static void handleGrabPunch(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        if (!MartialSkills.grabUnlocked(entity)) {
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        LivingEntity target = resolveTarget(world, data);
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (target == null || !target.isAlive()) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }

        if (!ensureGrabHandUsable(entity, data)) {
            sendNoGrabArmHint(entity, data);
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        int grabStartHits = data.getInt(KEY_GRAB_START_HITS);
        if (grabStartHits <= 0) grabStartHits = data.getInt(KEY_HIT_COUNT);

        if (!(entity instanceof Player) && data.getBoolean(KEY_NPC_THROW_ONLY_GRAB)) {
            startGrabKnockbackThrow(world, entity, target, data);
            return;
        }

        if (grabStartHits >= GRAB_REQUIRED_HITS && grabStartHits <= GRAB_KNOCKBACK_MAX_HITS) {
            startGrabKnockbackThrow(world, entity, target, data);
            return;
        }

        if (!AddonGameRules.enabled(entity.level(), AddonGameRules.BEATDOWN_ENABLED)
                || !MartialSkills.beatdownChainUnlocked(entity)) {
            startGrabKnockbackThrow(world, entity, target, data);
            return;
        }

        int maxHits;
        if (grabStartHits >= GRAB_SHORT_BEATDOWN_HITS && grabStartHits <= GRAB_SHORT_BEATDOWN_MAX_HITS) {
            int fullHits = MartialSkills.staggerBeatdownHits(entity);
            maxHits = Math.max(1, fullHits / 2);
        } else {
            maxHits = MartialSkills.manualBeatdownMaxHits(entity);
        }

        cancelSneakForMartial(entity);
        clearAutoCounterState(data);
        setState(data, ComboState.BEATDOWN);
        data.putInt(KEY_TIMER, 0);
        data.putInt(KEY_BEATDOWN_HITS, 0);
        data.putInt(KEY_BEATDOWN_MAX, maxHits);
        data.putBoolean(KEY_BEATDOWN_LONG, false);
        data.putBoolean(KEY_BEATDOWN_SUKUNA, isSukunaBeatdown(entity));
        resetBeatdownClusterState(data);
        positionLockedTarget(entity, target, 1.35);
        applyTargetLock(world, entity, target, 10, true);
        applyAttackerBeatdownLock(entity, beatdownLockTicks(entity), true);
        spawnBeatdownLockVfx(world, entity, target);
        spawnBeatdownStartupFx(world, entity, target);
        int hits = 0;
        if (executeBeatdownHit(world, entity, target, data, hits)) {
            hits = 1;
            recordBeatdownHitCount(data, hits);
        }

        // tickBeatdown advances to the finisher after the opening hit animation has fully played.
    }

    public static boolean tryConfirmGrabHoldSkillInput(LevelAccessor world, Entity entity) {
        if (world == null || world.isClientSide() || !(entity instanceof LivingEntity living)) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        ComboState state = getState(data);
        if (data.getBoolean(KEY_INTERNAL_STRIKE)) {
            if (state == ComboState.GRAB_STARTUP
                    || state == ComboState.GRAB_HOLD
                    || state == ComboState.GRAB_THROW
                    || state == ComboState.BEATDOWN
                    || state == ComboState.BEATDOWN_FINISHER
                    || state == ComboState.COUNTER_BEATDOWN) {
                clearConsumedGrabConfirmInput(data);
                return true;
            }
            return false;
        }
        if (state == ComboState.GRAB_STARTUP) {
            data.putBoolean(KEY_GRAB_CONFIRM_QUEUED, true);
            clearConsumedGrabConfirmInput(data);
            return true;
        }
        if (state == ComboState.GRAB_HOLD) {
            clearConsumedGrabConfirmInput(data);
            handleGrabPunch(world, living, data);
            return true;
        }
        if (state == ComboState.GRAB_THROW
                || state == ComboState.BEATDOWN
                || state == ComboState.BEATDOWN_FINISHER
                || state == ComboState.COUNTER_BEATDOWN) {
            clearConsumedGrabConfirmInput(data);
            return true;
        }
        return false;
    }

    static void clearConsumedGrabConfirmInput(CompoundTag data) {
        if (data == null) return;
        data.putBoolean("PRESS_Z", false);
        data.putDouble("skill", 0.0D);
    }

    /**
     * Triggered by sneak + punch with a 16+ hit combo: locks the target in
     * front of the attacker and locks it into a short Barrage-style auto
     * beatdown that reuses the OG Attack4Consecutive weak/strong attack flow.
     */
    public static boolean tryStaggerBeatdown(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        return tryStaggerBeatdown(world, entity, data, null);
    }

    private static boolean tryStaggerBeatdown(LevelAccessor world, LivingEntity entity, CompoundTag data,
                                             LivingEntity preferredTarget) {
        return tryBeatdownLock(world, entity, data, MartialSkills.staggerBeatdownHits(entity), preferredTarget);
    }

    private static boolean tryBeatdownLock(LevelAccessor world, LivingEntity entity, CompoundTag data,
                                           int maxHits, LivingEntity preferredTarget) {
        return tryBeatdownLock(world, entity, data, maxHits, preferredTarget, true);
    }

    private static boolean tryBeatdownLock(LevelAccessor world, LivingEntity entity, CompoundTag data,
                                           int maxHits, LivingEntity preferredTarget, boolean longBeatdown) {
        if (!MartialSkills.beatdownChainUnlocked(entity)) {
            return false;
        }
        LivingEntity target = preferredTarget != null && preferredTarget.isAlive() && preferredTarget != entity
                && preferredTarget.distanceTo(entity) <= GRAB_RANGE + 2.0 ? preferredTarget : null;
        if (target == null) {
            target = findGrabTarget(world, entity);
        }
        if (target == null) return false;
        // Near-Death rule-set: a near-death victim is never locked into a
        // beatdown; ensure any lingering grab on it is released instead.
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            return false;
        }
        if (!canMartialContactTarget(entity, target)) {
            return false;
        }

        InteractionHand grabHand = resolveUsableGrabHand(entity);
        if (grabHand == null) {
            sendNoGrabArmHint(entity, data);
            return false;
        }

        data.putString(KEY_GRAB_HAND, handKey(grabHand));
        if (data.getInt(KEY_GRAB_VARIANT) < 1 || data.getInt(KEY_GRAB_VARIANT) > 2) {
            data.putInt(KEY_GRAB_VARIANT, 1 + entity.getRandom().nextInt(2));
        }
        cancelSneakForMartial(entity);
        clearAutoCounterState(data);
        positionLockedTarget(entity, target, 1.35);
        applyTargetLock(world, entity, target, 12, true);
        spawnBeatdownLockVfx(world, entity, target);
        spawnBeatdownStartupFx(world, entity, target);

        setState(data, ComboState.BEATDOWN);
        data.putString(KEY_TARGET_UUID, target.getStringUUID());
        data.putInt(KEY_BEATDOWN_HITS, 0);
        data.putInt(KEY_BEATDOWN_HIT_COUNT, 0);
        data.putInt(KEY_TIMER, 0);
        data.putInt(KEY_BEATDOWN_MAX, Math.max(1, maxHits));
        data.putBoolean(KEY_BEATDOWN_LONG, longBeatdown);
        data.putBoolean(KEY_BEATDOWN_SUKUNA, isSukunaBeatdown(entity));
        resetBeatdownClusterState(data);
        applyAttackerBeatdownLock(entity, beatdownLockTicks(entity), true);

        playSound(world, entity, SOUND_GRAB_CONNECT, 1.0f, 0.7f);
        CombatTrainingHandler.grantXp(entity, XpBalance.Action.GRAB, target.getStringUUID());
        addComboHits(data, COMBO_NORMAL_HIT_INCREMENT);

        if (executeBeatdownHit(world, entity, target, data, 0)) {
            recordBeatdownHitCount(data, 1);
        }
        // tickBeatdown advances to the finisher after the opening hit animation has fully played.
        syncMartialIfNeeded(entity, true);
        return true;
    }

    /**
 * Stagger auto beatdown tick a short Barrage flurry driven through the OG
     * AttackWeakProcedure so the original animations, sounds, and strike VFX play.
     */
    private static void tickBeatdown(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int timer = data.getInt(KEY_TIMER) + 1;
        data.putInt(KEY_TIMER, timer);

        LivingEntity target = resolveTarget(world, data);
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (target == null || !target.isAlive()) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }

        if (!ensureGrabHandUsable(entity, data)) {
            sendNoGrabArmHint(entity, data);
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        if (!entity.level().isClientSide()) {
            long tick = entity.level().getGameTime();
            Optional<BeatdownClashSystem.BeatdownClashSession> resolved =
                    BeatdownClashSystem.resolveIfReady(entity, target, tick);
            if (resolved.isPresent()) {
                // finalizeResolution already releases the lock, applies the clash finisher, and resets the
                // attacker with resetComboPreservingHits. Do not enter normal recovery here; that would wipe
                // the preserved combo after a victim-win clash.
                syncMartialIfNeeded(entity, true);
                return;
            }
            if (BeatdownClashSystem.isDamagePaused(entity, target, tick)) {
                syncMartialIfNeeded(entity, true);
                return;
            }
        }

        // Keep target locked in front of the attacker (mirrors OG Barrage damping). This must stay after the
        // clash pause check: an active Beatdown_Clash owns both fighters' freeze/animation and must not have
        // the normal beatdown STUN/Target_Lock re-applied over it every tick.
        positionLockedTarget(entity, target, 1.35);
        applyTargetLock(world, entity, target, 8, true);
        applyAttackerBeatdownLock(entity, beatdownLockTicks(entity), false);
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(0.5, 0.5, 0.5));
        if (!entity.level().isClientSide()) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 2, false, false));
        }

        int beatdownHits = data.getInt(KEY_BEATDOWN_HITS);
        int maxHits = Math.max(1, data.getInt(KEY_BEATDOWN_MAX));

        // Damage is animation-locked: one hit is counted only after one punch animation is fired.
        boolean sukunaTick = data.getBoolean(KEY_BEATDOWN_SUKUNA) || isSukunaBeatdown(entity);
        int hitInterval = beatdownHitInterval(entity, sukunaTick);
        if (timer % hitInterval == 0 && beatdownHits < maxHits) {
            if (executeBeatdownHit(world, entity, target, data, beatdownHits)) {
                beatdownHits++;
                recordBeatdownHitCount(data, beatdownHits);
            }
        }

        // Transition to finisher after the flurry completes
        if (beatdownHits >= maxHits && beatdownLastHitAnimationFinished(entity, data)) {
            setState(data, ComboState.BEATDOWN_FINISHER);
            data.putInt(KEY_TIMER, 0);
        }
    }

    private static void tickBeatdownFinisher(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int timer = data.getInt(KEY_TIMER) + 1;
        data.putInt(KEY_TIMER, timer);

        LivingEntity target = resolveTarget(world, data);
        if (target == null || !target.isAlive()) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }
        if (!canMartialContactTarget(entity, target)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecovery(data);
            return;
        }

        if (!ensureGrabHandUsable(entity, data)) {
            sendNoGrabArmHint(entity, data);
            releaseGrabbedTarget(world, entity, data);
            dropCombo(world, entity, data);
            return;
        }

        if (!entity.level().isClientSide()) {
            long tick = entity.level().getGameTime();
            if (BeatdownClashSystem.resolveIfReady(entity, target, tick).isPresent()) {
                syncMartialIfNeeded(entity, true);
                return;
            }
            if (BeatdownClashSystem.isDamagePaused(entity, target, tick)) {
                syncMartialIfNeeded(entity, true);
                return;
            }
        }

        positionLockedTarget(entity, target, 1.45);
        applyTargetLock(world, entity, target, 8, true);
        applyAttackerBeatdownLock(entity, beatdownLockTicks(entity), false);
        if (timer == 1) {
            int finisherIndex = data.getInt(KEY_BEATDOWN_HITS) + 1;
            playBeatdownBodyAnimation(world, entity, finisherIndex, true);
            playBeatdownVictimAnimation(world, entity, target, finisherIndex, true);
        }
        if (timer == 1 || timer % 2 == 0) {
            spawnBeatdownFinisherChargeFx(world, entity, target, timer);
        }

        // Slowdown during wind-up
        if (!entity.level().isClientSide()) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 3, false, false));
        }

        int finisherTicks = beatdownFinisherWindupTicks(entity, data);
        if (timer >= finisherTicks) {
            executeBeatdownFinisher(world, entity, target, data);
            releaseGrabbedTarget(world, entity, data);
            applyCooldownTrim(entity);
            enterRecoveryPreservingHits(data);
        }
    }

    private static void tickRecovery(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        int timer = data.getInt(KEY_RECOVERY_TIMER) + 1;
        data.putInt(KEY_RECOVERY_TIMER, timer);
        if (timer == 10) {
            stopNamedEntityAnimation(world, entity);
        }

        if (timer >= MartialSkills.recoveryTicks(entity)) {
            boolean preserveHits = data.getBoolean(KEY_RECOVERY_PRESERVE_HITS);
            int preservedHits = Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_HIT_COUNT)));
            int preservedCombo = Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_COMBO_COUNT)));
            if (preserveHits && preservedHits > 0) {
                setState(data, ComboState.LIGHT_CHAIN);
                data.putInt(KEY_HIT_COUNT, preservedHits);
                data.putInt(KEY_COMBO_COUNT, preservedCombo);
            } else {
                // Terminal finishers still end the chain and clear Combo_Counter.
                setState(data, ComboState.IDLE);
                data.putInt(KEY_HIT_COUNT, 0);
                data.putInt(KEY_COMBO_COUNT, 0);
            }
            data.putInt(KEY_DECAY_TIMER, 0);
            data.remove(KEY_LAST_PHYSICAL_SKILL_ID);
            data.putInt(KEY_RECOVERY_TIMER, 0);
            data.remove(KEY_RECOVERY_PRESERVE_HITS);
            syncMartialIfNeeded(entity, true);
        }
    }


    // ATTACK EXECUTION damage, VFX, SFX


    /**
     * Triggers an automatic counter for {@code defender} after a successful parry of a physical
     * melee attack. The defender turns to face the attacker, enters the same visible {@code BEATDOWN}
     * state used by grab beatdowns, and drives a short locked counter chain through the beatdown
     * animation/VFX/SFX pipeline. The chain has no finisher and no end knockback.
     *
     * <p>The caller (GuardSystem) is responsible for only invoking this on physical melee attacks; this
     * method still guards against null/dead entities and clamps {@code counterHits} to the supported
     * 1..5 range so it stays robust if called directly.</p>
     *
     * @param world        the level the entities live in (server side)
     * @param defender     the entity performing the counter
     * @param attacker     the entity that was parried, which the counter aims at
     * @param counterHits  number of light hits to schedule, from {@link MartialSkills#autoCounterHits}
     */
    public static boolean triggerAutoCounter(LevelAccessor world, LivingEntity defender,
                                             LivingEntity attacker, int counterHits) {
        if (world == null || world.isClientSide()) return false;
        if (defender == null || attacker == null) return false;
        if (!defender.isAlive() || !attacker.isAlive() || defender == attacker) return false;
        if (!AddonGameRules.addonEnabled(world)) return false;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return false;
        if (!AddonGameRules.enabled(world, AddonGameRules.MARTIAL_AUTO_COUNTER_ENABLED)) return false;
        if (!MartialSkills.parryUnlocked(defender)) return false;
        if (!canMartialContactTarget(defender, attacker)) return false;

        // Range gate ("in range"): only counter a physical attacker still within melee reach. A perfect dodge
        // that carried the defender away from the attacker (or a now-distant attacker) won't auto-counter,
        // so the counter combo can actually land its hits. Matches the GRAB_RANGE melee envelope used by the
        // rest of the close-combat system.
        double counterReach = Math.max(GRAB_RANGE + 1.75,
                defender.getBbWidth() + attacker.getBbWidth() + 3.5);
        if (defender.distanceTo(attacker) > counterReach) return false;

        // Clamp to the supported Auto_Counter range (1..5) so a stray caller value stays safe.
        int hits = Math.max(1, Math.min(MartialSkills.AUTO_COUNTER_MAX_HITS, counterHits));

        CompoundTag data = defender.getPersistentData();
        ComboState state = getState(data);
        // Do not hijack an in-progress grab/beatdown sequence; the counter only runs from neutral states.
        if (state != ComboState.IDLE && state != ComboState.LIGHT_CHAIN && state != ComboState.RECOVERY) {
            return false;
        }

        // Turn the defender to face the attacker so the counter swings the right way.
        faceEntity(defender, attacker);
        positionLockedTarget(defender, attacker, 1.2);
        int interval = beatdownHitInterval(defender, false);
        applyTargetLock(world, defender, attacker, Math.max(8, hits * interval + 6), true);
        applyAttackerBeatdownLock(defender, Math.max(8, hits * interval + 6), true);

        setState(data, ComboState.COUNTER_BEATDOWN);
        clampComboHits(data);
        data.putInt(KEY_DECAY_TIMER, 0);
        data.putInt(KEY_TIMER, 0);
        data.putInt(KEY_BEATDOWN_HITS, 0);
        data.putInt(KEY_BEATDOWN_HIT_COUNT, 0);
        data.putInt(KEY_BEATDOWN_MAX, hits);
        data.putBoolean(KEY_BEATDOWN_LONG, false);
        data.putBoolean(KEY_BEATDOWN_SUKUNA, false);
        resetBeatdownClusterState(data);
        data.putBoolean(KEY_AUTO_COUNTER_ACTIVE, true);
        data.putInt(KEY_AUTO_COUNTER_LEFT, hits);
        data.putInt(KEY_AUTO_COUNTER_TIMER, 0);
        data.putString(KEY_TARGET_UUID, attacker.getStringUUID());

        spawnCounterStartFx(world, defender, attacker);

        // Land the first counter hit immediately for responsive feedback.
        executeAutoCounterHit(world, defender, attacker, data);
        syncMartialIfNeeded(defender, true);
        return true;
    }

    /** Paces the remaining queued Auto_Counter hits through the beatdown-style counter pipeline. */
    private static void tickCounterBeatdown(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        if (!data.getBoolean(KEY_AUTO_COUNTER_ACTIVE)) {
            releaseGrabbedTarget(world, entity, data);
            enterRecoveryPreservingHits(data);
            return;
        }
        tickAutoCounter(world, entity, data);
    }

    /** Paces the remaining queued Auto_Counter hits through the beatdown-style counter pipeline. */
    private static void tickAutoCounter(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        data.putInt(KEY_DECAY_TIMER, 0);

        LivingEntity target = resolveTarget(world, data);
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            releaseGrabbedTarget(world, entity, data);
            enterRecoveryPreservingHits(data);
            return;
        }
        if (target == null || !target.isAlive()) {
            clearAutoCounterState(data);
            releaseGrabbedTarget(world, entity, data);
            enterRecoveryPreservingHits(data);
            return;
        }
        if (!canMartialContactTarget(entity, target)) {
            clearAutoCounterState(data);
            releaseGrabbedTarget(world, entity, data);
            enterRecoveryPreservingHits(data);
            return;
        }

        faceEntity(entity, target);
        positionLockedTarget(entity, target, 1.2);
        int interval = beatdownHitInterval(entity, false);
        applyTargetLock(world, entity, target, Math.max(6, interval + 4), true);
        applyAttackerBeatdownLock(entity, Math.max(6, interval + 4), false);
        entity.setDeltaMovement(Vec3.ZERO);
        target.setDeltaMovement(Vec3.ZERO);
        if (!entity.level().isClientSide()) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 9, false, false));
        }

        int timer = data.getInt(KEY_AUTO_COUNTER_TIMER) + 1;
        data.putInt(KEY_AUTO_COUNTER_TIMER, timer);
        if (data.getInt(KEY_AUTO_COUNTER_LEFT) <= 0) {
            if (timer >= 6) {
                clearAutoCounterState(data);
                releaseGrabbedTarget(world, entity, data);
                enterRecoveryPreservingHits(data);
            }
            return;
        }
        if (timer % interval != 0) return;

        executeAutoCounterHit(world, entity, target, data);
    }

    /** Executes one Auto_Counter hit with beatdown-style animation, lock, VFX, SFX, and reduced damage. */
    private static void executeAutoCounterHit(LevelAccessor world, LivingEntity defender,
                                              LivingEntity attacker, CompoundTag data) {
        if (!canMartialContactTarget(defender, attacker)) {
            clearAutoCounterState(data);
            releaseGrabbedTarget(world, defender, data);
            enterRecoveryPreservingHits(data);
            syncMartialIfNeeded(defender, true);
            return;
        }
        int hitIndex = Math.max(0, data.getInt(KEY_BEATDOWN_HITS));
        addComboHits(data, COMBO_NORMAL_HIT_INCREMENT);
        data.putInt(KEY_DECAY_TIMER, 0);

        faceEntity(defender, attacker);
        positionLockedTarget(defender, attacker, 1.2);
        int interval = beatdownHitInterval(defender, false);
        applyTargetLock(world, defender, attacker, Math.max(8, interval + 4), true);
        applyAttackerBeatdownLock(defender, Math.max(8, interval + 4), false);
        defender.setDeltaMovement(Vec3.ZERO);
        attacker.setDeltaMovement(Vec3.ZERO);
        resetHurtCooldown(defender);
        resetHurtCooldown(attacker);

        boolean played = playBeatdownBodyAnimation(world, defender, hitIndex, false);
        playBeatdownVictimAnimation(world, defender, attacker, hitIndex, false);
        if (played) {
            scheduleNamedEntityAnimationStop(defender,
                    AnimationTiming.stopDelayTicks(data.getString(KEY_LAST_ANIM_ID), interval + 3));
        }
        scheduleNamedEntityAnimationStop(attacker,
                AnimationTiming.stopDelayTicks(data.getString(KEY_LAST_VICTIM_ANIM_ID), interval + 3));

        double damage = 0.5D * beatdownSwingDamage(defender, MartialSkills.beatdownPunchDamageRatio(defender), hitIndex);
        defender.getPersistentData().putDouble("Damage", damage);
        defender.getPersistentData().putDouble("knockback", 0.0D);
        defender.getPersistentData().putBoolean("attack", true);
        DamageFixProcedure.execute(defender);
        double finalDamage = defender.getPersistentData().getDouble("Damage");
        boolean damaged = hurtAsInternal(defender, attacker, (float) finalDamage);
        applyBeatdownVictimReaction(defender, attacker, hitIndex, false);
        spawnCounterHitFx(world, defender, attacker, hitIndex);
        if (damaged) {
            playSound(world, attacker, "entity.player.attack.strong", 0.58f, 0.9f + (hitIndex % 3) * 0.08f);
        }

        CombatTrainingHandler.grantXp(defender, XpBalance.Action.LIGHT_HIT, attacker.getStringUUID());
        restoreFlowControlCursedEnergy(defender, 1.0);
        int left = Math.max(0, data.getInt(KEY_AUTO_COUNTER_LEFT) - 1);
        data.putInt(KEY_AUTO_COUNTER_LEFT, left);
        data.putInt(KEY_AUTO_COUNTER_TIMER, 0);
        recordBeatdownHitCount(data, hitIndex + 1);
        syncMartialIfNeeded(defender, true);
    }

    /** Yaws/pitches {@code self} to look at {@code target}, syncing body and head rotation. */
    private static void faceEntity(LivingEntity self, LivingEntity target) {
        double dx = target.getX() - self.getX();
        double dz = target.getZ() - self.getZ();
        double dy = (target.getY() + target.getEyeHeight()) - (self.getY() + self.getEyeHeight());
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));
        self.setYRot(yaw);
        self.setYBodyRot(yaw);
        self.setYHeadRot(yaw);
        self.setXRot(pitch);
        self.yRotO = yaw;
        self.xRotO = pitch;
    }

    /**
     * Pure, Minecraft-free per-swing damage for a light-chain hit. Combo damage scaling has been dropped
     * entirely (BUG 2 fix): every light hit deals the same flat {@link ComboConstants#LIGHT_HIT_BASE_DAMAGE}
     * regardless of {@code hitCount}, so there is no per-hit growth and no clamp to apply. The only amplifier
     * on the physical path is the OG {@link DamageFixProcedure} (Strength/Zone scaling), applied downstream.
     * This is the single source of truth for the base swing damage: {@link #advanceLightChain} calls it
     * directly so the production path and any test of this formula can never drift apart.
     *
     * @param hitCount current combo hit count (retained for API compatibility; no longer affects damage)
     * @return flat base damage for this light-chain swing, before the OG DamageFixProcedure scaling
     */
    public static double lightChainSwingDamage(int hitCount) {
        return LIGHT_HIT_BASE_DAMAGE;
    }

    /**
     * Pure, Minecraft-free per-swing damage for a beatdown hit. Combo damage scaling has been dropped
     * entirely (BUG 2 fix): every beatdown hit deals the same flat
     * {@code BEATDOWN_HIT_DAMAGE * punchRatio} regardless of {@code hitIndex}, so there is no per-hit growth
     * and no clamp to apply. The only amplifier on the physical path is the OG {@link DamageFixProcedure}
     * (Strength/Zone scaling), applied downstream. This is the single source of truth for the base swing
     * damage: {@link #executeBeatdownHit} calls it directly so the production path and any test of this
     * formula can never drift apart.
     *
     * @param punchRatio the Beatdown per-hit damage ratio (see {@link MartialSkills#beatdownPunchDamageRatio})
     * @param hitIndex   0-based index of this hit within the beatdown flurry (retained for API
     *                   compatibility; no longer affects damage)
     * @return flat base damage for this beatdown swing, before the OG DamageFixProcedure scaling
     */
    public static double beatdownSwingDamage(double punchRatio, int hitIndex) {
        return BEATDOWN_HIT_DAMAGE * punchRatio;
    }

    private static double beatdownSwingDamage(Entity entity, double punchRatio, int hitIndex) {
        return beatdownSwingDamage(punchRatio, hitIndex)
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_BEATDOWN_PUNCH_DAMAGE_PERCENT, 100);
    }

    private static double heavyFinisherDamage(Entity entity) {
        return HEAVY_FINISHER_DAMAGE
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_HEAVY_FINISHER_DAMAGE_PERCENT, 100);
    }

    private static double beatdownFinisherDamage(Entity entity) {
        return BEATDOWN_FINISHER_DAMAGE
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_BEATDOWN_FINISHER_DAMAGE_PERCENT, 100);
    }

    private static double beatdownFinisherKnockback(Entity entity) {
        return BEATDOWN_FINISHER_KB
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_BEATDOWN_FINISHER_KNOCKBACK_PERCENT, 100);
    }

    private static double grabKnockbackPunchDamage(Entity entity) {
        return BEATDOWN_FINISHER_DAMAGE * GRAB_KNOCKBACK_DAMAGE_MULTIPLIER
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_GRAB_KNOCKBACK_PUNCH_DAMAGE_PERCENT, 100);
    }

    private static double grabKnockbackPunchKnockback(Entity entity) {
        return GRAB_KNOCKBACK_PUNCH_KB
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_GRAB_KNOCKBACK_PUNCH_KNOCKBACK_PERCENT, 100);
    }

    private static double beatdownBlackFlashDamageMultiplier(Entity entity) {
        return BEATDOWN_BLACK_FLASH_DAMAGE_MULTIPLIER
                * AddonGameRules.percent(entity, AddonGameRules.MARTIAL_BEATDOWN_BLACK_FLASH_DAMAGE_PERCENT, 100);
    }

    private static double beatdownBlackFlashNormalHitChanceScale(Entity entity) {
        return AddonGameRules.clampedInt(entity, AddonGameRules.MARTIAL_BEATDOWN_BLACK_FLASH_NORMAL_HIT_CHANCE_PERCENT,
                30, 0, 100) / 100.0D;
    }

    private static int beatdownHitInterval(Entity entity, boolean sukuna) {
        int configured = sukuna ? AddonGameRules.martialSukunaBeatdownHitIntervalTicks(entity)
                : AddonGameRules.martialBeatdownHitIntervalTicks(entity);
        List<String> swordPool = !sukuna && entity instanceof LivingEntity living ? swordBeatdownPool(living) : List.of();
        int animationFloor = sukuna
                ? maxAnimationDurationTicks(BeatdownAnimations.SUKUNA_POOL, SUKUNA_BEATDOWN_HIT_INTERVAL_TICKS)
                : maxAnimationDurationTicks(swordPool.isEmpty() ? BeatdownAnimations.NORMAL_POOL : swordPool,
                        STAGGER_HIT_INTERVAL);
        return Math.max(configured, animationFloor);
    }

    private static int maxAnimationDurationTicks(Iterable<String> animations, int fallbackTicks) {
        int max = Math.max(1, fallbackTicks);
        if (animations == null) {
            return max;
        }
        for (String animation : animations) {
            max = Math.max(max, AnimationTiming.durationTicks(animation, fallbackTicks));
        }
        return max;
    }

    private static int beatdownLockTicks(Entity entity) {
        return AddonGameRules.martialBeatdownLockTicks(entity);
    }

    private static int beatdownFinisherWindupTicks(Entity entity, CompoundTag data) {
        boolean longFinisher = data != null && data.getBoolean(KEY_BEATDOWN_LONG);
        String animationName = data != null ? data.getString(KEY_LAST_ANIM_ID) : "";
        if (animationName.isEmpty() || !isBeatdownFinisherAnimation(animationName)) {
            animationName = longFinisher ? ANIM_BEATDOWN_JUMPKICK_R : ANIM_BEATDOWN_HEAVY_R;
        }
        int fallbackTick = longFinisher
                ? AddonGameRules.martialBeatdownLongFinisherTicks(entity)
                : AddonGameRules.martialBeatdownFinisherTicks(entity);
        return Math.max(AnimationTiming.impactTick(animationName, fallbackTick),
                AnimationTiming.durationTicks(animationName, fallbackTick));
    }

    private static int grabThrowImpactTicks(LivingEntity entity, CompoundTag data) {
        return AnimationTiming.impactTick(grabThrowAnimation(entity, data), GRAB_THROW_IMPACT_TICKS);
    }

    private static int grabAttackerHoldPoseDelayTicks(LivingEntity entity, CompoundTag data) {
        return AnimationTiming.durationTicks(grabStartAnimation(entity, data), GRAB_ATTACKER_HOLD_POSE_DELAY_TICKS);
    }

    private static int grabVictimHoldPoseDelayTicks() {
        return AnimationTiming.durationTicks(ANIM_VICTIM_GRAB_1, GRAB_VICTIM_HOLD_POSE_DELAY_TICKS);
    }

    private static int addComboHits(CompoundTag data, int amount) {
        if (data == null) return 0;
        int current = Math.max(0, data.getInt(KEY_HIT_COUNT));
        int next = Math.min(COMBO_HIT_MAX, current + Math.max(0, amount));
        int comboPool = Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_COMBO_COUNT)) + Math.max(0, amount));
        data.putInt(KEY_HIT_COUNT, next);
        data.putInt(KEY_COMBO_COUNT, comboPool);
        data.putInt(KEY_DECAY_TIMER, 0);
        return next;
    }

    private static int clampComboHits(CompoundTag data) {
        if (data == null) return 0;
        int clamped = Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_HIT_COUNT)));
        data.putInt(KEY_HIT_COUNT, clamped);
        data.putInt(KEY_COMBO_COUNT, Math.min(COMBO_HIT_MAX, Math.max(0, data.getInt(KEY_COMBO_COUNT))));
        return clamped;
    }

    private static void advanceLightChain(LevelAccessor world, LivingEntity entity, CompoundTag data,
                                          LivingEntity comboTarget, double x, double y, double z) {
        advanceLightChain(world, entity, data, comboTarget, x, y, z, COMBO_NORMAL_HIT_INCREMENT);
    }

    private static void advanceLightChain(LevelAccessor world, LivingEntity entity, CompoundTag data,
                                          LivingEntity comboTarget, double x, double y, double z,
                                          int comboIncrement) {
        int hitCount = addComboHits(data, Math.max(COMBO_NORMAL_HIT_INCREMENT, comboIncrement));

        if (getState(data) == ComboState.IDLE) {
            setState(data, ComboState.LIGHT_CHAIN);
        }

        // The base physical punch already dealt damage and spawned its strike VFX before this
        // callback. This method only advances martial state for that confirmed hit; creating another
        // RangeAttack here would turn every normal hit into a visible/damaging extra punch.
        String animId = getChainAnimId(hitCount);
        String bodyAnimId = npcLightChainBodyAnimation(entity, hitCount);
        data.putString(KEY_LAST_ANIM_ID, bodyAnimId.isEmpty() ? animId : bodyAnimId);
        if (!bodyAnimId.isEmpty() && playNamedEntityAnimation(world, entity, bodyAnimId, true)) {
            scheduleNamedEntityAnimationStop(entity, AnimationTiming.stopDelayTicks(bodyAnimId, 10));
        }

        // XP
        CombatTrainingHandler.grantXp(entity, XpBalance.Action.LIGHT_HIT,
                comboTarget != null ? comboTarget.getStringUUID() : null);
        restoreFlowControlCursedEnergy(entity, 1.0);

        // Update best chain record
        int best = data.getInt(KEY_COMBO_BEST);
        if (hitCount > best) {
            data.putInt(KEY_COMBO_BEST, hitCount);
        }

        // Auto-finisher at max chain
        if (hitCount >= LIGHT_CHAIN_MAX) {
            setState(data, ComboState.HEAVY_FINISHER);
            data.putInt(KEY_TIMER, 0);
            playSound(world, entity, SOUND_HEAVY_WINDUP, 0.8f, 0.8f);
        }

        // The original physical attack already played the swing animation. Replaying it here
        // makes a confirmed hit look like an extra hand strike, so only sync martial state.
        syncMartialIfNeeded(entity, true);
    }

    private static String npcLightChainBodyAnimation(LivingEntity entity, int hitCount) {
        if (entity == null || entity instanceof Player || !hasSetAnimationMethod(entity)) {
            return "";
        }
        return switch (Math.floorMod(hitCount - 1, 6)) {
            case 0 -> ANIM_PUNCH_RIGHT;
            case 1 -> ANIM_PUNCH_LEFT;
            case 2 -> ANIM_BEATDOWN_CROSS_R;
            case 3 -> ANIM_BEATDOWN_CROSS_L;
            case 4 -> ANIM_BEATDOWN_HOOK_R;
            default -> ANIM_BEATDOWN_HOOK_L;
        };
    }

    private static int comboIncrementForPhysicalSkill(LevelAccessor world, CompoundTag data, String physicalSkillId) {
        if (data == null || physicalSkillId == null || physicalSkillId.isEmpty()) {
            return COMBO_NORMAL_HIT_INCREMENT;
        }
        String previousSkillId = data.getString(KEY_LAST_PHYSICAL_SKILL_ID);
        if (previousSkillId.isEmpty() || previousSkillId.equals(physicalSkillId)) {
            return COMBO_NORMAL_HIT_INCREMENT;
        }
        return Math.max(COMBO_NORMAL_HIT_INCREMENT, AddonGameRules.positiveInt(world,
                AddonGameRules.MARTIAL_CROSS_SKILL_COMBO_BONUS, CROSS_SKILL_COMBO_BONUS));
    }

    private static void rememberPhysicalSkill(CompoundTag data, String physicalSkillId) {
        if (data == null || physicalSkillId == null || physicalSkillId.isEmpty()) return;
        data.putString(KEY_LAST_PHYSICAL_SKILL_ID, physicalSkillId);
    }

    private static String currentPhysicalSkillId(LivingEntity entity) {
        if (entity == null) return "";
        CompoundTag data = entity.getPersistentData();
        long selectedMove = Math.round(data.getDouble("select"));
        long selectedSkill = Math.round(data.getDouble("skill"));
        if (entity instanceof Player player) {
            JujutsucraftModVariables.PlayerVariables vars = player.getCapability(
                    JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            if (vars != null) {
                selectedMove = Math.round(vars.PlayerSelectCurseTechnique);
                selectedSkill = Math.round(vars.PlayerCurseTechnique);
            }
        }
        return selectedSkill + ":" + selectedMove + ":" + describeRangeShape(entity);
    }

    public static int applyBlackFlashComboMultiplier(LevelAccessor world, Entity attacker) {
        if (world == null || attacker == null || world.isClientSide()) return 0;
        CompoundTag data = attacker.getPersistentData();
        int currentCombo = Math.max(0, data.getInt(KEY_HIT_COUNT));
        int multiplierPercent = AddonGameRules.nonNegativeInt(world,
                AddonGameRules.MARTIAL_BLACK_FLASH_COMBO_MULTIPLIER_PERCENT,
                BLACK_FLASH_COMBO_MULTIPLIER_PERCENT);
        int multipliedCombo = Math.min(COMBO_HIT_MAX,
                Math.max(0, (int)Math.round(currentCombo * (multiplierPercent / 100.0D))));
        data.putInt(KEY_HIT_COUNT, multipliedCombo);
        data.putInt(KEY_COMBO_COUNT, Math.min(COMBO_HIT_MAX,
                Math.max(0, (int)Math.round(data.getInt(KEY_COMBO_COUNT) * (multiplierPercent / 100.0D)))));
        return multipliedCombo;
    }

    private static void executeHeavyFinisher(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        double damage = heavyFinisherDamage(entity);
        // Set the flat base "Damage"/"knockback"/"attack" markers only; do NOT call DamageFixProcedure
        // here. The Strength/Zone multiplier is applied exactly ONCE downstream, inside
        // RangeAttackProcedure.execute (invoked by executeRangeAttack below). Calling DamageFix here as
        // well would square the multiplier (BUG fix: double damage scaling), matching base-mod parity.
        entity.getPersistentData().putDouble("Damage", damage);
        entity.getPersistentData().putDouble("knockback", HEAVY_FINISHER_KNOCKBACK);
        entity.getPersistentData().putBoolean("attack", true);

        double range = getEntityRange(entity);
        double yaw = Math.toRadians(entity.getYRot() + 90.0f);
        double pitch = Math.toRadians(entity.getXRot());
        double dis = 2.5 * range;
        double xPos = entity.getX() + Math.cos(yaw) * Math.cos(pitch) * dis;
        double yPos = entity.getY() + entity.getBbHeight() * 0.75;
        double zPos = entity.getZ() + Math.sin(yaw) * Math.cos(pitch) * dis;

        spawnStrikeVfx(world, entity, ANIM_UPPERCUT);
        executeRangeAttack(world, entity, xPos, yPos, zPos, range * 1.5);

        playSound(world, entity, SOUND_HEAVY_IMPACT, 1.0f, 0.7f);
        LivingEntity finisherTarget = resolveTarget(world, data);
        String finisherTargetId = finisherTarget != null ? finisherTarget.getStringUUID() : null;
        CombatTrainingHandler.grantXp(entity, XpBalance.Action.HEAVY_FINISHER, finisherTargetId);
        CombatTrainingHandler.grantXp(entity, XpBalance.Action.FULL_CHAIN_BONUS, finisherTargetId);
        restoreFlowControlCursedEnergy(entity, 3.0);
        applyCooldownTrim(entity);
        syncMartialIfNeeded(entity, true);
    }

    private static boolean executeBeatdownHit(LevelAccessor world, LivingEntity attacker,
                                            LivingEntity target, CompoundTag data, int hitIndex) {
        if (!canMartialContactTarget(attacker, target)) {
            return false;
        }
        long clashTick = attacker.level().getGameTime();
        if (BeatdownClashSystem.resolveIfReady(attacker, target, clashTick).isPresent()) {
            return false;
        }
        if (BeatdownClashSystem.isDamagePaused(attacker, target, clashTick)) {
            // Clash is ACTIVE: do NOT re-apply the beatdown target-lock here. applyTargetLock re-stuns the
            // victim and forces the passive locked pose every beatdown tick - and now that grab/beatdown
            // applies STUN to victims, that kept an NPC clash participant stuck in the stunned/victim
            // animation instead of trading blows. The clash drives its own positional freeze via
            // lockClashParticipants and its own offensive exchange animation via tickNpcMash, so just pause
            // this beatdown hit and let the clash own the participants.
            return false;
        }
        // Let clash-capable NPCs contest again, but not on the opening beatdown frames. Starting the clash
        // at hit 0 made some NPC beatdowns look like an immediate knockback instead of a beatdown chain.
        if (!data.getBoolean(KEY_AUTO_COUNTER_ACTIVE)
                && data.getBoolean(KEY_BEATDOWN_LONG)
                && hitIndex >= 4
                && BeatdownClashSystem.maybeStartNpcVictimClash(attacker, target, clashTick)) {
            return false;
        }
        applyTargetLock(world, attacker, target, 8, true);
        if (!playBeatdownBodyAnimation(world, attacker, hitIndex, false)) {
            return false;
        }
        playBeatdownVictimAnimation(world, attacker, target, hitIndex, false);

        // Combo damage scaling has been dropped entirely (BUG 2 fix): each beatdown hit deals a flat base
        // (BEATDOWN_HIT_DAMAGE * punchRatio) with no per-hit growth and no clamp. The OG DamageFixProcedure
        // below is the single amplifier on this physical hit.
        double damage = beatdownSwingDamage(attacker, MartialSkills.beatdownPunchDamageRatio(attacker), hitIndex);
        attacker.getPersistentData().putDouble("Damage", damage);
        attacker.getPersistentData().putDouble("knockback", 0.01); // minimal KB during beatdown
        attacker.getPersistentData().putBoolean("attack", true);
        DamageFixProcedure.execute(attacker);

        // Single amplifier path (BUG 2 fix, Req 2.3): DamageFixProcedure already applied the OG
        // Strength/Zone scaling, so the addon damageDealtMultiplier is intentionally NOT multiplied in
        // again here - the two layers must never stack for one physical hit.
        double finalDamage = attacker.getPersistentData().getDouble("Damage");
        boolean blackFlash = rollBeatdownBlackFlash(world, attacker, target, false);
        if (blackFlash) {
            finalDamage *= beatdownBlackFlashDamageMultiplier(attacker);
        }
        boolean damaged = hurtAsInternal(attacker, target, (float) finalDamage);
        applyBeatdownVictimReaction(attacker, target, hitIndex, false);
        spawnBeatdownHitFx(world, attacker, target, hitIndex);
        if (blackFlash && damaged) {
            applyBeatdownBlackFlashProc(world, attacker, target, false);
        }

        addComboHits(data, COMBO_NORMAL_HIT_INCREMENT);
        CombatTrainingHandler.grantXp(attacker, XpBalance.Action.BEATDOWN_HIT, target.getStringUUID());
        restoreFlowControlCursedEnergy(attacker, 1.0);
        syncMartialIfNeeded(attacker, true);
        return true;
    }


    private static void recordBeatdownHitCount(CompoundTag data, int nonFinisherHits) {
        int hits = Math.max(0, nonFinisherHits);
        data.putInt(KEY_BEATDOWN_HITS, hits);
        data.putInt(KEY_BEATDOWN_HIT_COUNT, hits);
    }

    /**
     * Clears all per-beatdown animation-cluster tracking using the canonical design keys
     * ({@code KEY_BEATDOWN_LAST_ANIM}, {@code KEY_SUKUNA_CLUSTER_ANIM},
     * {@code KEY_SUKUNA_CLUSTER_HITS_REMAINING}) plus the auxiliary pause / previous-cluster
     * markers. Called whenever a beatdown begins or ends so no stale frame is held across runs.
     */
    private static void resetBeatdownClusterState(CompoundTag data) {
        data.remove(KEY_BEATDOWN_LAST_ANIM);
        data.remove(KEY_SUKUNA_CLUSTER_ANIM);
        data.putInt(KEY_SUKUNA_CLUSTER_HITS_REMAINING, 0);
        data.putInt(KEY_SUKUNA_SLASH_PAUSE_TICKS, 0);
        data.remove(KEY_BEATDOWN_CLUSTER_ANIM);
        data.putInt(KEY_BEATDOWN_CLUSTER_LEFT, 0);
        data.remove(KEY_LAST_CLUSTER_ANIM);
        data.remove(KEY_SUKUNA_CLUSTER_HOLD_READY_TICK);
        data.remove(KEY_BEATDOWN_LAST_ANIM_END_TICK);
    }

    private static int nonFinisherBeatdownHitCount(CompoundTag data) {
        int canonical = data.getInt(KEY_BEATDOWN_HIT_COUNT);
        return canonical > 0 ? canonical : Math.max(0, data.getInt(KEY_BEATDOWN_HITS));
    }

    private static void executeBeatdownFinisher(LevelAccessor world, LivingEntity attacker,
                                                 LivingEntity target, CompoundTag data) {
        if (target == null || !target.isAlive()) return;
        if (!canMartialContactTarget(attacker, target)) return;

        long clashTick = attacker.level().getGameTime();
        if (BeatdownClashSystem.resolveIfReady(attacker, target, clashTick).isPresent()) {
            return;
        }
        if (BeatdownClashSystem.isDamagePaused(attacker, target, clashTick)) {
            applyTargetLock(world, attacker, target, 8, true);
            return;
        }

        applyTargetLock(world, attacker, target, 8, true);

        double damage = beatdownFinisherDamage(attacker);
        attacker.getPersistentData().putDouble("Damage", damage);
        attacker.getPersistentData().putDouble("knockback", beatdownFinisherKnockback(attacker));
        attacker.getPersistentData().putBoolean("attack", true);
        DamageFixProcedure.execute(attacker);

        double finalDamage = attacker.getPersistentData().getDouble("Damage");
        boolean blackFlash = rollBeatdownBlackFlash(world, attacker, target, true);
        if (blackFlash) {
            finalDamage *= beatdownBlackFlashDamageMultiplier(attacker);
        }
        boolean damaged = hurtAsInternal(attacker, target, (float) finalDamage);
        applyBeatdownVictimReaction(attacker, target, data.getInt(KEY_BEATDOWN_HITS) + 1, true);

        prepareForMartialLaunch(attacker, target);
        applyOriginalRangeKnockback(attacker, target);

        spawnBeatdownFinisherFx(world, attacker, target);
        if (blackFlash && damaged) {
            applyBeatdownBlackFlashProc(world, attacker, target, true);
        }

        CombatTrainingHandler.grantXp(attacker, XpBalance.Action.BEATDOWN_FINISHER, target.getStringUUID());
        CombatTrainingHandler.grantXp(attacker, XpBalance.Action.BEATDOWN_BONUS, target.getStringUUID());
        restoreFlowControlCursedEnergy(attacker, 4.0);
        syncMartialIfNeeded(attacker, true);

        // BUG 3 (Req 2.5, 2.6): the coolheavy finisher animation leaves the attacker mid-spin/flip. Only
        // that finisher needs re-orienting; heavy (chains < x16) does not spin and is left untouched
        // (preservation 3.5/3.6). Re-face the target so the attacker ends upright after the full spin.
        String finisherAnim = data.getString(KEY_LAST_ANIM_ID);
        if (finisherAnim.isEmpty() || !isBeatdownFinisherAnimation(finisherAnim)) {
            finisherAnim = beatdownAttackAnimation(attacker, data.getInt(KEY_BEATDOWN_HITS) + 1, true);
        }
        if (BeatdownAnimations.finisherResetsRotation(finisherAnim)) {
            faceEntity(attacker, target);
        }
    }


    //  HELPERS


    public static ComboState getState(CompoundTag data) {
        return ComboState.fromOrdinal(data.getInt(KEY_STATE));
    }

    private static void setState(CompoundTag data, ComboState state) {
        data.putInt(KEY_STATE, state.ordinal());
    }

    private static void enterRecovery(CompoundTag data) {
        enterRecovery(data, false);
    }

    private static void enterRecoveryPreservingHits(CompoundTag data) {
        enterRecovery(data, true);
    }

    private static void enterRecovery(CompoundTag data, boolean preserveHits) {
        setState(data, ComboState.RECOVERY);
        data.putInt(KEY_RECOVERY_TIMER, 0);
        if (preserveHits) {
            data.putBoolean(KEY_RECOVERY_PRESERVE_HITS, true);
        } else {
            data.remove(KEY_RECOVERY_PRESERVE_HITS);
        }
        data.remove(KEY_GRAB_HAND);
        data.remove(KEY_GRAB_START_HITS);
        data.remove(KEY_GRAB_VARIANT);
        data.remove(KEY_GRAB_CONFIRM_QUEUED);
        data.remove(KEY_NPC_AUTO_GRAB_ACTION);
        data.remove(KEY_NPC_AUTO_GRAB_DELAY);
        data.remove(KEY_NPC_THROW_ONLY_GRAB);
        clearGrabAttackerAnimationState(data);
        data.remove(KEY_BEATDOWN_LONG);
        data.remove(KEY_BEATDOWN_SUKUNA);
        clearAutoCounterState(data);
        resetBeatdownClusterState(data);
    }

    private static void dropCombo(LevelAccessor world, LivingEntity entity, CompoundTag data) {
        releaseGrabbedTarget(world, entity, data);
        playSound(world, entity, SOUND_COMBO_BREAK, 0.3f, 1.5f);
        stopNamedEntityAnimation(world, entity);
        setState(data, ComboState.IDLE);
        data.putInt(KEY_HIT_COUNT, 0);
        data.putInt(KEY_COMBO_COUNT, 0);
        data.remove(KEY_LAST_PHYSICAL_SKILL_ID);
        data.putInt(KEY_DECAY_TIMER, 0);
        data.putInt(KEY_TIMER, 0);
        data.putInt(KEY_BEATDOWN_HITS, 0);
        data.putInt(KEY_BEATDOWN_HIT_COUNT, 0);
        data.putInt(KEY_BEATDOWN_MAX, 0);
        data.remove(KEY_RECOVERY_PRESERVE_HITS);
        data.remove(KEY_GRAB_HAND);
        data.remove(KEY_GRAB_START_HITS);
        data.remove(KEY_GRAB_VARIANT);
        data.remove(KEY_GRAB_CONFIRM_QUEUED);
        data.remove(KEY_NPC_AUTO_GRAB_ACTION);
        data.remove(KEY_NPC_AUTO_GRAB_DELAY);
        data.remove(KEY_NPC_THROW_ONLY_GRAB);
        clearGrabAttackerAnimationState(data);
        data.remove(KEY_BEATDOWN_LONG);
        data.remove(KEY_BEATDOWN_SUKUNA);
        clearAutoCounterState(data);
        resetBeatdownClusterState(data);
    }

    private static void clearAutoCounterState(CompoundTag data) {
        data.putBoolean(KEY_AUTO_COUNTER_ACTIVE, false);
        data.putInt(KEY_AUTO_COUNTER_LEFT, 0);
        data.putInt(KEY_AUTO_COUNTER_TIMER, 0);
    }

    private static void releaseGrabbedTarget(LevelAccessor world, Entity attacker, CompoundTag data) {
        String targetUuid = data.getString(KEY_TARGET_UUID);
        if (targetUuid.isEmpty()) {
            clearGrabAttackerAnimationState(data);
            return;
        }

        if (world instanceof ServerLevel serverLevel) {
            try {
                Entity target = serverLevel.getEntity(UUID.fromString(targetUuid));
                if (target != null) {
                    CompoundTag targetData = target.getPersistentData();
                    if (attacker == null || targetData.getString(TARGET_GRABBED_BY).equals(attacker.getStringUUID())) {
                        if (target instanceof LivingEntity livingTarget) {
                            cancelDelayedEntityAnimations(livingTarget);
                            releaseMartialSuppression(livingTarget, attacker instanceof LivingEntity livingAttacker
                                    ? livingAttacker : null);
                            scheduleNamedEntityAnimationStop(livingTarget,
                                    AnimationTiming.stopDelayTicks(targetData.getString(KEY_LAST_VICTIM_ANIM_ID), 16));
                        }
                        targetData.putBoolean(TARGET_GRABBED, false);
                        targetData.putBoolean(TARGET_BEATDOWN_LOCKED, false);
                        targetData.remove(TARGET_GRABBED_BY);
                        targetData.remove(TARGET_GRAB_ANIMATION_PLAYED);
                        targetData.remove(KEY_LAST_VICTIM_ANIM_ID);
                        targetData.remove(TARGET_GRAB_HOLD_REFRESH_TICK);
                        targetData.remove(TARGET_GRAB_HOLD_REPLAY_TICK);
                        targetData.remove(TARGET_LOCK_UNTIL);
                        targetData.remove(KEY_BEATDOWN_ATTACKER_UUID);
                    }
                }
            } catch (Exception ignored) {}
        }
        data.remove(KEY_TARGET_UUID);
        data.remove(KEY_GRABBED_TARGET_UUID);
        data.remove(KEY_GRAB_HAND);
        data.remove(KEY_GRAB_START_HITS);
        data.remove(KEY_GRAB_VARIANT);
        data.remove(KEY_GRAB_CONFIRM_QUEUED);
        data.remove(KEY_NPC_AUTO_GRAB_ACTION);
        data.remove(KEY_NPC_AUTO_GRAB_DELAY);
        data.remove(KEY_NPC_THROW_ONLY_GRAB);
        clearGrabAttackerAnimationState(data);
    }

    private static LivingEntity resolveTarget(LevelAccessor world, CompoundTag data) {
        String uuid = data.getString(KEY_TARGET_UUID);
        if (uuid.isEmpty() || !(world instanceof ServerLevel serverLevel)) return null;
        try {
            Entity e = serverLevel.getEntity(UUID.fromString(uuid));
            return (e instanceof LivingEntity living && living.isAlive()) ? living : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static LivingEntity findGrabTarget(LevelAccessor world, LivingEntity attacker) {
        Vec3 eye = attacker.getEyePosition();
        Vec3 look = attacker.getLookAngle();
        Vec3 reach = eye.add(look.scale(GRAB_RANGE));
        AABB searchBox = new AABB(eye, reach).inflate(1.0);

        List<Entity> candidates = world.getEntitiesOfClass(Entity.class, searchBox,
                e -> e instanceof LivingEntity && e != attacker && e.isAlive());

        LivingEntity closest = null;
        double closestDist = Double.MAX_VALUE;
        for (Entity e : candidates) {
            if (!(e instanceof LivingEntity livingTarget)) {
                continue;
            }
            double dist = e.distanceTo(attacker);
            if (dist < closestDist && dist <= GRAB_RANGE
                    && canMartialContactTarget(attacker, livingTarget)) {
                closest = livingTarget;
                closestDist = dist;
            }
        }
        return closest;
    }

    private static boolean canMartialContactTarget(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null) return false;
        if (!attacker.isAlive() || !target.isAlive() || attacker == target) return false;
        if (!hasActiveInfinityDefense(target)) return true;
        return AntiInfinityProcedure.execute(attacker);
    }

    private static boolean hasActiveInfinityDefense(LivingEntity target) {
        if (target == null) return false;
        return target.hasEffect((MobEffect) JujutsucraftModMobEffects.INFINITY_EFFECT.get());
    }

    private static boolean ensureGrabHandUsable(LivingEntity entity, CompoundTag data) {
        InteractionHand stored = getStoredGrabHand(data);
        if (stored != null) return isHandUsable(entity, stored);

        InteractionHand resolved = resolveUsableGrabHand(entity);
        if (resolved == null) return false;
        data.putString(KEY_GRAB_HAND, handKey(resolved));
        return true;
    }

    private static InteractionHand resolveUsableGrabHand(LivingEntity entity) {
        if (entity == null) return null;
        Optional<LimbData> limbData = LimbCapabilityProvider.get(entity).resolve();
        if (limbData.isEmpty()) {
            return preferFreeGrabHand(entity, true, true);
        }
        LimbData limbs = limbData.get();
        boolean mainUsable = isArmUsableForHand(entity, InteractionHand.MAIN_HAND, limbs);
        boolean offUsable = isArmUsableForHand(entity, InteractionHand.OFF_HAND, limbs);
        InteractionHand preferred = preferFreeGrabHand(entity, mainUsable, offUsable);
        if (preferred != null) return preferred;
        return null;
    }

    private static boolean isHandUsable(LivingEntity entity, InteractionHand hand) {
        if (entity == null || hand == null) return false;
        Optional<LimbData> limbData = LimbCapabilityProvider.get(entity).resolve();
        if (limbData.isEmpty()) return true;
        LimbType limb = limbTypeForHand(entity, hand);
        return !limbData.get().isLimbMissing(limb);
    }

    private static InteractionHand preferFreeGrabHand(LivingEntity entity, boolean mainUsable, boolean offUsable) {
        if (!mainUsable && !offUsable) return null;
        boolean mainWeapon = mainUsable && isJjcWeaponInHand(entity, InteractionHand.MAIN_HAND);
        boolean offWeapon = offUsable && isJjcWeaponInHand(entity, InteractionHand.OFF_HAND);
        if (mainWeapon && !offWeapon && offUsable) return InteractionHand.OFF_HAND;
        if (mainUsable) return InteractionHand.MAIN_HAND;
        return InteractionHand.OFF_HAND;
    }

    private static boolean isArmUsableForHand(LivingEntity entity, InteractionHand hand, LimbData limbs) {
        return entity != null && hand != null && limbs != null && !limbs.isLimbMissing(limbTypeForHand(entity, hand));
    }

    private static LimbType limbTypeForHand(LivingEntity entity, InteractionHand hand) {
        HumanoidArm arm = armForHand(entity, hand);
        return arm == HumanoidArm.LEFT ? LimbType.LEFT_ARM : LimbType.RIGHT_ARM;
    }

    private static HumanoidArm armForHand(LivingEntity entity, InteractionHand hand) {
        HumanoidArm mainArm = entity != null ? entity.getMainArm() : HumanoidArm.RIGHT;
        return hand == InteractionHand.OFF_HAND ? mainArm.getOpposite() : mainArm;
    }

    private static boolean isJjcWeaponInHand(LivingEntity entity, InteractionHand hand) {
        if (entity == null || hand == null) return false;
        return isJjcWeaponStack(entity.getItemInHand(hand));
    }

    private static boolean isJjcWeaponStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && JJC_WEAPON_ITEM_IDS.contains(id.toString());
    }

    private static boolean hasJjcWeaponInArm(LivingEntity entity, HumanoidArm arm) {
        if (entity == null || arm == null) return false;
        return (isJjcWeaponInHand(entity, InteractionHand.MAIN_HAND)
                && armForHand(entity, InteractionHand.MAIN_HAND) == arm)
                || (isJjcWeaponInHand(entity, InteractionHand.OFF_HAND)
                && armForHand(entity, InteractionHand.OFF_HAND) == arm);
    }

    private static boolean hasAnyJjcWeapon(LivingEntity entity) {
        return isJjcWeaponInHand(entity, InteractionHand.MAIN_HAND)
                || isJjcWeaponInHand(entity, InteractionHand.OFF_HAND);
    }

    private static List<String> swordBeatdownPool(LivingEntity entity) {
        boolean rightWeapon = hasJjcWeaponInArm(entity, HumanoidArm.RIGHT);
        boolean leftWeapon = hasJjcWeaponInArm(entity, HumanoidArm.LEFT);
        if (rightWeapon && leftWeapon) return BeatdownAnimations.SWORD_BOTH_POOL;
        if (leftWeapon) return BeatdownAnimations.SWORD_LEFT_POOL;
        if (rightWeapon) return BeatdownAnimations.SWORD_RIGHT_POOL;
        return List.of();
    }

    static List<String> beatdownClashAnimationPool(LivingEntity entity) {
        List<String> swordPool = swordBeatdownPool(entity);
        return swordPool.isEmpty() ? BeatdownAnimations.NORMAL_POOL : swordPool;
    }

    private static String grabStartAnimation(LivingEntity attacker, CompoundTag data) {
        return grabSwordAnimation(attacker, data, ANIM_GRAB_1, ANIM_GRAB_SWORD_R, ANIM_GRAB_SWORD_L);
    }

    private static String grabHoldAnimation(LivingEntity attacker, CompoundTag data) {
        return grabSwordAnimation(attacker, data, ANIM_GRAB_HOLD, ANIM_GRAB_SWORD_R_HOLD, ANIM_GRAB_SWORD_L_HOLD);
    }

    private static String grabThrowAnimation(LivingEntity attacker, CompoundTag data) {
        return grabSwordAnimation(attacker, data, ANIM_THROW, ANIM_GRAB_SWORD_THROW_R, ANIM_GRAB_SWORD_THROW_L);
    }

    private static String grabSwordAnimation(LivingEntity attacker, CompoundTag data,
                                             String fallback, String rightGrabAnimation, String leftGrabAnimation) {
        if (!hasAnyJjcWeapon(attacker)) return fallback;
        InteractionHand grabHand = data != null ? getStoredGrabHand(data) : null;
        HumanoidArm grabArm = armForHand(attacker, grabHand != null ? grabHand : InteractionHand.MAIN_HAND);
        return grabArm == HumanoidArm.LEFT ? leftGrabAnimation : rightGrabAnimation;
    }

    private static boolean isGrabHoldAnimation(String animationName) {
        return ANIM_GRAB_HOLD.equals(animationName)
                || ANIM_GRAB_SWORD_R_HOLD.equals(animationName)
                || ANIM_GRAB_SWORD_L_HOLD.equals(animationName);
    }

    private static boolean isStaticHoldAnimation(String animationName) {
        return isGrabHoldAnimation(animationName)
                || ANIM_VICTIM_GRAB_1.equals(animationName)
                || ANIM_VICTIM_GRAB_1_HOLD.equals(animationName)
                || ANIM_BEATDOWN_COOLHEAVY_HOLD.equals(animationName)
                || ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD.equals(animationName)
                || isSukunaSlashHoldAnimation(animationName);
    }

    static boolean shouldSuppressStaticHoldReplayData(CompoundTag data, String animationName) {
        if (data == null || !isStaticHoldAnimation(animationName)) {
            return false;
        }
        if (ANIM_VICTIM_GRAB_1.equals(animationName)
                || ANIM_VICTIM_GRAB_1_HOLD.equals(animationName)
                || ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD.equals(animationName)) {
            return animationName.equals(data.getString(KEY_LAST_VICTIM_ANIM_ID))
                    && isOwnedMartialVictimLockData(data);
        }
        return animationName.equals(data.getString(KEY_LAST_ANIM_ID));
    }

    private static boolean shouldSuppressStaticHoldReplay(LivingEntity entity, String animationName) {
        return entity != null && shouldSuppressStaticHoldReplayData(entity.getPersistentData(), animationName);
    }

    private static InteractionHand getStoredGrabHand(CompoundTag data) {
        String hand = data.getString(KEY_GRAB_HAND);
        if (HAND_MAIN.equals(hand)) return InteractionHand.MAIN_HAND;
        if (HAND_OFF.equals(hand)) return InteractionHand.OFF_HAND;
        return null;
    }

    private static String handKey(InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? HAND_OFF : HAND_MAIN;
    }

    private static void positionLockedTarget(LivingEntity attacker, LivingEntity target, double distance) {
        if (attacker == null || target == null) return;
        if (isTargetNearDeath(target)) return;
        if (!canMartialContactTarget(attacker, target)) return;
        // Short-circuit the per-tick position lock once the victim has dodge-escaped this
        // beatdown chain (jjkbrp_dodge_escape_used set + beatdown flag cleared by clearBeatdownLock).
        CompoundTag targetData = target.getPersistentData();
        if (targetData.getBoolean(KEY_DODGE_ESCAPE_USED) && !targetData.getBoolean(TARGET_BEATDOWN_LOCKED)) {
            return;
        }
        Vec3 look = attacker.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0E-4) {
            double yaw = Math.toRadians(attacker.getYRot());
            flat = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        }
        Vec3 holdPos = attacker.position().add(flat.normalize().scale(distance));
        target.teleportTo(holdPos.x, attacker.getY(), holdPos.z);
        float targetYaw = attacker.getYRot() + 180.0f;
        target.setYRot(targetYaw);
        target.setYBodyRot(targetYaw);
        target.setYHeadRot(targetYaw);
        target.setXRot(0.0f);
        forceMartialLockedTargetPose(target);
    }

    private static void positionGrabVictim(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null) return;
        if (isTargetNearDeath(target)) return;
        if (!canMartialContactTarget(attacker, target)) return;
        CompoundTag targetData = target.getPersistentData();
        if (targetData.getBoolean(KEY_DODGE_ESCAPE_USED) && !targetData.getBoolean(TARGET_BEATDOWN_LOCKED)) {
            return;
        }
        double yaw = Math.toRadians(attacker.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        InteractionHand grabHand = getStoredGrabHand(attacker.getPersistentData());
        if (grabHand == null) {
            grabHand = InteractionHand.MAIN_HAND;
        }
        HumanoidArm arm = grabHand == InteractionHand.OFF_HAND
                ? attacker.getMainArm().getOpposite()
                : attacker.getMainArm();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
        Vec3 holdPos = attacker.position()
                .add(forward.scale(0.86))
                .add(right.scale(0.34 * side));
        target.teleportTo(holdPos.x, attacker.getY(), holdPos.z);
        syncGrabVictimMotion(attacker, target);
        float targetYaw = attacker.getYRot() + 180.0f;
        target.setYRot(targetYaw);
        target.setYBodyRot(targetYaw);
        target.setYHeadRot(targetYaw);
        target.setXRot(0.0f);
        forceMartialLockedTargetPose(target);
    }

    private static void positionThrowVictim(LivingEntity attacker, LivingEntity target, int timer, int impactTick) {
        if (attacker == null || target == null) return;
        if (isTargetNearDeath(target)) return;
        if (!canMartialContactTarget(attacker, target)) return;
        double yaw = Math.toRadians(attacker.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
        InteractionHand grabHand = getStoredGrabHand(attacker.getPersistentData());
        if (grabHand == null) {
            grabHand = InteractionHand.MAIN_HAND;
        }
        HumanoidArm arm = grabHand == InteractionHand.OFF_HAND
                ? attacker.getMainArm().getOpposite()
                : attacker.getMainArm();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        double t = Math.max(0.0D, Math.min(1.0D, (double)Math.max(0, timer) / (double)Math.max(1, impactTick)));
        double eased = t * t * (3.0D - 2.0D * t);
        Vec3 hold = attacker.position()
                .add(forward.scale(0.86D))
                .add(right.scale(0.34D * side));
        Vec3 release = attacker.position()
                .add(forward.scale(1.05D + 0.48D * eased))
                .add(right.scale((0.44D - 0.18D * eased) * side));
        Vec3 pos = hold.scale(1.0D - eased).add(release.scale(eased));
        double y = attacker.getY() + Math.sin(eased * Math.PI) * 0.12D;
        target.teleportTo(pos.x, y, pos.z);
        syncGrabVictimMotion(attacker, target);
        float targetYaw = attacker.getYRot() + 180.0f;
        target.setYRot(targetYaw);
        target.setYBodyRot(targetYaw);
        target.setYHeadRot(targetYaw);
        target.setXRot(0.0f);
        forceMartialLockedTargetPose(target);
    }

    private static void syncGrabVictimMotion(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null) return;
        Vec3 motion = attacker.getDeltaMovement();
        target.setDeltaMovement(motion.x, motion.y, motion.z);
        target.fallDistance = 0.0f;
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    private static void applyTargetLock(LevelAccessor world, LivingEntity attacker, LivingEntity target,
                                        int ticks, boolean beatdown) {
        if (world == null || attacker == null || target == null || world.isClientSide()) return;
        if (!canMartialContactTarget(attacker, target)) return;
        ComboState attackerState = getState(attacker.getPersistentData());
        if (beatdown || attackerState == ComboState.GRAB_HOLD || attackerState == ComboState.GRAB_THROW) {
            ToadCombatController.breakTrapForVictim(target);
        }
        int lockTicks = Math.max(4, ticks);
        CompoundTag targetData = target.getPersistentData();
        if (isTargetNearDeath(target)) {
            releaseGrabOnNearDeath(target);
            clearNearDeathCrowdControl(target);
            return;
        }
        // Reset the per-chain dodge-escape allowance when a fresh beatdown begins on this victim.
        if (beatdown && !targetData.getBoolean(TARGET_BEATDOWN_LOCKED)) {
            targetData.remove(KEY_DODGE_ESCAPE_USED);
            targetData.remove(ComboConstants.KEY_NPC_CLASH_TRIED);
        }
        targetData.putBoolean(TARGET_GRABBED, true);
        targetData.putString(TARGET_GRABBED_BY, attacker.getStringUUID());
        targetData.putLong(TARGET_LOCK_UNTIL, target.tickCount + lockTicks);
        targetData.putBoolean(TARGET_BEATDOWN_LOCKED, beatdown);
        targetData.putString(KEY_BEATDOWN_ATTACKER_UUID, attacker.getStringUUID());
        attacker.getPersistentData().putString(KEY_GRABBED_TARGET_UUID, target.getStringUUID());
        CompoundTag limbSnapshot = snapshotLimbState(target);
        forceMartialLockedTargetPose(target);
        suppressTargetActionsDuringMartialLock(target, lockTicks);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, lockTicks + 2,
                beatdown ? 9 : 7, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, lockTicks + 2,
                beatdown ? 2 : 1, false, false));
        // Stun the victim so it is visibly helpless during a grab / beatdown: the OG STUN blocks technique
        // and physical-move use and applies its cooldowns. Our custom double-tap dodge-escape does NOT check
        // STUN, so a player victim can still dodge-escape / parry into a clash - the intended counterplay.
        if (!isTargetNearDeath(target)) {
            target.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.STUN.get(),
                    lockTicks + 2, 0, false, false));
        }
        if (!beatdown && !targetData.getBoolean(TARGET_GRAB_ANIMATION_PLAYED)) {
            playVictimGrabHoldAnimation(world, target);
        }
        restoreLimbStateIfChanged(target, limbSnapshot);
        if (target instanceof Mob mob) {
            mob.setTarget(null);
            mob.setAggressive(false);
            mob.getNavigation().stop();
        }
    }

    private static void suppressTargetActionsDuringMartialLock(LivingEntity target, int lockTicks) {
        if (target == null || target.level().isClientSide()) return;
        target.removeEffect((MobEffect) JujutsucraftModMobEffects.GUARD.get());
        target.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME.get(),
                Math.max(2, lockTicks), 0, false, false));
        target.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get(),
                Math.max(2, lockTicks), 1, false, false));
        target.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_BACK_STEP.get(),
                Math.max(2, lockTicks), 9, false, false));
        target.getPersistentData().putDouble("skill", -1000.0D);
        target.getPersistentData().putBoolean("PRESS_Z", false);
    }

    private static void forceMartialLockedTargetPose(LivingEntity target) {
        if (target == null) return;
        target.setShiftKeyDown(false);
        target.setSprinting(false);
        target.setSwimming(false);
        target.setPose(Pose.STANDING);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0f;
        target.hurtMarked = true;
        if (!target.level().isClientSide() && !hasLimbDebuffState(target)
                && !target.getPersistentData().getBoolean(TARGET_GRABBED)
                && !target.getPersistentData().getBoolean(TARGET_BEATDOWN_LOCKED)) {
            target.removeEffect((MobEffect) JujutsucraftModMobEffects.STUN.get());
        }
    }

    private static CompoundTag snapshotLimbState(LivingEntity target) {
        return LimbCapabilityProvider.get(target)
                .map(LimbData::serializeNBT)
                .orElse(null);
    }

    private static void restoreLimbStateIfChanged(LivingEntity target, CompoundTag snapshot) {
        if (target == null || snapshot == null) return;
        LimbCapabilityProvider.get(target).ifPresent(limbs -> {
            if (!snapshot.equals(limbs.serializeNBT())) {
                limbs.deserializeNBT(snapshot);
            }
        });
    }

    private static boolean hasLimbDebuffState(LivingEntity target) {
        return target != null && LimbCapabilityProvider.get(target)
                .map(LimbData::hasSeveredLimbs)
                .orElse(false);
    }

    private static void applyBeatdownVictimReaction(LivingEntity attacker, LivingEntity target,
                                                    int hitIndex, boolean finisher) {
        if (attacker == null || target == null || target.level().isClientSide()) return;
        float sway = switch (Math.floorMod(hitIndex, 4)) {
            case 0 -> -18.0f;
            case 1 -> 18.0f;
            case 2 -> -26.0f;
            default -> 26.0f;
        };
        float baseYaw = attacker.getYRot() + 180.0f;
        target.setYRot(baseYaw + sway * 0.35f);
        target.setYBodyRot(baseYaw + sway * 0.25f);
        target.setYHeadRot(baseYaw + sway);
        target.setXRot(finisher ? -18.0f : (hitIndex % 2 == 0 ? -9.0f : 7.0f));
        target.hurtTime = Math.max(target.hurtTime, finisher ? 6 : 4);
        target.hurtDuration = Math.max(target.hurtDuration, finisher ? 6 : 4);

        Vec3 look = attacker.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() > 1.0E-4) {
            Vec3 side = new Vec3(-flat.z, 0.0, flat.x).normalize()
                    .scale((hitIndex % 2 == 0 ? -1.0 : 1.0) * (finisher ? 0.12 : 0.045));
            target.setDeltaMovement(side.x, finisher ? 0.08 : 0.025, side.z);
        }
        target.hurtMarked = true;
    }

    private static void applyOriginalRangeKnockback(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null || target.level().isClientSide()) return;
        CompoundTag attackData = attacker.getPersistentData();
        double knockback = attackData.getDouble("knockback");
        if (knockback <= 0.0) return;

        if (attackData.getDouble("KnockbackFix") != 0.0 && attackData.getBoolean("attack") && knockback >= 1.0) {
            double scale = Math.min(Math.max(attackData.getDouble("cnt6") * 0.2,
                    attackData.getDouble("cnt5") * 0.005), 1.0);
            knockback *= 1.0 + scale * attackData.getDouble("KnockbackFix");
        }

        double xKnockback = target.getX() - attacker.getX();
        double yKnockback = target.getY() - attacker.getY();
        double zKnockback = target.getZ() - attacker.getZ();
        if (target.onGround()) {
            yKnockback = Math.abs(yKnockback);
        }
        if (Math.abs(xKnockback) < 1.0E-4 && Math.abs(zKnockback) < 1.0E-4) {
            Vec3 look = attacker.getLookAngle();
            xKnockback = look.x;
            zKnockback = look.z;
            if (Math.abs(xKnockback) < 1.0E-4 && Math.abs(zKnockback) < 1.0E-4) {
                double yaw = Math.toRadians(attacker.getYRot());
                xKnockback = -Math.sin(yaw);
                zKnockback = Math.cos(yaw);
            }
        }

        double distance = Math.sqrt(xKnockback * xKnockback + yKnockback * yKnockback + zKnockback * zKnockback);
        if (distance <= 1.0E-4) return;

        knockback *= 3.0;
        xKnockback = xKnockback / distance * knockback;
        yKnockback = yKnockback / distance * knockback;
        zKnockback = zKnockback / distance * knockback;

        double yLimit = 1.5;
        if (yKnockback > yLimit) {
            double originalMagnitude = Math.sqrt(xKnockback * xKnockback + yKnockback * yKnockback + zKnockback * zKnockback);
            double horizontalMagnitude = Math.sqrt(xKnockback * xKnockback + zKnockback * zKnockback);
            double horizontalScale = Math.sqrt(Math.max(originalMagnitude * originalMagnitude - yLimit * yLimit, 0.0))
                    / (horizontalMagnitude != 0.0 ? horizontalMagnitude : 1.0);
            xKnockback *= horizontalScale;
            yKnockback = yLimit;
            zKnockback *= horizontalScale;
        }

        xKnockback += attackData.getDouble("x_knockback");
        yKnockback += attackData.getDouble("y_knockback");
        zKnockback += attackData.getDouble("z_knockback");

        if (target.getAttributes().hasAttribute(Attributes.KNOCKBACK_RESISTANCE)
                && target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) != null) {
            double resistance = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).getValue();
            double divisor = Math.sqrt(Math.max(resistance, 0.0) + 1.0);
            xKnockback /= divisor;
            yKnockback /= divisor;
            zKnockback /= divisor;
        }

        EntityVectorProcedure.execute(target, xKnockback, yKnockback, zKnockback);
        CompoundTag targetData = target.getPersistentData();
        targetData.putDouble("old_x_position", targetData.getDouble("old_x_position") - xKnockback);
        targetData.putDouble("old_y_position", targetData.getDouble("old_y_position") - yKnockback);
        targetData.putDouble("old_z_position", targetData.getDouble("old_z_position") - zKnockback);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    private static void applyThrowKnockbackFromLook(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null || target.level().isClientSide()) return;
        CompoundTag attackData = attacker.getPersistentData();
        double knockback = attackData.getDouble("knockback");
        if (knockback <= 0.0) return;

        Vec3 look = attacker.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() <= 1.0E-4) {
            double yaw = Math.toRadians(attacker.getYRot());
            flat = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        }
        if (flat.lengthSqr() <= 1.0E-4) return;

        Vec3 direction = flat.normalize();
        double horizontal = knockback * 3.0;
        double xKnockback = direction.x * horizontal;
        double yKnockback = Math.max(0.35, Math.min(1.1, knockback * 0.45));
        double zKnockback = direction.z * horizontal;

        xKnockback += attackData.getDouble("x_knockback");
        yKnockback += attackData.getDouble("y_knockback");
        zKnockback += attackData.getDouble("z_knockback");

        if (target.getAttributes().hasAttribute(Attributes.KNOCKBACK_RESISTANCE)
                && target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) != null) {
            double resistance = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).getValue();
            double divisor = Math.sqrt(Math.max(resistance, 0.0) + 1.0);
            xKnockback /= divisor;
            yKnockback /= divisor;
            zKnockback /= divisor;
        }

        EntityVectorProcedure.execute(target, xKnockback, yKnockback, zKnockback);
        CompoundTag targetData = target.getPersistentData();
        targetData.putDouble("old_x_position", targetData.getDouble("old_x_position") - xKnockback);
        targetData.putDouble("old_y_position", targetData.getDouble("old_y_position") - yKnockback);
        targetData.putDouble("old_z_position", targetData.getDouble("old_z_position") - zKnockback);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    private static void playGrabHoldAnimation(LevelAccessor world, LivingEntity attacker,
                                               LivingEntity target, CompoundTag data) {
        if (world == null || attacker == null || world.isClientSide()) return;
        CompoundTag attackerData = data != null ? data : attacker.getPersistentData();
        boolean attackerAnimationAlreadyPlayed = attackerData.getBoolean(ATTACKER_GRAB_ANIMATION_PLAYED);
        if (!attackerAnimationAlreadyPlayed) {
            String startAnimation = grabStartAnimation(attacker, attackerData);
            String holdAnimation = grabHoldAnimation(attacker, attackerData);
            attackerData.putInt(KEY_GRAB_VARIANT, 1);
            attackerData.putString(KEY_LAST_ANIM_ID, startAnimation);
            attackerData.putBoolean(ATTACKER_GRAB_ANIMATION_PLAYED, true);
            attackerData.remove(KEY_ANIMATION_CLEAR_TICK);
            playNamedEntityAnimation(world, attacker, startAnimation);
            scheduleDelayedEntityAnimation(attacker, holdAnimation, grabAttackerHoldPoseDelayTicks(attacker, attackerData));
        } else {
            attackerData.remove(KEY_ANIMATION_CLEAR_TICK);
        }
        if (target != null && target.isAlive()) {
            resetHurtCooldown(target);
            playVictimGrabHoldAnimation(world, target);
        }
    }

    private static void clearGrabAttackerAnimationState(CompoundTag data) {
        if (data == null) return;
        data.remove(ATTACKER_GRAB_ANIMATION_PLAYED);
    }

    private static void maintainGrabAttackerAnimation(LevelAccessor world, LivingEntity attacker,
                                                       CompoundTag data, int grabTicks) {
        if (world == null || attacker == null || world.isClientSide()) return;
        CompoundTag attackerData = data != null ? data : attacker.getPersistentData();
        attackerData.remove(KEY_ANIMATION_CLEAR_TICK);
        if (!attackerData.getBoolean(ATTACKER_GRAB_ANIMATION_PLAYED)) {
            String startAnimation = grabStartAnimation(attacker, attackerData);
            String holdAnimation = grabHoldAnimation(attacker, attackerData);
            attackerData.putString(KEY_LAST_ANIM_ID, startAnimation);
            attackerData.putBoolean(ATTACKER_GRAB_ANIMATION_PLAYED, true);
            playNamedEntityAnimation(world, attacker, startAnimation, true);
            scheduleDelayedEntityAnimation(attacker, holdAnimation, grabAttackerHoldPoseDelayTicks(attacker, attackerData));
            return;
        }
        String holdAnimation = grabHoldAnimation(attacker, attackerData);
        if (grabTicks >= grabAttackerHoldPoseDelayTicks(attacker, attackerData)
                && !holdAnimation.equals(attackerData.getString(KEY_LAST_ANIM_ID))) {
            attackerData.putString(KEY_LAST_ANIM_ID, holdAnimation);
            playNamedEntityAnimation(world, attacker, holdAnimation, true);
        }
    }

    private static void playVictimGrabHoldAnimation(LevelAccessor world, LivingEntity target) {
        if (world == null || target == null || world.isClientSide()) return;
        CompoundTag targetData = target.getPersistentData();
        if (targetData.getBoolean(TARGET_GRAB_ANIMATION_PLAYED)) {
            targetData.remove(KEY_ANIMATION_CLEAR_TICK);
            return;
        }
        targetData.remove(KEY_ANIMATION_CLEAR_TICK);
        targetData.putBoolean(TARGET_GRAB_ANIMATION_PLAYED, true);
        targetData.remove(TARGET_GRAB_HOLD_REFRESH_TICK);
        targetData.remove(TARGET_GRAB_HOLD_REPLAY_TICK);
        playNamedEntityAnimation(world, target, ANIM_VICTIM_GRAB_1, true);
        targetData.putString(KEY_LAST_VICTIM_ANIM_ID, ANIM_VICTIM_GRAB_1);
    }

    private static void playGrabKnockbackAnimation(LevelAccessor world, LivingEntity attacker,
                                                   LivingEntity target, CompoundTag data) {
        if (world == null || attacker == null || target == null || world.isClientSide()) return;
        String attackerAnimation = grabThrowAnimation(attacker, data);
        String victimAnimation = BeatdownAnimations.grabKnockbackVictim(attackerAnimation);
        attacker.getPersistentData().putString(KEY_LAST_ANIM_ID, attackerAnimation);
        resetHurtCooldown(attacker);
        if (!playNamedEntityAnimation(world, attacker, attackerAnimation)) {
            playLegacyBeatdownBodyAnimation(world, attacker, data.getInt(KEY_HIT_COUNT), true);
        }
        scheduleNamedEntityAnimationStop(attacker, AnimationTiming.stopDelayTicks(attackerAnimation, 18));
        resetHurtCooldown(target);
        playNamedEntityAnimation(world, target, victimAnimation);
        scheduleNamedEntityAnimationStop(target, AnimationTiming.stopDelayTicks(victimAnimation, 18));
    }

    private static boolean isSukunaBeatdown(LivingEntity entity) {
        if (entity == null) return false;
        if (entity.hasEffect((MobEffect) JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) return true;
        String typeName = EntityType.getKey(entity.getType()).toString().toLowerCase(Locale.ROOT);
        String displayName = entity.getName().getString().toLowerCase(Locale.ROOT);
        if (typeName.contains("sukuna") || displayName.contains("sukuna")) return true;
        if (entity instanceof Player player) {
            JujutsucraftModVariables.PlayerVariables vars = player.getCapability(
                    JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                    .orElse(new JujutsucraftModVariables.PlayerVariables());
            int activeTechnique = (int)Math.round(vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique);
            return activeTechnique == 1 || (activeTechnique == 21 && entity.getPersistentData().getBoolean("FlagSukuna"));
        }
        return false;
    }

    private static void cancelSneakForMartial(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        entity.setShiftKeyDown(false);
        entity.getPersistentData().putBoolean("PRESS_Z", false);
    }

    private static void applyAttackerBeatdownLock(LivingEntity entity, int ticks, boolean syncCooldown) {
        if (entity == null || entity.level().isClientSide()) return;
        cancelSneakForMartial(entity);
        entity.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get(),
                Math.max(2, ticks), 1, false, false));
        if (syncCooldown && entity instanceof ServerPlayer player) {
            ModNetworking.sendCooldownSync(player);
        }
    }

    public static boolean isBeatdownLocked(Entity entity) {
        if (!(entity instanceof LivingEntity)) return false;
        return isBeatdownState(getState(entity.getPersistentData()));
    }

    public static boolean isMartialActionLocked(Entity entity) {
        return isMartialActionAttacker(entity) || isMartialActionVictim(entity);
    }

    public static boolean isMartialActionAttacker(Entity entity) {
        if (!(entity instanceof LivingEntity)) return false;
        return isMartialAttackerState(getState(entity.getPersistentData()));
    }

    public static boolean isMartialActionVictim(Entity entity) {
        if (entity == null) return false;
        return isMartialVictimData(entity.getPersistentData());
    }

    private static boolean isBeatdownState(ComboState state) {
        return state == ComboState.BEATDOWN
                || state == ComboState.BEATDOWN_FINISHER
                || state == ComboState.COUNTER_BEATDOWN;
    }

    private static boolean isMartialAttackerState(ComboState state) {
        return state == ComboState.GRAB_STARTUP
                || state == ComboState.GRAB_HOLD
                || state == ComboState.GRAB_THROW
                || isBeatdownState(state);
    }

    private static boolean isMartialVictimData(CompoundTag data) {
        if (data == null) return false;
        return isOwnedMartialVictimLockData(data)
                || data.getDouble("skill") <= -900.0D;
    }

    private static boolean isOwnedMartialVictimLockData(CompoundTag data) {
        if (data == null || data.getString(TARGET_GRABBED_BY).isEmpty()) return false;
        return data.getBoolean(TARGET_GRABBED) || data.getBoolean(TARGET_BEATDOWN_LOCKED);
    }

    /** True while the entity is the victim of an active beatdown Target_Lock (jjkbrp_beatdown_locked). */
    public static boolean isBeatdownVictim(Entity entity) {
        if (entity == null) return false;
        CompoundTag data = entity.getPersistentData();
        return data.getBoolean(TARGET_BEATDOWN_LOCKED) && isOwnedMartialVictimLockData(data);
    }

    /** True when the target is a player currently in the Near-Death window. */
    private static boolean isTargetNearDeath(LivingEntity target) {
        return target instanceof Player player && RCTLevel3Handler.isInNearDeath(player);
    }

    /**
     * Fraction of RCT recovery still permitted while the victim is under beatdown.
     * Default {@code 0.0} fully interrupts recovery; raise to merely slow it.
     */
    public static final double BEATDOWN_RCT_RECOVERY_MULTIPLIER = 0.0;

    /**
     * Pure decision: given the normal RCT recovery amount, returns the
     * amount allowed while the victim is being beatdown. The result is always {@code <=} the normal
     * recovery - never larger - and only reduced when both the beatdown flag and interrupt gamerule are on.
     *
     * @param normalRecovery   the recovery amount that would apply without interruption
     * @param beatdownActive   whether the victim is currently flagged as a beatdown victim
     * @param interruptEnabled whether the RCT-interrupt gamerule is enabled
     */
    public static float rctRecoveryUnderBeatdown(float normalRecovery, boolean beatdownActive, boolean interruptEnabled) {
        if (!beatdownActive || !interruptEnabled) return normalRecovery;
        float reduced = Math.max(0.0f, (float) (normalRecovery * BEATDOWN_RCT_RECOVERY_MULTIPLIER));
        return Math.min(reduced, normalRecovery);
    }

    /**
     * Near-Death rule-set: when a grabbed/beatdown victim enters Near-Death the
     * combo system always releases the grab and syncs to the client so the victim is never held while
     * dying. Resolves the attacker's lock so the per-tick Target_Lock stops re-applying.
     */
    public static void releaseGrabOnNearDeath(LivingEntity victim) {
        if (victim == null) return;
        CompoundTag data = victim.getPersistentData();
        if (!data.getBoolean(TARGET_GRABBED) && !data.getBoolean(TARGET_BEATDOWN_LOCKED)
                && data.getString(TARGET_GRABBED_BY).isEmpty()) {
            return;
        }
        releaseHoldingAttacker(victim, data);
        clearVictimGrabState(data);
        clearNearDeathCrowdControl(victim);
        syncMartialIfNeeded(victim, true);
    }

    /**
     * Clears orphaned grab/beatdown suppression left after an attacker died, left range, changed state, or
     * stopped refreshing the victim lock. This is intentionally conservative during an active lock but
     * aggressive once the lock expires, because stale {@code skill=-1000}/STUN state makes NPCs appear
     * frozen and can block later incoming damage reactions.
     */
    public static boolean clearStaleMartialLock(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return false;
        CompoundTag data = entity.getPersistentData();
        boolean grabbed = data.getBoolean(TARGET_GRABBED);
        boolean beatdown = data.getBoolean(TARGET_BEATDOWN_LOCKED);
        String grabbedBy = data.getString(TARGET_GRABBED_BY);
        boolean suppressed = data.getDouble("skill") <= -900.0D;
        if (!grabbed && !beatdown && grabbedBy.isEmpty() && !suppressed) {
            return false;
        }

        LivingEntity attacker = resolveMartialLockAttacker(entity, grabbedBy);
        long lockUntil = data.getLong(TARGET_LOCK_UNTIL);
        boolean stale = false;
        if (grabbed || beatdown || !grabbedBy.isEmpty()) {
            if (BeatdownClashSystem.activeSession(entity).isPresent()) {
                data.putLong(TARGET_LOCK_UNTIL, Math.max(lockUntil, entity.tickCount + 12L));
                return false;
            }
            if (grabbedBy.isEmpty() || attacker == null || !attacker.isAlive() || attacker.level() != entity.level()) {
                stale = true;
            } else if (lockUntil > 0L && entity.tickCount > lockUntil + 8L) {
                stale = true;
            } else {
                CompoundTag attackerData = attacker.getPersistentData();
                ComboState attackerState = getState(attackerData);
                boolean stateCanHold = attackerState == ComboState.GRAB_STARTUP
                        || attackerState == ComboState.GRAB_HOLD
                        || attackerState == ComboState.GRAB_THROW
                        || attackerState == ComboState.BEATDOWN
                        || attackerState == ComboState.BEATDOWN_FINISHER
                        || attackerState == ComboState.COUNTER_BEATDOWN;
                boolean targetMatches = attackerData.getString(KEY_TARGET_UUID).equals(entity.getStringUUID())
                        || attackerData.getString(KEY_GRABBED_TARGET_UUID).equals(entity.getStringUUID());
                boolean attackerStillHolding = stateCanHold && targetMatches;
                double maxDistance = beatdown ? 14.0D : 9.0D;
                if (!attackerStillHolding || attacker.distanceToSqr(entity) > maxDistance * maxDistance) {
                    stale = true;
                }
            }
        } else if (suppressed) {
            stale = true;
        }

        if (!stale) {
            return false;
        }
        releaseHoldingAttacker(entity, data);
        releaseMartialSuppression(entity, attacker);
        clearVictimGrabState(data);
        entity.setPose(Pose.STANDING);
        entity.setShiftKeyDown(false);
        entity.setSprinting(false);
        stopNamedEntityAnimation(entity.level(), entity);
        syncMartialIfNeeded(entity, true);
        return true;
    }

    private static LivingEntity resolveMartialLockAttacker(LivingEntity victim, String uuid) {
        if (victim == null || uuid == null || uuid.isEmpty() || !(victim.level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        try {
            Entity attacker = serverLevel.getEntity(UUID.fromString(uuid));
            return attacker instanceof LivingEntity living ? living : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Dodge-escape: clears the Target_Lock / beatdown flags for a victim so the
     * per-tick teleport lock no longer holds them, and preserves the holding attacker's combo hits when
     * interrupting beatdown/counter-beatdown. Enforces the
     * default one-escape-per-beatdown-chain allowance through {@code jjkbrp_dodge_escape_used}, which is
     * reset when a fresh beatdown begins (see {@link #applyTargetLock}).
     *
     * <p>The actual {@code applyDodge} -> {@code clearBeatdownLock} wiring (and the dodge-escape gamerule
     * gate) lives in the dodge system; this method only provides the state transition.</p>
     *
     * @return {@code true} if this call performed a fresh escape; {@code false} if the victim already
     *         escaped this beatdown chain (no second escape is granted).
     */
    public static boolean clearBeatdownLock(LivingEntity victim) {
        if (victim == null) return false;
        CompoundTag data = victim.getPersistentData();
        // Default: one dodge-escape per beatdown chain.
        if (data.getBoolean(KEY_DODGE_ESCAPE_USED)) return false;
        data.putBoolean(KEY_DODGE_ESCAPE_USED, true);

        releaseHoldingAttacker(victim, data);
        releaseMartialSuppression(victim, null);
        clearVictimGrabState(data);
        victim.setPose(Pose.STANDING);
        stopNamedEntityAnimation(victim.level(), victim);
        syncMartialIfNeeded(victim, true);
        return true;
    }

    /** Resolves the attacker holding {@code victim} (via jjkbrp_grabbed_by) without erasing live beatdown hits. */
    private static void releaseHoldingAttacker(LivingEntity victim, CompoundTag data) {
        String grabbedBy = data.getString(TARGET_GRABBED_BY);
        if (grabbedBy.isEmpty() || !(victim.level() instanceof ServerLevel serverLevel)) return;
        try {
            Entity attacker = serverLevel.getEntity(UUID.fromString(grabbedBy));
            if (attacker instanceof LivingEntity && isBeatdownLocked(attacker)) {
                resetComboPreservingHits(attacker);
            } else if (attacker instanceof LivingEntity) {
                releaseGrabbedTarget(serverLevel, attacker, attacker.getPersistentData());
            }
        } catch (Exception ignored) {}
    }

    /** Clears the victim-side grab/beatdown lock flags (does not touch jjkbrp_dodge_escape_used). */
    private static void clearVictimGrabState(CompoundTag data) {
        data.putBoolean(TARGET_GRABBED, false);
        data.putBoolean(TARGET_BEATDOWN_LOCKED, false);
        data.remove(TARGET_GRABBED_BY);
        data.remove(TARGET_GRAB_ANIMATION_PLAYED);
        data.remove(KEY_LAST_VICTIM_ANIM_ID);
        data.remove(TARGET_GRAB_HOLD_REFRESH_TICK);
        data.remove(TARGET_GRAB_HOLD_REPLAY_TICK);
        data.remove(TARGET_LOCK_UNTIL);
        data.remove(KEY_BEATDOWN_ATTACKER_UUID);
    }

    private static void prepareForMartialLaunch(LivingEntity source, LivingEntity victim) {
        if (victim == null || victim.level().isClientSide()) return;
        cancelDelayedEntityAnimations(victim);
        releaseMartialSuppression(victim, source);
        clearVictimGrabState(victim.getPersistentData());
        victim.setPose(Pose.STANDING);
        victim.setShiftKeyDown(false);
        victim.setSprinting(false);
        victim.setSwimming(false);
        victim.fallDistance = 0.0f;
        victim.hasImpulse = true;
        victim.hurtMarked = true;
    }

    private static void releaseMartialSuppression(LivingEntity entity, LivingEntity opponent) {
        if (entity == null || entity.level().isClientSide()) return;
        if (!entity.isAlive()) return;
        CompoundTag data = entity.getPersistentData();
        boolean martialSuppressed = data.getBoolean(TARGET_GRABBED)
                || data.getBoolean(TARGET_BEATDOWN_LOCKED)
                || data.getDouble("skill") <= -900.0D;
        entity.removeEffect((MobEffect) JujutsucraftModMobEffects.STUN.get());
        if (data.getDouble("skill") <= -900.0D) {
            data.putDouble("skill", 0.0D);
        }
        data.putBoolean("PRESS_Z", false);
        if (martialSuppressed) {
            clearMartialLockDebuffs(entity);
        }
        if (entity instanceof Mob mob && opponent != null && opponent.isAlive() && opponent != entity
                && !isTargetNearDeath(opponent)) {
            restoreMobTarget(mob, opponent);
        }
    }

    private static void clearMartialLockDebuffs(LivingEntity entity) {
        if (entity == null) return;
        MobEffectInstance slow = entity.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (slow != null && slow.getAmplifier() >= 7) {
            entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        MobEffectInstance weakness = entity.getEffect(MobEffects.WEAKNESS);
        if (weakness != null && weakness.getAmplifier() <= 2) {
            entity.removeEffect(MobEffects.WEAKNESS);
        }
        MobEffectInstance combatCooldown = entity.getEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
        int beatdownLockTicks = beatdownLockTicks(entity);
        if (combatCooldown != null && combatCooldown.getAmplifier() == 1 && combatCooldown.getDuration() <= beatdownLockTicks + 20) {
            entity.removeEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
        }
        MobEffectInstance backstepCooldown = entity.getEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_BACK_STEP.get());
        if (backstepCooldown != null && backstepCooldown.getAmplifier() >= 9 && backstepCooldown.getDuration() <= beatdownLockTicks + 20) {
            entity.removeEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_BACK_STEP.get());
        }
        entity.setPose(Pose.STANDING);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
    }

    private static void restoreMobTarget(Mob mob, LivingEntity opponent) {
        if (mob == null || opponent == null || !opponent.isAlive() || opponent == mob) return;
        mob.setTarget(opponent);
        mob.setAggressive(true);
        CompoundTag data = mob.getPersistentData();
        data.putString("TARGET_UUID", opponent.getStringUUID());
        data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 20.0D));
    }

    private static void clearNearDeathCrowdControl(LivingEntity victim) {
        if (victim == null || victim.level().isClientSide() || !isTargetNearDeath(victim)) {
            return;
        }
        victim.removeEffect((MobEffect) JujutsucraftModMobEffects.STUN.get());
        victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        victim.removeEffect(MobEffects.WEAKNESS);
        stopNamedEntityAnimation(victim.level(), victim);
        victim.setPose(Pose.STANDING);
        victim.setDeltaMovement(Vec3.ZERO);
        victim.hurtMarked = true;
    }

    public static int beatdownPhysicalCooldownTicks(Entity entity) {
        return isBeatdownLocked(entity) ? beatdownLockTicks(entity) : 0;
    }

    static MartialSkillUseGateAction martialSkillUseGateAction(CompoundTag data) {
        if (data == null || data.getBoolean(KEY_INTERNAL_STRIKE)) {
            return MartialSkillUseGateAction.NONE;
        }
        ComboState state = getState(data);
        if (isMartialAttackerState(state)) {
            if (state == ComboState.GRAB_STARTUP) {
                return MartialSkillUseGateAction.QUEUE_GRAB_CONFIRM;
            }
            if (state == ComboState.GRAB_HOLD) {
                return MartialSkillUseGateAction.CONFIRM_GRAB_HOLD;
            }
            return MartialSkillUseGateAction.ATTACKER_LOCK;
        }
        if (isMartialVictimData(data)) {
            return MartialSkillUseGateAction.VICTIM_LOCK;
        }
        return MartialSkillUseGateAction.NONE;
    }

    public static boolean shouldBlockPhysicalSkillUse(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return false;
        CompoundTag data = entity.getPersistentData();
        if (!isMartialAttackerState(getState(data)) && isMartialVictimData(data)) {
            clearStaleMartialLock(living);
        }
        MartialSkillUseGateAction action = martialSkillUseGateAction(data);
        switch (action) {
            case NONE -> {
                return false;
            }
            case QUEUE_GRAB_CONFIRM -> {
                data.putBoolean(KEY_GRAB_CONFIRM_QUEUED, true);
                clearConsumedGrabConfirmInput(data);
                return true;
            }
            case CONFIRM_GRAB_HOLD -> {
                clearConsumedGrabConfirmInput(data);
                handleGrabPunch(living.level(), living, data);
                return true;
            }
            case ATTACKER_LOCK -> {
                if (isBeatdownState(getState(data))) {
                    applyAttackerBeatdownLock(living, beatdownLockTicks(living), true);
                } else {
                    cancelSneakForMartial(living);
                    data.putDouble("skill", 0.0D);
                    data.putBoolean("PRESS_Z", false);
                }
                return true;
            }
            case VICTIM_LOCK -> {
                suppressTargetActionsDuringMartialLock(living, beatdownLockTicks(living));
                living.setDeltaMovement(Vec3.ZERO);
                living.hurtMarked = true;
                return true;
            }
        }
        return false;
    }

    public static boolean shouldBlockSkillUse(Entity entity) {
        return shouldBlockPhysicalSkillUse(entity);
    }

    static MartialExternalPhysicalGateAction martialExternalPhysicalAttackGateAction(CompoundTag data) {
        if (data == null || data.getBoolean(KEY_INTERNAL_STRIKE)) {
            return MartialExternalPhysicalGateAction.ALLOW;
        }
        ComboState state = getState(data);
        if (isMartialAttackerState(state)) {
            if (state == ComboState.GRAB_HOLD) {
                return MartialExternalPhysicalGateAction.ALLOW_GRAB_HOLD_CONFIRM;
            }
            return MartialExternalPhysicalGateAction.ATTACKER_LOCK;
        }
        if (isMartialVictimData(data)) {
            return MartialExternalPhysicalGateAction.VICTIM_LOCK;
        }
        return MartialExternalPhysicalGateAction.ALLOW;
    }

    public static boolean shouldBlockExternalPhysicalAttack(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return false;
        CompoundTag data = entity.getPersistentData();
        if (!isMartialAttackerState(getState(data)) && isMartialVictimData(data)) {
            clearStaleMartialLock(living);
        }
        // Grab-hold punches are real player/NPC inputs that confirm the throw or short beatdown route.
        // Blocking them here prevents RangeAttack from reporting the connected grab punch.
        MartialExternalPhysicalGateAction action = martialExternalPhysicalAttackGateAction(data);
        switch (action) {
            case ALLOW, ALLOW_GRAB_HOLD_CONFIRM -> {
                return false;
            }
            case ATTACKER_LOCK -> {
                if (isBeatdownState(getState(data))) {
                    applyAttackerBeatdownLock(living, beatdownLockTicks(living), true);
                } else {
                    cancelSneakForMartial(living);
                    data.putDouble("skill", 0.0D);
                    data.putBoolean("PRESS_Z", false);
                }
                return true;
            }
            case VICTIM_LOCK -> {
                suppressTargetActionsDuringMartialLock(living, beatdownLockTicks(living));
                living.setDeltaMovement(Vec3.ZERO);
                living.hurtMarked = true;
                return true;
            }
        }
        return false;
    }

    private static void spawnGrabLockVfx(LevelAccessor world, LivingEntity attacker, LivingEntity target) {
        if (!(world instanceof ServerLevel serverLevel) || target == null) return;
        Vec3 pos = target.position().add(0, target.getBbHeight() * 0.55, 0);
        serverLevel.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z,
                8, 0.25, 0.35, 0.25, 0.25);
        serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK, pos.x, pos.y, pos.z,
                1, 0.05, 0.05, 0.05, 0.0);
        spawnStrikeVfxAtTarget(world, attacker, target, ANIM_HOOK, 1.8);
    }

    private static void spawnBeatdownLockVfx(LevelAccessor world, LivingEntity attacker, LivingEntity target) {
        if (!(world instanceof ServerLevel serverLevel) || target == null) return;
        Vec3 pos = target.position().add(0, target.getBbHeight() * 0.55, 0);
        serverLevel.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z,
                4, 0.16, 0.18, 0.16, 0.18);
        serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK, pos.x, pos.y, pos.z,
                1, 0.04, 0.04, 0.04, 0.0);
    }

    private static void spawnBeatdownStartupFx(LevelAccessor world, LivingEntity attacker, LivingEntity target) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.58, 0);

        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, chest, 1, 0.06, 0.06, 0.06, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, chest, 5, 0.16, 0.18, 0.16, 0.2);
        sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, target.position().add(0, 0.08, 0), 2, 0.16, 0.025, 0.16, 0.025);

        playSound(world, target, SOUND_GRAB_CONNECT, 0.72f, 0.82f);
    }

    private static void spawnBeatdownFinisherChargeFx(LevelAccessor world, LivingEntity attacker,
                                                       LivingEntity target, int timer) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        Vec3 base = target.position().add(0, target.getBbHeight() * 0.54, 0);

        if (timer % 2 == 0) {
            sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, target.position().add(0, 0.08, 0), 2, 0.16, 0.03, 0.16, 0.025);
        }
        if (timer == 1) {
            sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, base, 1, 0.06, 0.06, 0.06, 0.0);
        }
        if (timer == 1) {
            playSound(world, target, SOUND_HEAVY_WINDUP, 0.55f, 0.72f);
        }
    }

    private static boolean playBeatdownBodyAnimation(LevelAccessor world, LivingEntity attacker,
                                                   int hitIndex, boolean finisher) {
        if (world == null || attacker == null || world.isClientSide()) return false;
        resetHurtCooldown(attacker);
        CompoundTag data = attacker.getPersistentData();
        data.remove(KEY_ANIMATION_CLEAR_TICK);
        boolean sukuna = !finisher && (data.getBoolean(KEY_BEATDOWN_SUKUNA) || isSukunaBeatdown(attacker));
        if (sukuna) {
            int pause = data.getInt(KEY_SUKUNA_SLASH_PAUSE_TICKS);
            if (pause > 0) {
                data.putInt(KEY_SUKUNA_SLASH_PAUSE_TICKS, pause - 1);
                return false;
            }
            String currentCluster = data.getString(KEY_SUKUNA_CLUSTER_ANIM);
            int currentClusterLeft = data.getInt(KEY_SUKUNA_CLUSTER_HITS_REMAINING);
            long holdReadyTick = data.getLong(KEY_SUKUNA_CLUSTER_HOLD_READY_TICK);
            if (!currentCluster.isEmpty() && currentClusterLeft > 0
                    && holdReadyTick > 0L && attacker.level().getGameTime() < holdReadyTick) {
                return false;
            }
            BeatdownAnimations.ClusterStep step = sukunaClusterAnimation(attacker);
            String animationName = step.anim();
            String victimAnimation = BeatdownAnimations.victimReaction(animationName, true, false);
            data.putString(KEY_LAST_ANIM_ID, animationName);
            data.putString(KEY_LAST_VICTIM_ANIM_ID, victimAnimation);
            if (step.fresh()) {
                int animationTicks = AnimationTiming.durationTicks(animationName, beatdownHitInterval(attacker, true));
                scheduleSukunaSlashHold(attacker, animationName, slashHoldSwitchDelayTicks(animationName, animationTicks));
                if (step.clusterLeft() > 0) {
                    data.putLong(KEY_SUKUNA_CLUSTER_HOLD_READY_TICK,
                            attacker.level().getGameTime() + animationTicks);
                }
            }
            if (step.clusterLeft() <= 0) {
                data.putInt(KEY_SUKUNA_SLASH_PAUSE_TICKS, SUKUNA_SLASH_CLUSTER_PAUSE_TICKS);
                data.remove(KEY_SUKUNA_CLUSTER_HOLD_READY_TICK);
            }
            if (step.fresh() && !playNamedEntityAnimation(world, attacker, animationName)) {
                return playLegacyBeatdownBodyAnimation(world, attacker, hitIndex, false);
            }
            return true;
        }
        if (!finisher) {
            List<String> swordPool = swordBeatdownPool(attacker);
            BeatdownAnimations.BeatdownFrame frame = swordPool.isEmpty()
                    ? BeatdownAnimations.normalStep(data.getString(KEY_BEATDOWN_LAST_ANIM),
                            attacker.getRandom().nextInt(BeatdownAnimations.NORMAL_POOL.size()))
                    : BeatdownAnimations.swordStep(swordPool, data.getString(KEY_BEATDOWN_LAST_ANIM),
                            attacker.getRandom().nextInt(swordPool.size()));
            data.putString(KEY_BEATDOWN_LAST_ANIM, frame.attackerAnimation());
            data.putString(KEY_LAST_ANIM_ID, frame.attackerAnimation());
            data.putString(KEY_LAST_VICTIM_ANIM_ID, frame.victimAnimation());
            if (!playNamedEntityAnimation(world, attacker, frame.attackerAnimation())) {
                return playLegacyBeatdownBodyAnimation(world, attacker, hitIndex, false);
            }
            recordBeatdownAnimationEndTick(attacker, frame.attackerAnimation(), beatdownHitInterval(attacker, false));
            return frame.damageTick();
        }
        String animationName = beatdownAttackAnimation(attacker, hitIndex, true);
        data.putString(KEY_LAST_ANIM_ID, animationName);
        if (playNamedEntityAnimation(world, attacker, animationName)) {
            scheduleCoolheavyHoldIfNeeded(attacker, animationName);
            scheduleSukunaSlashHold(attacker, animationName,
                    slashHoldSwitchDelayTicks(animationName,
                            AnimationTiming.durationTicks(animationName, BEATDOWN_FINISHER_TICKS)));
            return true;
        }
        return playLegacyBeatdownBodyAnimation(world, attacker, hitIndex, finisher);
    }

    private static void recordBeatdownAnimationEndTick(LivingEntity attacker, String animationName, int fallbackTicks) {
        if (attacker == null || attacker.level().isClientSide()) {
            return;
        }
        int durationTicks = AnimationTiming.durationTicks(animationName, fallbackTicks);
        attacker.getPersistentData().putLong(KEY_BEATDOWN_LAST_ANIM_END_TICK,
                attacker.level().getGameTime() + Math.max(1, durationTicks));
    }

    private static boolean beatdownLastHitAnimationFinished(LivingEntity attacker, CompoundTag data) {
        if (attacker == null || data == null || attacker.level().isClientSide()) {
            return true;
        }
        long endTick = data.getLong(KEY_BEATDOWN_LAST_ANIM_END_TICK);
        return endTick <= 0L || attacker.level().getGameTime() >= endTick;
    }

    private static void playBeatdownVictimAnimation(LevelAccessor world, LivingEntity attacker, LivingEntity target,
                                                    int hitIndex, boolean finisher) {
        if (world == null || target == null || world.isClientSide()) return;
        resetHurtCooldown(target);
        target.getPersistentData().remove(KEY_ANIMATION_CLEAR_TICK);
        CompoundTag data = attacker == null ? null : attacker.getPersistentData();
        String attackerAnimation = data == null ? "" : data.getString(KEY_LAST_ANIM_ID);
        String victimAnimation = data == null ? "" : data.getString(KEY_LAST_VICTIM_ANIM_ID);
        if (victimAnimation.isEmpty() || finisher || isSukunaAttackerAnimation(attackerAnimation)) {
            victimAnimation = beatdownVictimAnimation(attackerAnimation, hitIndex, finisher);
        }
        if (playNamedEntityAnimation(world, target, victimAnimation)
                && ANIM_BEATDOWN_VICTIM_COOLHEAVY.equals(victimAnimation)) {
            scheduleDelayedEntityAnimation(target, ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD,
                    holdSwitchDelayTicks(ANIM_BEATDOWN_VICTIM_COOLHEAVY, BEATDOWN_LONG_FINISHER_TICKS));
        }
    }

    private static void scheduleSukunaSlashHold(LivingEntity attacker, String animationName, int delayTicks) {
        String holdAnimation = sukunaSlashHoldAnimation(animationName);
        if (!holdAnimation.isEmpty()) {
            scheduleDelayedEntityAnimation(attacker, holdAnimation, Math.max(1, delayTicks));
        }
    }

    private static void scheduleCoolheavyHoldIfNeeded(LivingEntity entity, String animationName) {
        if (ANIM_BEATDOWN_JUMPKICK_R.equals(animationName)) {
            scheduleDelayedEntityAnimation(entity, ANIM_BEATDOWN_COOLHEAVY_HOLD,
                    holdSwitchDelayTicks(ANIM_BEATDOWN_JUMPKICK_R, BEATDOWN_LONG_FINISHER_TICKS));
        }
    }

    private static int holdSwitchDelayTicks(String animationName, int fallbackTicks) {
        return Math.max(1, AnimationTiming.durationTicks(animationName, fallbackTicks));
    }

    private static int slashHoldSwitchDelayTicks(String animationName, int durationTicks) {
        return sukunaSlashHoldAnimation(animationName).isEmpty() ? Math.max(1, durationTicks)
                : Math.max(1, durationTicks);
    }

    private static String sukunaSlashHoldAnimation(String animationName) {
        return switch (animationName) {
            case ANIM_BEATDOWN_SLASH_CROSS_L -> ANIM_BEATDOWN_SLASH_CROSS_L_HOLD;
            case ANIM_BEATDOWN_SLASH_CROSS_R -> ANIM_BEATDOWN_SLASH_CROSS_R_HOLD;
            case ANIM_BEATDOWN_SLASH_HOOK_L -> ANIM_BEATDOWN_SLASH_HOOK_L_HOLD;
            case ANIM_BEATDOWN_SLASH_HOOK_R -> ANIM_BEATDOWN_SLASH_HOOK_R_HOLD;
            case ANIM_BEATDOWN_SLASH_OVERHEAD_R -> ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD;
            default -> "";
        };
    }

    private static String sukunaSlashAnimationForHold(String holdAnimationName) {
        return switch (holdAnimationName) {
            case ANIM_BEATDOWN_SLASH_CROSS_L_HOLD -> ANIM_BEATDOWN_SLASH_CROSS_L;
            case ANIM_BEATDOWN_SLASH_CROSS_R_HOLD -> ANIM_BEATDOWN_SLASH_CROSS_R;
            case ANIM_BEATDOWN_SLASH_HOOK_L_HOLD -> ANIM_BEATDOWN_SLASH_HOOK_L;
            case ANIM_BEATDOWN_SLASH_HOOK_R_HOLD -> ANIM_BEATDOWN_SLASH_HOOK_R;
            case ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD -> ANIM_BEATDOWN_SLASH_OVERHEAD_R;
            default -> "";
        };
    }

    private static boolean isSukunaSlashHoldAnimation(String animationName) {
        return ANIM_BEATDOWN_SLASH_CROSS_L_HOLD.equals(animationName)
                || ANIM_BEATDOWN_SLASH_CROSS_R_HOLD.equals(animationName)
                || ANIM_BEATDOWN_SLASH_HOOK_L_HOLD.equals(animationName)
                || ANIM_BEATDOWN_SLASH_HOOK_R_HOLD.equals(animationName)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD.equals(animationName);
    }

    private static BeatdownAnimations.ClusterStep sukunaClusterAnimation(LivingEntity attacker) {
        CompoundTag data = attacker.getPersistentData();
        String current = data.getString(KEY_SUKUNA_CLUSTER_ANIM);
        int clusterLeft = data.getInt(KEY_SUKUNA_CLUSTER_HITS_REMAINING);
        String lastCluster = data.getString(KEY_LAST_CLUSTER_ANIM);
        CombatFeelConfig.Beatdown config = CombatFeelConfig.snapshot(attacker).beatdown();
        int clusterMin = config.sukunaClusterMinHits();
        int clusterMax = config.sukunaClusterMaxHits();
        int normMin = Math.max(1, clusterMin);
        int range = Math.max(1, Math.max(normMin, clusterMax) - normMin + 1);
        BeatdownAnimations.ClusterStep step = BeatdownAnimations.advanceSukunaCluster(
                current, clusterLeft, lastCluster, clusterMin, clusterMax,
                attacker.getRandom().nextInt(range), attacker.getRandom().nextInt(BeatdownAnimations.SUKUNA_POOL.size()));
        data.putString(KEY_SUKUNA_CLUSTER_ANIM, step.anim());
        data.putInt(KEY_SUKUNA_CLUSTER_HITS_REMAINING, step.clusterLeft());
        data.putString(KEY_LAST_CLUSTER_ANIM, step.lastClusterAnim());
        data.putInt(KEY_SUKUNA_SLASH_PAUSE_TICKS, 0);
        return step;
    }
    private static String beatdownAttackAnimation(LivingEntity attacker, int hitIndex, boolean finisher) {
        CompoundTag data = attacker.getPersistentData();
        boolean sukuna = data.getBoolean(KEY_BEATDOWN_SUKUNA) || isSukunaBeatdown(attacker);
        if (sukuna) {
            if (finisher) {
                data.remove(KEY_SUKUNA_CLUSTER_ANIM);
                data.putInt(KEY_SUKUNA_CLUSTER_HITS_REMAINING, 0);
                data.putInt(KEY_SUKUNA_SLASH_PAUSE_TICKS, 0);
                data.remove(KEY_SUKUNA_CLUSTER_HOLD_READY_TICK);
                return BeatdownAnimations.SUKUNA_FINISHER;
            }
            return sukunaClusterAnimation(attacker).anim();
        }

        if (finisher) {
            if (hasAnyJjcWeapon(attacker)) {
                return BeatdownAnimations.weaponFinisher(data.getString(KEY_BEATDOWN_LAST_ANIM),
                        attacker.getRandom().nextInt(BeatdownAnimations.SWORD_BOTH_POOL.size()));
            }
            return data.getBoolean(KEY_BEATDOWN_LONG)
                    ? ANIM_BEATDOWN_JUMPKICK_R
                    : ANIM_BEATDOWN_HEAVY_R;
        }

        List<String> swordPool = swordBeatdownPool(attacker);
        if (!swordPool.isEmpty()) {
            return BeatdownAnimations.pickClusterAnim(swordPool, data.getString(KEY_BEATDOWN_LAST_ANIM),
                    attacker.getRandom().nextInt(swordPool.size()));
        }

        return BeatdownAnimations.pickNormalHit(data.getString(KEY_BEATDOWN_LAST_ANIM),
                attacker.getRandom().nextInt(BeatdownAnimations.NORMAL_POOL.size()));
    }

    private static String beatdownVictimAnimation(String attackerAnimation, int hitIndex, boolean finisher) {
        return BeatdownAnimations.victimReaction(attackerAnimation, isSukunaAttackerAnimation(attackerAnimation), finisher);
    }

    private static boolean isSukunaAttackerAnimation(String attackerAnimation) {
        return ANIM_BEATDOWN_SLASH_CROSS_L.equals(attackerAnimation)
                || ANIM_BEATDOWN_SLASH_CROSS_R.equals(attackerAnimation)
                || ANIM_BEATDOWN_SLASH_HOOK_L.equals(attackerAnimation)
                || ANIM_BEATDOWN_SLASH_HOOK_R.equals(attackerAnimation)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_R.equals(attackerAnimation)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS.equals(attackerAnimation);
    }

    /**
     * Dispatches a named body animation to any {@link LivingEntity} participant: a {@link ServerPlayer}
     * receives it through the animation packet (to itself and trackers), while an NPC that exposes a
     * {@code setAnimation(String)} method plays it via {@link PlayAnimationEntity2Procedure}. Package-visible
     * so the clash system can reuse the exact same dispatch path for both players and NPCs instead of
     * duplicating it. Returns {@code true} when the animation was dispatched.
     */
    static boolean playNamedEntityAnimation(LevelAccessor world, LivingEntity entity, String animationName) {
        return playNamedEntityAnimation(world, entity, animationName, true);
    }

    public static void tickAnimationCleanup(LevelAccessor world, LivingEntity entity) {
        if (world == null || entity == null || world.isClientSide()) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        long clearTick = data.getLong(KEY_ANIMATION_CLEAR_TICK);
        long now = entity.level().getGameTime();
        if (clearTick <= 0L || now < clearTick) {
            return;
        }
        data.remove(KEY_ANIMATION_CLEAR_TICK);
        stopNamedEntityAnimation(world, entity);
    }

    private static void scheduleNamedEntityAnimationStop(LivingEntity entity, int delayTicks) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        entity.getPersistentData().putLong(KEY_ANIMATION_CLEAR_TICK,
                entity.level().getGameTime() + Math.max(1, delayTicks));
    }

    static boolean stopNamedEntityAnimation(LevelAccessor world, LivingEntity entity) {
        if (world == null || entity == null || world.isClientSide()) {
            return false;
        }
        cancelDelayedEntityAnimations(entity);
        entity.getPersistentData().remove(KEY_ANIMATION_CLEAR_TICK);
        return playNamedEntityAnimation(world, entity, ANIM_EMPTY, true);
    }

    /**
     * @param override when {@code true} the player animation restarts immediately; when {@code false}
     *                 the kosmx layer only (re)starts the clip if it is not already playing, so a
     *                 periodic re-send keeps a clip LOOPING smoothly instead of restarting it every
     *                 call (which causes a visible stutter). Use {@code false} for held/looping poses
     *                 such as the clash hold animation.
     */
    static boolean playNamedEntityAnimation(LevelAccessor world, LivingEntity entity, String animationName, boolean override) {
        if (world == null || entity == null || animationName == null || animationName.isEmpty() || world.isClientSide()) {
            return false;
        }

        if (entity instanceof ServerPlayer serverPlayer) {
            JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animationName, entity.getId(), override));
            JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity),
                    new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animationName, entity.getId(), override));
            return true;
        }

        if (hasSetAnimationMethod(entity)) {
            // NPC (GeckoLib) path: the entity controller only replays a clip when the synced ANIMATION value
            // CHANGES (animationprocedure != prevAnim) - re-sending the same name is a no-op because
            // SynchedEntityData does not re-sync an unchanged value. When override=true we WANT a fresh
            // (re)start even if the name is unchanged for active attack clips, so toggle the synced
            // value through a sentinel first: setting "empty" then the real name in the same server tick marks
            // the data dirty so a fresh sync packet reaches the client and the clip restarts. Static hold poses
            // keep the natural behaviour because replaying them produces visible jitter.
            String currentAnimation = currentSyncedEntityAnimation(entity);
            boolean replayingSameAnimation = animationName.equals(currentAnimation);
            if (override && replayingSameAnimation && !ANIM_EMPTY.equals(animationName)) {
                if (shouldSuppressStaticHoldReplay(entity, animationName)) {
                    return true;
                }
                setEntityAnimation(entity, ANIM_EMPTY);
                setEntityAnimation(entity, animationName);
            } else {
                setEntityAnimation(entity, animationName);
            }
            return true;
        }

        return false;
    }

    private static void scheduleDelayedEntityAnimation(LivingEntity entity, String animationName, long delayTicks) {
        scheduleDelayedEntityAnimation(entity, animationName, delayTicks, true);
    }

    private static void scheduleDelayedEntityAnimation(LivingEntity entity, String animationName, long delayTicks,
                                                       boolean replaceQueuedForEntity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)
                || animationName == null || animationName.isEmpty()) {
            return;
        }
        PENDING_ENTITY_ANIMATIONS.removeIf(pending -> pending.entityId().equals(entity.getUUID())
                && pending.dimension().equals(level.dimension())
                && (replaceQueuedForEntity || pending.animationName().equals(animationName)));
        PENDING_ENTITY_ANIMATIONS.add(new PendingEntityAnimation(level.dimension(), entity.getUUID(), animationName,
                level.getGameTime() + Math.max(1L, delayTicks)));
    }

    private static void cancelDelayedEntityAnimations(LivingEntity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        PENDING_ENTITY_ANIMATIONS.removeIf(pending -> pending.entityId().equals(entity.getUUID())
                && pending.dimension().equals(level.dimension()));
    }

    private static boolean dispatchScheduledEntityAnimation(LevelAccessor world, LivingEntity entity, String animationName) {
        if (world == null || entity == null || animationName == null || animationName.isEmpty() || world.isClientSide()) {
            return false;
        }
        if (entity instanceof ServerPlayer serverPlayer) {
            JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animationName, entity.getId(), true));
            JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity),
                    new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animationName, entity.getId(), true));
            return true;
        }
        if (hasSetAnimationMethod(entity)) {
            return playNamedEntityAnimation(world, entity, animationName, true);
        }
        return false;
    }

    private static boolean hasSetAnimationMethod(Entity entity) {
        if (entity == null) return false;
        try {
            entity.getClass().getMethod("setAnimation", String.class);
            return true;
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    private static String currentSyncedEntityAnimation(Entity entity) {
        if (entity == null) return "";
        try {
            Method getter = entity.getClass().getMethod("getSyncedAnimation");
            Object value = getter.invoke(entity);
            return value instanceof String string ? string : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private static boolean setEntityAnimation(Entity entity, String animationName) {
        if (entity == null || animationName == null) return false;
        try {
            Method setter = entity.getClass().getMethod("setAnimation", String.class);
            setter.invoke(entity, animationName);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean playLegacyBeatdownBodyAnimation(LevelAccessor world, LivingEntity attacker,
                                                           int hitIndex, boolean finisher) {
        int step = Math.floorMod(hitIndex, 3);
        double animation = finisher ? 4.0 : switch (step) {
            case 1 -> 2.0;
            case 2 -> 3.0;
            default -> 100.0;
        };
        double phase = finisher ? 2.0 : 1.0 + Math.floorMod(hitIndex, 2);
        boolean animationReady = setAnimationAttribute(attacker, (Attribute)JujutsucraftModAttributes.ANIMATION_1.get(), animation)
                && setAnimationAttribute(attacker, (Attribute)JujutsucraftModAttributes.ANIMATION_2.get(), phase);
        if (!animationReady) return false;
        PlayAnimationProcedure.execute(world, attacker);
        return true;
    }

    private static void spawnCounterStartFx(LevelAccessor world, LivingEntity defender, LivingEntity attacker) {
        if (!(world instanceof ServerLevel serverLevel) || defender == null || attacker == null) return;
        int scale = AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_COUNTER_VFX_PERCENT, 10, 0, 100);
        Vec3 mid = defender.position().add(attacker.position()).scale(0.5)
                .add(0, Math.min(defender.getBbHeight(), attacker.getBbHeight()) * 0.55, 0);
        if (scale > 0) {
            int smoke = Math.max(1, scaledCounterParticles(14, scale));
            sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, mid.add(0, -0.42, 0),
                    smoke, 0.22, 0.035, 0.22, 0.045);
            sendBeatdownParticles(serverLevel, ParticleTypes.POOF, mid,
                    Math.max(1, smoke / 2), 0.10, 0.08, 0.10, 0.035);
        }
        playSound(world, defender, "item.shield.block", 0.62f, 0.88f);
        playSound(world, attacker, "entity.player.attack.sweep", 0.42f, 0.94f);
    }

    private static void spawnCounterHitFx(LevelAccessor world, LivingEntity defender,
                                          LivingEntity attacker, int hitIndex) {
        if (!(world instanceof ServerLevel serverLevel) || defender == null || attacker == null) return;
        int scale = AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_COUNTER_VFX_PERCENT, 10, 0, 100);
        Vec3 chest = attacker.position().add(0, attacker.getBbHeight() * (0.48 + 0.06 * (hitIndex % 2)), 0);
        if (scale > 0) {
            int smoke = Math.max(1, scaledCounterParticles(12, scale));
            sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, attacker.position().add(0, 0.08, 0),
                    smoke, 0.18, 0.025, 0.18, 0.04);
            sendBeatdownParticles(serverLevel, ParticleTypes.POOF, chest,
                    Math.max(1, smoke / 2), 0.08, 0.06, 0.08, 0.035);
        }
        playSound(world, attacker, SOUND_BEATDOWN_HIT, 0.58f, 1.08f + (hitIndex % 3) * 0.05f);
    }

    private static int scaledCounterParticles(int baseCount, int percent) {
        if (baseCount <= 0 || percent <= 0) return 0;
        return Math.max(1, (int)Math.round(baseCount * (percent / 100.0D)));
    }

    private static String strikeVfxAnimation(String bodyAnimation, int hitIndex) {
        if (isJabAnimation(bodyAnimation)) {
            return ANIM_JAB;
        }
        if (isHookAnimation(bodyAnimation)) {
            return ANIM_HOOK;
        }
        if (isCrossAnimation(bodyAnimation)) {
            return ANIM_CROSS;
        }
        return switch (Math.floorMod(hitIndex, 4)) {
            case 0 -> ANIM_JAB;
            case 1 -> ANIM_CROSS;
            case 2 -> ANIM_HOOK;
            default -> ANIM_UPPERCUT;
        };
    }

    private static float strikeYawOffset(String bodyAnimation, int hitIndex) {
        int side = handSide(bodyAnimation, hitIndex);
        if (isHookAnimation(bodyAnimation)) {
            return side < 0 ? -18.0f : 18.0f;
        }
        if (isCrossAnimation(bodyAnimation)) {
            return side < 0 ? -10.0f : 10.0f;
        }
        if (isJabAnimation(bodyAnimation)) {
            return side < 0 ? -6.0f : 6.0f;
        }
        return switch (Math.floorMod(hitIndex, 6)) {
            case 0 -> -12.0f;
            case 1 -> 10.0f;
            case 2 -> 16.0f;
            case 3 -> -16.0f;
            case 4 -> 8.0f;
            default -> -8.0f;
        };
    }

    private static Vec3 impactPointForAnimation(LivingEntity attacker, LivingEntity target,
                                                String bodyAnimation, int hitIndex, boolean heavy) {
        Vec3 forward = target.position().subtract(attacker.position());
        forward = new Vec3(forward.x, 0.0, forward.z);
        if (forward.lengthSqr() < 1.0E-4) {
            forward = attacker.getLookAngle();
            forward = new Vec3(forward.x, 0.0, forward.z);
        }
        if (forward.lengthSqr() < 1.0E-4) {
            forward = new Vec3(0.0, 0.0, 1.0);
        }
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        int side = handSide(bodyAnimation, hitIndex);
        double sideOffset = side * Math.max(0.16, Math.min(0.48,
                target.getBbWidth() * 0.34 + attacker.getBbWidth() * 0.08));
        double height = impactHeight(bodyAnimation, hitIndex, heavy);
        return target.position()
                .add(0.0, target.getBbHeight() * height, 0.0)
                .add(right.scale(sideOffset))
                .subtract(forward.scale(0.06));
    }

    private static double impactHeight(String bodyAnimation, int hitIndex, boolean heavy) {
        if (heavy || ANIM_BEATDOWN_SLASH_OVERHEAD_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS.equals(bodyAnimation)) {
            return 0.66;
        }
        if (isHookAnimation(bodyAnimation)) {
            return 0.58;
        }
        if (isCrossAnimation(bodyAnimation)) {
            return 0.52;
        }
        if (isJabAnimation(bodyAnimation)) {
            return 0.50;
        }
        return 0.46 + 0.08 * (hitIndex % 3);
    }

    private static int handSide(String bodyAnimation, int hitIndex) {
        if (ANIM_BEATDOWN_CROSS_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_HOOK_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_JAB_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_CROSS_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_HOOK_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_L_1.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_L_2.equals(bodyAnimation)) {
            return -1;
        }
        if (ANIM_BEATDOWN_CROSS_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_HOOK_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_JAB_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_CROSS_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_HOOK_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_R_1.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_R_2.equals(bodyAnimation)) {
            return 1;
        }
        return Math.floorMod(hitIndex, 2) == 0 ? -1 : 1;
    }

    private static boolean isCrossAnimation(String bodyAnimation) {
        return ANIM_BEATDOWN_CROSS_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_CROSS_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_CROSS_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_CROSS_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_L_1.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_R_1.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_BOTH_1.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_BOTH_3.equals(bodyAnimation);
    }

    private static boolean isHookAnimation(String bodyAnimation) {
        return ANIM_BEATDOWN_HOOK_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_HOOK_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_HOOK_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_SLASH_HOOK_R.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_L_2.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_R_2.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_BOTH_2.equals(bodyAnimation)
                || ANIM_BEATDOWN_SWORD_BOTH_4.equals(bodyAnimation);
    }

    private static boolean isJabAnimation(String bodyAnimation) {
        return ANIM_BEATDOWN_JAB_L.equals(bodyAnimation)
                || ANIM_BEATDOWN_JAB_R.equals(bodyAnimation);
    }

    private static void spawnBeatdownHitFx(LevelAccessor world, LivingEntity attacker,
                                            LivingEntity target, int hitIndex) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        if (attacker.getPersistentData().getBoolean(KEY_BEATDOWN_SUKUNA)) {
            spawnSukunaSlashHitFx(world, attacker, target, hitIndex, false);
            return;
        }
        String attackerAnimation = attacker.getPersistentData().getString(KEY_LAST_ANIM_ID);
        if (isWeaponBeatdownAnimation(attackerAnimation) || !swordBeatdownPool(attacker).isEmpty()) {
            spawnWeaponBeatdownSlashHitFx(world, attacker, target, hitIndex, false);
            return;
        }
        boolean heavyBeat = hitIndex % 4 == 3;
        String animId = strikeVfxAnimation(attackerAnimation, hitIndex);
        float yawOffset = strikeYawOffset(attackerAnimation, hitIndex);
        Vec3 impact = impactPointForAnimation(attacker, target, attackerAnimation, hitIndex, heavyBeat);

        spawnStrikeVfxAtTarget(world, attacker, target, impact, animId, heavyBeat ? 1.55 : 1.15,
                yawOffset, heavyBeat ? 3.0f : -1.5f, "slash_white");
        spawnBeatdownWindTrail(serverLevel, attacker, target, hitIndex, heavyBeat);

        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, impact, heavyBeat ? 2 : 1, 0.06, 0.06, 0.06, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, impact, heavyBeat ? 12 : 7, 0.16, 0.16, 0.16, 0.28);
        sendBeatdownParticles(serverLevel, ParticleTypes.POOF, impact, heavyBeat ? 2 : 1, 0.08, 0.06, 0.08, 0.045);
        sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, target.position().add(0, 0.08, 0), heavyBeat ? 2 : 1, 0.12, 0.02, 0.12, 0.025);

        float punchPitch = heavyBeat ? 0.92f : Math.min(1.34f, 1.12f + hitIndex * 0.014f);
        float strikePitch = heavyBeat ? 0.9f : Math.min(1.32f, 1.14f + hitIndex * 0.012f);
        playSound(world, target, SOUND_BEATDOWN_HIT, heavyBeat ? 1.12f : 0.95f, punchPitch);
        playSound(world, target, "entity.player.attack.strong", heavyBeat ? 0.92f : 0.68f, strikePitch);
        playSound(world, target, "entity.player.attack.sweep", heavyBeat ? 0.62f : 0.42f, Math.min(1.45f, strikePitch + 0.18f));
        if (heavyBeat) {
            playSound(world, target, "entity.player.attack.knockback", 0.74f, 0.82f);
            playSound(world, target, "entity.player.attack.crit", 0.58f, 0.98f);
        }
    }

    private static void spawnBeatdownFinisherFx(LevelAccessor world, LivingEntity attacker, LivingEntity target) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        if (attacker.getPersistentData().getBoolean(KEY_BEATDOWN_SUKUNA)) {
            spawnSukunaSlashHitFx(world, attacker, target, attacker.getPersistentData().getInt(KEY_BEATDOWN_HITS), true);
            return;
        }
        if (hasAnyJjcWeapon(attacker)
                || isWeaponBeatdownAnimation(attacker.getPersistentData().getString(KEY_LAST_ANIM_ID))) {
            spawnWeaponBeatdownSlashHitFx(world, attacker, target,
                    attacker.getPersistentData().getInt(KEY_BEATDOWN_HITS), true);
            return;
        }
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.55, 0);
        Vec3 ground = target.position().add(0, 0.12, 0);

        spawnStrikeVfxAtTarget(world, attacker, target, ANIM_SLAM, 2.0, 0.0f, 4.0f, "slash_white");
        spawnBeatdownWindTrail(serverLevel, attacker, target, 3, true);

        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, center, 1, 0.1, 0.06, 0.1, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, center, 18, 0.28, 0.3, 0.28, 0.36);
        sendBeatdownParticles(serverLevel, ParticleTypes.POOF, center, 4, 0.12, 0.1, 0.12, 0.065);
        sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, ground, 5, 0.26, 0.035, 0.26, 0.055);
        sendBeatdownParticles(serverLevel, ParticleTypes.LARGE_SMOKE, ground, 1, 0.18, 0.04, 0.18, 0.02);

        playSound(world, target, SOUND_BEATDOWN_HIT, 0.65f, 0.78f);
        playSound(world, target, SOUND_BEATDOWN_FINISH, 0.85f, 0.72f);
    }

    private static void spawnGrabKnockbackFx(LevelAccessor world, LivingEntity attacker, LivingEntity target) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.55, 0);
        spawnStrikeVfxAtTarget(world, attacker, target, ANIM_HOOK, 1.45, 0.0f, 1.0f, "slash_white");
        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, center, 1, 0.06, 0.05, 0.06, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, center, 9, 0.16, 0.18, 0.16, 0.22);
        playSound(world, target, SOUND_BEATDOWN_HIT, 0.88f, 0.94f);
        playSound(world, target, SOUND_BEATDOWN_FINISH, 0.72f, 0.78f);
    }

    private static void spawnSukunaSlashHitFx(LevelAccessor world, LivingEntity attacker,
                                              LivingEntity target, int hitIndex, boolean finisher) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        String attackerAnimation = finisher ? ANIM_BEATDOWN_SLASH_OVERHEAD_R
                : attacker.getPersistentData().getString(KEY_LAST_ANIM_ID);
        Vec3 impact = impactPointForAnimation(attacker, target, attackerAnimation, hitIndex, finisher);
        String strikeAnim = strikeVfxAnimation(attackerAnimation, hitIndex);
        float yawOffset = strikeYawOffset(attackerAnimation, hitIndex);

        spawnStrikeVfxAtTarget(world, attacker, target, impact, strikeAnim,
                finisher ? 2.05 : 1.32, yawOffset, finisher ? 6.0f : -2.0f,
                finisher ? "slash_black" : "slash_red");

        int lines = finisher ? 4 : 2;
        for (int i = 0; i < lines; i++) {
            double y = impact.y + target.getBbHeight() * (-0.12 + 0.12 * i);
            double spread = finisher ? 0.18 : 0.10;
            int count = finisher ? 2 : 1;
            runParticleCommand(serverLevel, target, new Vec3(impact.x, y, impact.z),
                    String.format(Locale.ROOT,
                            "particle jujutsucraft:particle_slash %.4f %.4f %.4f %.3f %.3f %.3f 0 %d normal",
                            impact.x, y, impact.z, spread, spread, spread, count));
        }
        if (finisher) {
            runParticleCommand(serverLevel, target, impact,
                    String.format(Locale.ROOT,
                            "particle jujutsucraft:particle_slash_large %.4f %.4f %.4f 0.120 0.160 0.120 0.01 2 normal",
                            impact.x, impact.y, impact.z));
        }

        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, impact,
                finisher ? 10 : 4, finisher ? 0.20 : 0.10, finisher ? 0.22 : 0.12, finisher ? 0.20 : 0.10,
                finisher ? 0.18 : 0.10);
        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, impact,
                1, 0.04, 0.04, 0.04, 0.0);

        playSound(world, target, SUKUNA_BEATDOWN_SLASH_SOUND, finisher ? 0.95f : 0.62f, finisher ? 0.82f : 1.18f);
        playSound(world, target, SUKUNA_BEATDOWN_FINISHER_SOUND, finisher ? 1.0f : 0.0f, finisher ? 0.75f : 1.0f);
        playSound(world, target, "entity.player.attack.crit", finisher ? 0.62f : 0.34f, finisher ? 0.86f : 1.22f);
    }

    private static void spawnWeaponBeatdownSlashHitFx(LevelAccessor world, LivingEntity attacker,
                                                      LivingEntity target, int hitIndex, boolean finisher) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        CompoundTag data = attacker.getPersistentData();
        boolean longBeatdown = data.getBoolean(KEY_BEATDOWN_LONG);
        boolean heavyBeat = finisher || longBeatdown || hitIndex % 4 == 3;
        String attackerAnimation = data.getString(KEY_LAST_ANIM_ID);
        if (attackerAnimation.isEmpty()) {
            attackerAnimation = longBeatdown ? ANIM_BEATDOWN_SWORD_BOTH_4 : ANIM_BEATDOWN_SWORD_BOTH_2;
        }
        Vec3 impact = impactPointForAnimation(attacker, target, attackerAnimation, hitIndex, heavyBeat);
        String strikeAnim = strikeVfxAnimation(attackerAnimation, hitIndex);
        float yawOffset = strikeYawOffset(attackerAnimation, hitIndex);
        double bladeScale = weaponBeatdownBladeScale(attacker);
        double primarySize = (finisher ? (longBeatdown ? 2.45 : 2.05) : (longBeatdown ? 1.70 : 1.36)) * bladeScale;

        spawnStrikeVfxAtTarget(world, attacker, target, impact, strikeAnim,
                primarySize,
                yawOffset, finisher ? (longBeatdown ? 7.0f : 4.5f) : (heavyBeat ? 2.0f : -1.5f),
                "slash_white");
        if (finisher || heavyBeat) {
            spawnStrikeVfxAtTarget(world, attacker, target, impact.add(0.0, target.getBbHeight() * 0.05, 0.0),
                    strikeAnim, primarySize * (finisher ? 0.82 : 0.68),
                    -yawOffset * 0.65f, finisher ? 2.0f : -3.0f, "slash_white");
        }

        spawnBeatdownWindTrail(serverLevel, attacker, target, hitIndex, heavyBeat);
        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, impact, finisher ? 2 : 1, 0.05, 0.05, 0.05, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, impact,
                finisher ? (longBeatdown ? 12 : 9) : (longBeatdown ? 5 : 3),
                finisher ? 0.20 : 0.11, finisher ? 0.20 : 0.12, finisher ? 0.20 : 0.11,
                finisher ? 0.18 : 0.09);
        sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, target.position().add(0, 0.08, 0),
                finisher ? 4 : 1, finisher ? 0.22 : 0.12, 0.025, finisher ? 0.22 : 0.12, 0.035);

        playSound(world, target, "jujutsucraft:sword_sweep",
                finisher ? (longBeatdown ? 1.05f : 0.82f) : (longBeatdown ? 0.70f : 0.55f),
                finisher ? (longBeatdown ? 0.72f : 0.86f) : (longBeatdown ? 1.02f : 1.18f));
        playSound(world, target, "entity.player.attack.sweep",
                finisher ? 0.72f : 0.45f, finisher ? 0.82f : 1.24f);
        playSound(world, target, "entity.player.attack.crit",
                finisher ? 0.55f : 0.28f, finisher ? 0.9f : 1.3f);
        if (finisher) {
            playSound(world, target, SOUND_BEATDOWN_FINISH, longBeatdown ? 0.82f : 0.66f, longBeatdown ? 0.68f : 0.78f);
        }
    }

    private static boolean isWeaponBeatdownAnimation(String animationName) {
        return ANIM_BEATDOWN_SWORD_L_1.equals(animationName)
                || ANIM_BEATDOWN_SWORD_L_2.equals(animationName)
                || ANIM_BEATDOWN_SWORD_R_1.equals(animationName)
                || ANIM_BEATDOWN_SWORD_R_2.equals(animationName)
                || ANIM_BEATDOWN_SWORD_BOTH_1.equals(animationName)
                || ANIM_BEATDOWN_SWORD_BOTH_2.equals(animationName)
                || ANIM_BEATDOWN_SWORD_BOTH_3.equals(animationName)
                || ANIM_BEATDOWN_SWORD_BOTH_4.equals(animationName);
    }

    private static boolean isBeatdownFinisherAnimation(String animationName) {
        return ANIM_BEATDOWN_HEAVY_R.equals(animationName)
                || ANIM_BEATDOWN_JUMPKICK_R.equals(animationName)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_R.equals(animationName)
                || ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS.equals(animationName)
                || isWeaponBeatdownAnimation(animationName);
    }

    private static double weaponBeatdownBladeScale(LivingEntity attacker) {
        if (attacker == null) {
            return 1.0D;
        }
        double weaponSize = Math.max(0.5D, GetWeaponSizeProcedure.execute(attacker));
        return Math.max(0.95D, Math.min(1.30D, Math.sqrt(weaponSize)));
    }

    private static void runParticleCommand(ServerLevel serverLevel, Entity source, Vec3 pos, String command) {
        if (serverLevel == null || serverLevel.getServer() == null || pos == null || command == null || command.isEmpty()) return;
        serverLevel.getServer().getCommands().performPrefixedCommand(
                new CommandSourceStack(CommandSource.NULL, pos, Vec2.ZERO, serverLevel, 4, "",
                        Component.literal(""), serverLevel.getServer(), source).withSuppressedOutput(),
                command);
    }

    private static boolean rollBeatdownBlackFlash(LevelAccessor world, LivingEntity attacker,
                                                  LivingEntity target, boolean finisher) {
        if (world == null || world.isClientSide() || attacker == null || target == null) return false;
        if (!AddonGameRules.blackFlash(attacker) || !target.isAlive()) return false;
        if (attacker instanceof ServerPlayer player && !BlueRedPurpleNukeMod.canUseBlackFlash(player)) return false;
        CompoundTag data = attacker.getPersistentData();
        if (Math.round(data.getDouble("skill")) == 2105L || data.getDouble("cnt6") < 0.0) return false;

        double chancePercent = currentBlackFlashChancePercent(attacker);
        if (attacker instanceof ServerPlayer player && BlueRedPurpleNukeMod.isBlackFlashGuaranteeActive(player)) {
            chancePercent = 100.0;
        }
        if (!finisher) {
            chancePercent *= beatdownBlackFlashNormalHitChanceScale(attacker);
        }
        chancePercent = Math.max(0.0, Math.min(100.0, chancePercent));
        return chancePercent > 0.0 && attacker.getRandom().nextDouble() * 100.0 < chancePercent;
    }

    private static double currentBlackFlashChancePercent(LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && !BlueRedPurpleNukeMod.canUseBlackFlash(player)) {
            return 0.0;
        }
        CompoundTag data = attacker.getPersistentData();
        double stored = data.getDouble("addon_bf_chance");
        if (stored > 0.0) {
            return stored;
        }

        double bonus = 1.0;
        if (attacker.hasEffect((MobEffect) JujutsucraftModMobEffects.ZONE.get())) {
            MobEffectInstance effect = attacker.getEffect((MobEffect) JujutsucraftModMobEffects.ZONE.get());
            bonus += 2.0 + (effect != null ? effect.getAmplifier() : 0);
        }
        boolean hasDeepConcentration = false;
        if (attacker.hasEffect((MobEffect) JujutsucraftModMobEffects.DEEP_CONCENTRATION.get())) {
            hasDeepConcentration = true;
            MobEffectInstance effect = attacker.getEffect((MobEffect) JujutsucraftModMobEffects.DEEP_CONCENTRATION.get());
            bonus += 75.0 + 5.0 * ((effect != null ? effect.getAmplifier() : 0) + 1);
        }
        boolean yuji = false;
        if (attacker instanceof ServerPlayer player) {
            if (hasAdvancement(player, "jujutsucraft:black_flash")) {
                bonus += 1.0;
            }
            JujutsucraftModVariables.PlayerVariables vars = player.getCapability(
                    JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                    .orElse(new JujutsucraftModVariables.PlayerVariables());
            double activeTech = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
            yuji = (int)Math.round(activeTech) == 21;
            if (vars.PlayerCursePowerFormer <= 150.0) {
                return 0.0;
            }
        }
        if (attacker.hasEffect((MobEffect) JujutsucraftModMobEffects.SPECIAL.get())) {
            MobEffectInstance effect = attacker.getEffect((MobEffect) JujutsucraftModMobEffects.SPECIAL.get());
            if (effect != null && effect.getAmplifier() > 0) {
                bonus += 5.0;
            }
        }
        if (yuji) {
            bonus += 3.0;
        }

        float hp = attacker.getHealth();
        float maxHp = attacker.getMaxHealth();
        double hpFactor = 1.0 - Math.max(hp, 1.0f) / Math.max(maxHp, 1.0f);
        double basePercent = (1.0 - Math.pow(0.9988, bonus * (1.0 + hpFactor * 2.0))) * 100.0;
        double chance = (basePercent + data.getDouble("addon_bf_combat_bonus")
                + Math.max(0.0, data.getDouble("jjkbrp_domain_bf_bonus")))
                * AddonGameRules.percent(attacker, AddonGameRules.BLACK_FLASH_PROC_CHANCE_PERCENT, 100);
        return Math.min(AddonGameRules.blackFlashCapPercent(attacker, yuji, hasDeepConcentration), Math.max(0.0, chance));
    }

    private static boolean hasAdvancement(ServerPlayer player, String id) {
        if (player == null) return false;
        try {
            Advancement advancement = player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
            if (advancement == null) return false;
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
            return progress.isDone();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void applyBeatdownBlackFlashProc(LevelAccessor world, LivingEntity attacker,
                                                    LivingEntity target, boolean finisher) {
        if (attacker == null || target == null || world == null || world.isClientSide()) return;
        if (attacker instanceof ServerPlayer player && !BlueRedPurpleNukeMod.canUseBlackFlash(player)) return;
        attacker.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.ZONE.get(), 6000, 0, true, true));
        CompoundTag data = attacker.getPersistentData();
        int newTotalHits = data.getInt("addon_bf_total_hits") + 1;
        data.putInt("addon_bf_total_hits", newTotalHits);
        data.putBoolean("jjkbrp_bf_regen_boost", true);
        int nearDeathCd = data.getInt("jjkbrp_near_death_cd");
        if (nearDeathCd > 0 && AddonGameRules.nearDeath(attacker)) {
            data.putInt("jjkbrp_near_death_cd", Math.max(0, nearDeathCd - 600));
        }

        BlueRedPurpleNukeMod.applyBlackFlashGlow(attacker, target);
        if (attacker instanceof ServerPlayer player) {
            boolean guaranteed = BlueRedPurpleNukeMod.isBlackFlashGuaranteeActive(player);
            if (guaranteed) {
                BlueRedPurpleNukeMod.confirmBlackFlashGuaranteeHit(player, finisher ? "martial_beatdown_finisher" : "martial_beatdown");
            } else {
                data.putInt("jjkbrp_bf_cd", 60);
                ModNetworking.sendBlackFlashFeedback(player, true, true);
            }
        }
        spawnBeatdownBlackFlashFx(world, attacker, target, finisher);
    }

    private static void spawnBeatdownBlackFlashFx(LevelAccessor world, LivingEntity attacker,
                                                  LivingEntity target, boolean finisher) {
        if (!(world instanceof ServerLevel serverLevel) || target == null) return;
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.58, 0);
        int sparkCount = finisher ? 18 : 8;
        serverLevel.sendParticles((ParticleOptions) JujutsucraftModParticleTypes.PARTICLE_BLACK_FLASH_1.get(),
                center.x, center.y, center.z, sparkCount, 0.28, 0.34, 0.28, 0.0);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z,
                finisher ? 14 : 6, 0.24, 0.28, 0.24, 0.18);
        serverLevel.sendParticles(ParticleTypes.FLASH, center.x, center.y, center.z,
                finisher ? 2 : 1, 0.04, 0.04, 0.04, 0.0);

        Entity flash = JujutsucraftModEntities.ENTITY_BLACK_FLASH.get()
                .create(serverLevel, null, null, BlockPos.containing(center.x, center.y, center.z),
                        MobSpawnType.MOB_SUMMONED, false, false);
        if (flash != null) {
            flash.setYRot(serverLevel.getRandom().nextFloat() * 360.0f);
            serverLevel.addFreshEntity(flash);
        }

        playSound(world, target, "jujutsucraft:electric_shock", finisher ? 1.05f : 0.82f, finisher ? 0.78f : 1.05f);
        playSound(world, target, "entity.lightning_bolt.impact", finisher ? 0.85f : 0.55f, finisher ? 0.72f : 1.12f);
        playSound(world, target, "entity.player.attack.crit", finisher ? 0.75f : 0.5f, 0.8f);
    }

    private static void spawnBeatdownWindTrail(ServerLevel serverLevel, LivingEntity attacker,
                                               LivingEntity target, int hitIndex, boolean heavy) {
        if (serverLevel == null || attacker == null || target == null) return;
        Vec3 start = attacker.position().add(0, attacker.getBbHeight() * 0.66, 0);
        Vec3 end = target.position().add(0, target.getBbHeight() * 0.54, 0);
        Vec3 line = end.subtract(start);
        if (line.lengthSqr() < 1.0E-4) {
            line = attacker.getLookAngle().scale(1.2);
        }
        Vec3 dir = line.normalize();
        Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1.0, 0.0, 0.0);
        side = side.normalize().scale((hitIndex % 2 == 0 ? -1.0 : 1.0) * (heavy ? 0.22 : 0.14));

        int steps = heavy ? 4 : 3;
        for (int i = 1; i <= steps; i++) {
            double t = (double)i / (double)(steps + 1);
            Vec3 pos = start.add(line.scale(t)).add(side.scale(0.45 + t));
            sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, pos, 1,
                    0.03, 0.024, 0.03, heavy ? 0.09 : 0.065);
            if (heavy && i % 2 == 1) {
                sendBeatdownParticles(serverLevel, ParticleTypes.POOF, pos, 1,
                        0.02, 0.016, 0.02, 0.075);
            }
            if (i % 2 == 0) {
                sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, pos, 1,
                        0.02, 0.02, 0.02, heavy ? 0.2 : 0.14);
            }
        }
    }

    private static void sendBeatdownParticles(ServerLevel serverLevel, ParticleOptions particle,
                                               Vec3 pos, int count, double spreadX, double spreadY,
                                               double spreadZ, double speed) {
        if (particle == null || pos == null) return;
        serverLevel.sendParticles(particle, pos.x, pos.y, pos.z, count, spreadX, spreadY, spreadZ, speed);
    }

    // ---- Beatdown_Clash feel (SFX + VFX) ---------------------------------------------------------
    // The clash is a two-way power struggle, so it gets the same punchy beatdown impact treatment on a
    // continuous cadence between the two fighters: cross/hook strike slashes on each combatant plus a
    // shower of crit/spark/dust at the midpoint and layered punch sounds, with a heavier accent beat every
    // few exchanges. Package-visible so {@link BeatdownClashSystem} drives them from the clash loop.

    /** Powerful midpoint of two clashing fighters at chest height (or around a lone fighter). */
    private static Vec3 clashMidpoint(LivingEntity a, LivingEntity b) {
        if (a != null && b != null) {
            Vec3 ca = a.position().add(0, a.getBbHeight() * 0.55, 0);
            Vec3 cb = b.position().add(0, b.getBbHeight() * 0.55, 0);
            return ca.add(cb).scale(0.5);
        }
        LivingEntity ref = a != null ? a : b;
        return ref == null ? Vec3.ZERO : ref.position().add(0, ref.getBbHeight() * 0.6, 0);
    }

    /**
     * One clash-exchange impact: both fighters trade a slash and a burst of crit/spark/dust erupts at the
     * point of contact with layered punch SFX, mirroring the beatdown hit feel. A heavier accent beat lands
     * every third exchange (louder, flash + anvil clang) so the duel reads as escalating and forceful.
     */
    static void spawnClashExchangeFx(LivingEntity a, LivingEntity b, long tick) {
        LivingEntity ref = a != null ? a : b;
        if (ref == null || !(ref.level() instanceof ServerLevel serverLevel)) return;
        LevelAccessor world = ref.level();
        Vec3 mid = clashMidpoint(a, b);
        boolean heavy = Math.floorMod(tick / Math.max(1, (long)beatdownHitInterval(ref, false)), 3L) == 0L;

        if (a != null && b != null) {
            spawnStrikeVfxAtTarget(world, a, b, ANIM_CROSS, heavy ? 1.5 : 1.1, 8.0f, heavy ? 2.0f : -1.0f, "slash_white");
            spawnStrikeVfxAtTarget(world, b, a, ANIM_HOOK, heavy ? 1.5 : 1.1, -8.0f, heavy ? 2.0f : -1.0f, "slash_white");
        }

        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, mid, heavy ? 2 : 1, 0.10, 0.10, 0.10, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, mid, heavy ? 16 : 9, 0.22, 0.22, 0.22, 0.34);
        sendBeatdownParticles(serverLevel, ParticleTypes.ELECTRIC_SPARK, mid, heavy ? 14 : 8, 0.26, 0.26, 0.26, 0.16);
        sendBeatdownParticles(serverLevel, ParticleTypes.POOF, mid, heavy ? 3 : 1, 0.12, 0.08, 0.12, 0.06);
        sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, mid.add(0, -0.35, 0), heavy ? 3 : 1, 0.20, 0.03, 0.20, 0.03);
        if (heavy) {
            sendBeatdownParticles(serverLevel, ParticleTypes.FLASH, mid, 1, 0.0, 0.0, 0.0, 0.0);
        }

        long exchangeSeed = tick / Math.max(1, (long)beatdownHitInterval(ref, false));
        float pitch = variedHitPitch(0.92f + (tick % 5) * 0.03f, exchangeSeed);
        playSoundAt(serverLevel, mid, SOUND_BEATDOWN_HIT,
                variedHitVolume(heavy ? 1.2f : 0.95f, exchangeSeed), heavy ? 0.86f : pitch);
        playSoundAt(serverLevel, mid, "entity.player.attack.strong",
                variedHitVolume(heavy ? 0.95f : 0.70f, exchangeSeed + 2L), pitch);
        playSoundAt(serverLevel, mid, "entity.player.attack.sweep",
                variedHitVolume(0.5f, exchangeSeed + 4L), Math.min(1.5f, pitch + 0.20f));
        if (heavy) {
            playSoundAt(serverLevel, mid, "entity.player.attack.crit",
                    variedHitVolume(0.70f, exchangeSeed + 6L), 0.95f);
            playSoundAt(serverLevel, mid, "block.anvil.land",
                    variedHitVolume(0.30f, exchangeSeed + 8L), 1.65f);
        }
    }

    /** Big opening shockwave when a clash locks in - a heavy boom + spark ring between the fighters. */
    static void spawnClashStartFx(LivingEntity a, LivingEntity b) {
        LivingEntity ref = a != null ? a : b;
        if (ref == null || !(ref.level() instanceof ServerLevel serverLevel)) return;
        Vec3 mid = clashMidpoint(a, b);

        sendBeatdownParticles(serverLevel, ParticleTypes.FLASH, mid, 2, 0.0, 0.0, 0.0, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.EXPLOSION, mid, 1, 0.0, 0.0, 0.0, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, mid, 2, 0.20, 0.20, 0.20, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, mid, 26, 0.40, 0.40, 0.40, 0.45);
        sendBeatdownParticles(serverLevel, ParticleTypes.ELECTRIC_SPARK, mid, 24, 0.45, 0.45, 0.45, 0.22);
        sendBeatdownParticles(serverLevel, ParticleTypes.CLOUD, mid.add(0, -0.4, 0), 8, 0.45, 0.05, 0.45, 0.06);

        playSoundAt(serverLevel, mid, "block.anvil.place", 0.9f, 0.7f);
        playSoundAt(serverLevel, mid, "entity.player.attack.crit", 1.0f, 0.8f);
        playSoundAt(serverLevel, mid, "entity.lightning_bolt.impact", 0.4f, 1.4f);
    }

    /** Decisive burst on the loser when the clash resolves - a strong finisher slash + impact. */
    static void spawnClashWinFx(LivingEntity winner, LivingEntity loser) {
        LivingEntity ref = winner != null ? winner : loser;
        if (ref == null || !(ref.level() instanceof ServerLevel serverLevel)) return;
        LevelAccessor world = ref.level();
        Vec3 center = (loser != null ? loser : ref).position()
                .add(0, (loser != null ? loser : ref).getBbHeight() * 0.55, 0);

        if (winner != null && loser != null) {
            spawnStrikeVfxAtTarget(world, winner, loser, ANIM_SLAM, 2.0, 0.0f, 5.0f, "slash_white");
        }
        sendBeatdownParticles(serverLevel, ParticleTypes.FLASH, center, 2, 0.0, 0.0, 0.0, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.SWEEP_ATTACK, center, 1, 0.1, 0.06, 0.1, 0.0);
        sendBeatdownParticles(serverLevel, ParticleTypes.CRIT, center, 22, 0.30, 0.32, 0.30, 0.42);
        sendBeatdownParticles(serverLevel, ParticleTypes.POOF, center, 5, 0.14, 0.10, 0.14, 0.07);
        sendBeatdownParticles(serverLevel, ParticleTypes.LARGE_SMOKE, center.add(0, -0.4, 0), 2, 0.2, 0.04, 0.2, 0.03);

        long seed = ref.level().getGameTime() + ref.getId();
        playSoundAt(serverLevel, center, SOUND_BEATDOWN_HIT, variedHitVolume(1.2f, seed), 0.72f);
        playSoundAt(serverLevel, center, SOUND_BEATDOWN_FINISH, variedHitVolume(1.0f, seed + 2L), 0.7f);
        playSoundAt(serverLevel, center, "entity.player.attack.crit", variedHitVolume(0.9f, seed + 4L), 0.85f);
    }

    private static float variedHitVolume(float base, long seed) {
        float multiplier = switch ((int)Math.floorMod(seed, 7L)) {
            case 0 -> 0.86f;
            case 1 -> 0.94f;
            case 2 -> 1.04f;
            case 3 -> 0.90f;
            case 4 -> 1.12f;
            case 5 -> 0.98f;
            default -> 1.07f;
        };
        return Math.max(0.0f, base * multiplier);
    }

    private static float variedHitPitch(float base, long seed) {
        float offset = switch ((int)Math.floorMod(seed, 5L)) {
            case 0 -> -0.035f;
            case 1 -> 0.018f;
            case 2 -> 0.044f;
            case 3 -> -0.012f;
            default -> 0.026f;
        };
        return Math.max(0.45f, Math.min(1.65f, base + offset));
    }

    /** Position-based sound emit (clash FX use a world point, not a single entity). */
    private static void playSoundAt(ServerLevel level, Vec3 pos, String soundId, float volume, float pitch) {
        if (level == null || pos == null) return;
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(soundId));
        if (sound != null) {
            level.playSound(null, BlockPos.containing(pos.x, pos.y, pos.z), sound, SoundSource.NEUTRAL, volume, pitch);
        }
    }

    /**
     * Clash-resolution knockback finisher: {@code source} throws the victim with the current throw animation,
     * dealing the grab-knockback damage and
     * launching them, with the matching victim reaction. Used when a Beatdown_Clash ends - the winner punches
     * the loser away, and on a tie both fighters punch each other. Package-visible so
     * {@link BeatdownClashSystem} drives it from clash resolution.
     */
    static void applyClashKnockbackPunch(LivingEntity source, LivingEntity victim) {
        if (source == null || victim == null || !source.isAlive() || !victim.isAlive()) return;
        LevelAccessor world = source.level();
        if (world == null || world.isClientSide()) return;
        if (!canMartialContactTarget(source, victim)) return;

        prepareForMartialLaunch(source, victim);
        prepareForMartialLaunch(victim, source);
        faceEntity(source, victim);
        CompoundTag data = source.getPersistentData();

        String attackerAnimation = ANIM_BEATDOWN_JUMPKICK_R;
        String victimAnimation = BeatdownAnimations.victimReaction(attackerAnimation, false, true);
        data.putString(KEY_LAST_ANIM_ID, attackerAnimation);
        data.putString(KEY_LAST_VICTIM_ANIM_ID, victimAnimation);
        resetHurtCooldown(source);
        playNamedEntityAnimation(world, source, attackerAnimation);
        scheduleNamedEntityAnimationStop(source,
                AnimationTiming.stopDelayTicks(attackerAnimation, BEATDOWN_LONG_FINISHER_TICKS));
        resetHurtCooldown(victim);
        victim.getPersistentData().putString(KEY_LAST_VICTIM_ANIM_ID, victimAnimation);
        playNamedEntityAnimation(world, victim, victimAnimation);
        scheduleNamedEntityAnimationStop(victim,
                AnimationTiming.stopDelayTicks(victimAnimation, BEATDOWN_LONG_FINISHER_TICKS));

        double damage = grabKnockbackPunchDamage(source);
        double knockback = grabKnockbackPunchKnockback(source);
        // Beatdown training strengthens the clash finisher too: +15% damage and +10% knockback per level.
        int beatdownLevel = Math.max(0, MartialSkills.getLevel(source, MartialSkills.Skill.BEATDOWN));
        damage *= 1.0 + 0.15 * beatdownLevel;
        knockback *= 1.0 + 0.10 * beatdownLevel;
        data.putDouble("Damage", damage);
        data.putDouble("knockback", knockback);
        data.putBoolean("attack", true);
        DamageFixProcedure.execute(source);
        double finalDamage = data.getDouble("Damage");
        hurtAsInternal(source, victim, (float) finalDamage);
        prepareForMartialLaunch(source, victim);
        applyThrowKnockbackFromLook(source, victim);
        spawnBeatdownFinisherFx(world, source, victim);
        playSound(world, victim, SOUND_BEATDOWN_FINISH,
                variedHitVolume(0.95f, source.level().getGameTime() + source.getId()), 0.78f);
    }

    /**
     * Clash draw finisher: both participants are launched away with the dedicated draw animations.
     * Balance mirrors {@link #applyClashKnockbackPunch}; only the body animation is different.
     */
    static void applyClashDrawKnockback(LivingEntity left, LivingEntity right) {
        if (left == null || right == null || !left.isAlive() || !right.isAlive()) return;
        LevelAccessor world = left.level();
        if (world == null || world.isClientSide()) return;
        boolean leftCanHit = canMartialContactTarget(left, right);
        boolean rightCanHit = canMartialContactTarget(right, left);
        if (!leftCanHit && !rightCanHit) return;

        faceEntity(left, right);
        faceEntity(right, left);
        if (leftCanHit) {
            applyClashDrawDamageAndKnockback(left, right);
            spawnGrabKnockbackFx(world, left, right);
        }
        if (rightCanHit) {
            applyClashDrawDamageAndKnockback(right, left);
            spawnGrabKnockbackFx(world, right, left);
        }
        playSound(world, left, SOUND_BEATDOWN_FINISH, 0.85f, 0.82f);
        playSound(world, right, SOUND_BEATDOWN_FINISH, 0.85f, 0.82f);
    }

    private static void applyClashDrawDamageAndKnockback(LivingEntity source, LivingEntity victim) {
        if (!canMartialContactTarget(source, victim)) return;
        CompoundTag data = source.getPersistentData();
        double damage = grabKnockbackPunchDamage(source);
        double knockback = grabKnockbackPunchKnockback(source);
        int beatdownLevel = Math.max(0, MartialSkills.getLevel(source, MartialSkills.Skill.BEATDOWN));
        damage *= 1.0 + 0.15 * beatdownLevel;
        knockback *= 1.0 + 0.10 * beatdownLevel;
        data.putDouble("Damage", damage);
        data.putDouble("knockback", knockback);
        data.putBoolean("attack", true);
        DamageFixProcedure.execute(source);
        hurtAsInternal(source, victim, (float) data.getDouble("Damage"));
        prepareForMartialLaunch(source, victim);
        applyThrowKnockbackFromLook(source, victim);
    }

    /** Unconditionally clears a victim's grab / beatdown Target_Lock flags (used when a clash ends). */
    public static void forceReleaseBeatdownVictim(LivingEntity victim) {
        if (victim == null) return;
        releaseMartialSuppression(victim, null);
        clearVictimGrabState(victim.getPersistentData());
        victim.setPose(Pose.STANDING);
        stopNamedEntityAnimation(victim.level(), victim);
        syncMartialIfNeeded(victim, true);
    }

    static void restorePostClashHostility(LivingEntity attacker, LivingEntity victim) {
        releaseMartialSuppression(attacker, victim);
        releaseMartialSuppression(victim, attacker);
    }

    /**
     * Freezes BOTH clash participants in place for the duration of a Beatdown_Clash so neither fighter can
     * reposition - the clash is a stationary power struggle. Each participant is pinned to the anchor
     * position captured on the first pin tick (teleport-back hard-locks even a player against client-side
     * movement, mirroring the grab Target_Lock), has its motion zeroed, is turned to face the opponent, and
     * gets a strong slow as a backup. Package-visible so {@link BeatdownClashSystem} drives it each tick.
     */
    static void lockClashParticipants(LivingEntity a, LivingEntity b) {
        pinClashFighter(a, b);
        pinClashFighter(b, a);
    }

    private static void pinClashFighter(LivingEntity self, LivingEntity opponent) {
        if (self == null || self.level().isClientSide() || !self.isAlive()) return;
        CompoundTag data = self.getPersistentData();
        if (!data.contains(KEY_CLASH_ANCHOR_X)) {
            data.putDouble(KEY_CLASH_ANCHOR_X, self.getX());
            data.putDouble(KEY_CLASH_ANCHOR_Y, self.getY());
            data.putDouble(KEY_CLASH_ANCHOR_Z, self.getZ());
        }
        if (opponent != null && opponent.isAlive()) {
            faceEntity(self, opponent);
        }
        self.setShiftKeyDown(false);
        self.setSprinting(false);
        self.setDeltaMovement(Vec3.ZERO);
        self.fallDistance = 0.0f;
        self.hasImpulse = true;
        self.hurtMarked = true;
        self.teleportTo(data.getDouble(KEY_CLASH_ANCHOR_X), data.getDouble(KEY_CLASH_ANCHOR_Y),
                data.getDouble(KEY_CLASH_ANCHOR_Z));
        if (self instanceof Mob mob) {
            if (opponent != null) {
                restoreMobTarget(mob, opponent);
            }
            mob.getNavigation().stop();
        }
        self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 9, false, false));
        // A clash is an ACTIVE two-way struggle, not a helpless victim state: clear the grab/beatdown STUN
        // from both NPC and player participants every tick so the offensive clash-exchange animation can
        // win over the base stunned/victim pose.
        self.removeEffect((MobEffect) JujutsucraftModMobEffects.STUN.get());
    }

    /** Clears the stored clash anchor so a future clash re-captures a fresh freeze position. */
    public static void clearClashAnchor(LivingEntity entity) {
        if (entity == null) return;
        CompoundTag data = entity.getPersistentData();
        data.remove(KEY_CLASH_ANCHOR_X);
        data.remove(KEY_CLASH_ANCHOR_Y);
        data.remove(KEY_CLASH_ANCHOR_Z);
    }




    private static boolean setAnimationAttribute(LivingEntity entity, Attribute attribute, double value) {
        if (entity == null || attribute == null || !entity.getAttributes().hasAttribute(attribute)) return false;
        entity.getAttribute(attribute).setBaseValue(value);
        return true;
    }

    private static String getChainAnimId(int hitCount) {
        return switch (hitCount % 3) {
            case 1 -> ANIM_JAB;
            case 2 -> ANIM_CROSS;
            default -> ANIM_HOOK;
        };
    }

    private static double getEntityRange(LivingEntity entity) {
        double range = ReturnEntitySizeProcedure.execute(entity);
        double weaponSize = GetWeaponSizeProcedure.execute(entity);
        double attackReach = GetReachProcedure.execute(entity);
        return range * range * Math.sqrt(weaponSize * attackReach);
    }

    private static void executeRangeAttack(LevelAccessor world, LivingEntity entity,
                                            double x, double y, double z, double range) {
        CompoundTag data = entity.getPersistentData();
        boolean oldInternal = data.getBoolean(KEY_INTERNAL_STRIKE);
        entity.getPersistentData().putDouble("Range", 2.0 * range);
        entity.getPersistentData().putDouble("effect", 5.0);
        entity.getPersistentData().putDouble("projectile_type", 1.0);
        entity.getPersistentData().putBoolean("attack", true);
        try {
            data.putBoolean(KEY_INTERNAL_STRIKE, true);
            RangeAttackProcedure.execute(world, x, y, z, entity);
        } finally {
            data.putBoolean(KEY_INTERNAL_STRIKE, oldInternal);
        }
    }

    private static void executeConfirmablePhysicalRangeAttack(LevelAccessor world, LivingEntity entity,
                                                              double x, double y, double z, double range) {
        CompoundTag data = entity.getPersistentData();
        boolean oldInternal = data.getBoolean(KEY_INTERNAL_STRIKE);
        entity.getPersistentData().putDouble("Range", 2.0 * range);
        entity.getPersistentData().putDouble("effect", 5.0);
        entity.getPersistentData().putDouble("projectile_type", 1.0);
        entity.getPersistentData().putBoolean("attack", true);
        try {
            data.putBoolean(KEY_INTERNAL_STRIKE, false);
            markPhysicalAttackStart(world, entity);
            RangeAttackProcedure.execute(world, x, y, z, entity);
        } finally {
            markPhysicalAttackEnd(entity);
            data.putBoolean(KEY_INTERNAL_STRIKE, oldInternal);
        }
    }

    private static String describeRangeShape(Entity attacker) {
        if (attacker == null) return "no_attacker";
        CompoundTag data = attacker.getPersistentData();
        return "attack=" + data.getBoolean("attack")
                + ",domain=" + data.getBoolean("DomainAttack")
                + ",projectile=" + data.getDouble("projectile_type")
                + ",effect=" + data.getDouble("effect")
                + ",pending=" + data.getBoolean(KEY_PENDING_PHYSICAL_ATTACK)
                + ",recent=" + isRecentPhysicalAttack(attacker)
                + ",consumed=" + data.getBoolean(KEY_PENDING_PHYSICAL_CONSUMED)
                + ",internal=" + data.getBoolean(KEY_INTERNAL_STRIKE);
    }

    private static boolean hurtAsInternal(LivingEntity attacker, LivingEntity target, float amount) {
        if (!canMartialContactTarget(attacker, target)) {
            return false;
        }
        CompoundTag data = attacker.getPersistentData();
        boolean oldInternal = data.getBoolean(KEY_INTERNAL_STRIKE);
        boolean damaged = false;
        try {
            data.putBoolean(KEY_INTERNAL_STRIKE, true);
            forceMartialLockedTargetPose(target);
            resetHurtCooldown(target);
            damaged = target.hurt(attacker.damageSources().generic(), amount);
            if (!target.getPersistentData().getBoolean(TARGET_GRABBED)
                    && !target.getPersistentData().getBoolean(TARGET_BEATDOWN_LOCKED)) {
                target.removeEffect((MobEffect) JujutsucraftModMobEffects.STUN.get());
            }
            forceMartialLockedTargetPose(target);
        } finally {
            data.putBoolean(KEY_INTERNAL_STRIKE, oldInternal);
        }
        return damaged;
    }

    private static void resetHurtCooldown(LivingEntity entity) {
        if (entity == null) return;
        entity.invulnerableTime = 0;
        entity.hurtTime = 0;
        entity.hurtDuration = 0;
    }

    /**
     * Spawns the OG EntityAttackStrike VFX entity with the given animation.
     * Mirrors the pattern from AttackWeakPunchProcedure.
     */
    private static void spawnStrikeVfx(LevelAccessor world, LivingEntity entity, String animId) {
        if (!(world instanceof ServerLevel serverLevel)) return;

        double range = getEntityRange(entity);
        double yaw = Math.toRadians(entity.getYRot() + 90.0f);
        double pitch = Math.toRadians(entity.getXRot());
        double dis = 2.5 * range;
        double xPos = entity.getX() + Math.cos(yaw) * Math.cos(pitch) * dis;
        double yPos = entity.getY() + entity.getBbHeight() * 0.75 + Math.sin(pitch) * -1.0 * dis;
        double zPos = entity.getZ() + Math.sin(yaw) * Math.cos(pitch) * dis;

        try {
            Entity vfx = JujutsucraftModEntities.ENTITY_ATTACK_STRIKE.get()
                    .create(serverLevel, null, null, BlockPos.containing(xPos, yPos, zPos),
                            MobSpawnType.MOB_SUMMONED, false, false);
            if (vfx != null) {
                vfx.setYRot(world.getRandom().nextFloat() * 360.0f);
                vfx.teleportTo(xPos, yPos, zPos);
                vfx.setYRot(entity.getYRot());
                vfx.setXRot(entity.getXRot());

                try {
                    java.lang.reflect.Method setTex = vfx.getClass().getMethod("setTexture", String.class);
                    setTex.invoke(vfx, "slash_white");
                } catch (Exception ignored) {}
                PlayAnimationEntity2Procedure.execute(vfx, animId);
                if (vfx instanceof LivingEntity livingVfx) {
                    if (livingVfx.getAttributes().hasAttribute(
                            (Attribute) JujutsucraftModAttributes.SIZE.get())) {
                        livingVfx.getAttribute(
                                (Attribute) JujutsucraftModAttributes.SIZE.get())
                                .setBaseValue(2.0 * range);
                    }
                }
                serverLevel.addFreshEntity(vfx);
            }
        } catch (Exception ignored) {}
    }

    private static void spawnStrikeVfxAtTarget(LevelAccessor world, LivingEntity attacker,
                                               LivingEntity target, String animId, double sizeMultiplier) {
        spawnStrikeVfxAtTarget(world, attacker, target, animId, sizeMultiplier, 0.0f, 0.0f, "slash_white");
    }

    private static void spawnStrikeVfxAtTarget(LevelAccessor world, LivingEntity attacker,
                                               LivingEntity target, String animId, double sizeMultiplier,
                                               float yawOffset, float pitchOffset, String texture) {
        Vec3 pos = target == null ? null : target.position().add(0, target.getBbHeight() * 0.55, 0);
        spawnStrikeVfxAtTarget(world, attacker, target, pos, animId, sizeMultiplier, yawOffset, pitchOffset, texture);
    }

    private static void spawnStrikeVfxAtTarget(LevelAccessor world, LivingEntity attacker,
                                               LivingEntity target, Vec3 pos, String animId, double sizeMultiplier,
                                               float yawOffset, float pitchOffset, String texture) {
        if (!(world instanceof ServerLevel serverLevel) || attacker == null || target == null) return;
        if (pos == null) {
            pos = target.position().add(0, target.getBbHeight() * 0.55, 0);
        }

        double size = Math.max(1.6, getEntityRange(attacker) * sizeMultiplier);
        try {
            Entity vfx = JujutsucraftModEntities.ENTITY_ATTACK_STRIKE.get()
                    .create(serverLevel, null, null, BlockPos.containing(pos.x, pos.y, pos.z),
                            MobSpawnType.MOB_SUMMONED, false, false);
            if (vfx != null) {
                vfx.teleportTo(pos.x, pos.y, pos.z);
                vfx.setYRot(attacker.getYRot() + yawOffset + world.getRandom().nextFloat() * 16.0f - 8.0f);
                vfx.setXRot(attacker.getXRot() * 0.25f + pitchOffset);

                try {
                    java.lang.reflect.Method setTex = vfx.getClass().getMethod("setTexture", String.class);
                    setTex.invoke(vfx, texture == null ? "slash_white" : texture);
                } catch (Exception ignored) {}
                PlayAnimationEntity2Procedure.execute(vfx, animId);
                if (vfx instanceof LivingEntity livingVfx) {
                    livingVfx.setYBodyRot(vfx.getYRot());
                    livingVfx.setYHeadRot(vfx.getYRot());
                    if (livingVfx.getAttributes().hasAttribute(
                            (Attribute) JujutsucraftModAttributes.SIZE.get())) {
                        livingVfx.getAttribute(
                                (Attribute) JujutsucraftModAttributes.SIZE.get())
                                .setBaseValue(size);
                    }
                }
                serverLevel.addFreshEntity(vfx);
            }
        } catch (Exception ignored) {}
    }

    /** Applies Flow Control cooldown trimming after a finisher resolves. */
    private static void applyCooldownTrim(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        double fraction = Math.min(0.5, Math.max(0.0, MartialSkills.cooldownTrimFraction(entity)));
        if (fraction <= 0.0) return;
        trimCooldownEffect(entity, (MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get(), fraction);
        trimCooldownEffect(entity, (MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME.get(), fraction);
        if (entity instanceof ServerPlayer player) {
            ModNetworking.sendCooldownSync(player);
        }
    }

    private static void trimCooldownEffect(LivingEntity entity, MobEffect effect, double fraction) {
        if (effect == null || !entity.hasEffect(effect)) return;
        MobEffectInstance current = entity.getEffect(effect);
        if (current == null) return;
        int duration = current.getDuration();
        int trimmed = (int)Math.floor((double)duration * (1.0 - fraction));
        entity.removeEffect(effect);
        if (trimmed > 2) {
            entity.addEffect(new MobEffectInstance(effect, trimmed, current.getAmplifier(), false, false));
        }
    }

    private static void restoreFlowControlCursedEnergy(LivingEntity entity, double hitMultiplier) {
        double fraction = MartialSkills.cePerComboHitFraction(entity) * Math.max(0.0, hitMultiplier);
        if (fraction <= 0.0 || !(entity instanceof Player player) || entity.level().isClientSide()) return;
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            double max = Math.max(0.0, vars.PlayerCursePowerMAX);
            if (max <= 0.0) {
                return;
            }
            double amount = max * fraction;
            double next = Math.min(max, vars.PlayerCursePower + amount);
            if (next > vars.PlayerCursePower) {
                vars.PlayerCursePower = next;
                vars.syncPlayerVariables(entity);
            }
        });
    }

    private static void syncMartialIfNeeded(LivingEntity entity, boolean immediate) {
        if (!(entity instanceof ServerPlayer player)) return;
        CompoundTag data = entity.getPersistentData();
        long now = player.tickCount;
        if (!immediate && now - data.getLong(KEY_LAST_SYNC_TICK) < 4L) return;
        data.putLong(KEY_LAST_SYNC_TICK, now);
        ModNetworking.sendMartialSync(player);
    }

    private static void playSound(LevelAccessor world, LivingEntity entity,
                                   String soundId, float volume, float pitch) {
        if (!(world instanceof ServerLevel)) return;
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(soundId));
        if (sound != null) {
            ((ServerLevel) world).playSound(null,
                    BlockPos.containing(entity.getX(), entity.getY(), entity.getZ()),
                    sound, SoundSource.NEUTRAL, volume, pitch);
        }
    }
}
