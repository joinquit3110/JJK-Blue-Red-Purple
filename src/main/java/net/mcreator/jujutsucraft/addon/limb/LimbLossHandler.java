package net.mcreator.jujutsucraft.addon.limb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.mcreator.jujutsucraft.addon.limb.LimbData;
import net.mcreator.jujutsucraft.addon.limb.LimbGameplayHandler;
import net.mcreator.jujutsucraft.addon.limb.LimbParticles;
import net.mcreator.jujutsucraft.addon.limb.LimbSounds;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbSyncPacket;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.mcreator.jujutsucraft.addon.limb.SeveredLimbEntity;
import net.mcreator.jujutsucraft.addon.yuta.YutaCopyStore;
import net.mcreator.jujutsucraft.addon.yuta.YutaFakePlayerEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Central server-side handler for limb severing, regeneration, and sync events.
 *
 * <p>This class decides when incoming damage is severe enough to attempt a sever, chooses which limb
 * to remove, applies the resulting gameplay effects, drives reverse cursed technique regeneration,
 * and ensures clients tracking the entity receive updated limb state.</p>
 */
@Mod.EventBusSubscriber(modid="jjkblueredpurple")
public class LimbLossHandler {
    /** Shared random source for sever rolls, limb selection, and throw variance. */
    private static final Random RNG = new Random();
    /** Last observed health per entity, used to catch direct setHealth healing paths. */
    private static final Map<UUID, Float> LAST_HEALTH = new ConcurrentHashMap<UUID, Float>();
    /** Recent Forge heal-event ticks, used to avoid double-counting the same heal as a health gain. */
    private static final Map<UUID, Integer> HEAL_EVENT_TICKS = new ConcurrentHashMap<UUID, Integer>();
    /** Persistent timestamp marker set when another entity applies output RCT to this entity. */
    private static final String KEY_EXTERNAL_RCT_HEAL_UNTIL = "jjkbrp_external_rct_heal_until";
    /** Grace window covering the base mod's 2-tick output RCT pulses and packet/server timing jitter. */
    private static final int EXTERNAL_RCT_LIMB_MARK_TICKS = 12;
    /** Minimum reversing progress that is visibly non-zero across player and NPC render paths. */
    private static final float ACTIVE_RCT_SEVER_START_PROGRESS = 0.08f;

    // ===== DAMAGE-TRIGGERED LIMB LOSS =====

    /**
     * Evaluates player damage events to decide whether a limb sever should occur.
     *
     * @param event incoming damage event after armor and mitigation have been applied
     */
    @SubscribeEvent(priority=EventPriority.LOW)
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof YutaFakePlayerEntity fake) {
            if (!AddonGameRules.yutaFakePlayer(fake.level())) {
                return;
            }
            event.setAmount(Math.min(event.getAmount(), 40.0f));
            if (fake.getHealth() - event.getAmount() < 40.0f) {
                fake.setHealth(Math.min(fake.getMaxHealth(), 200.0f));
            }
            LimbLossHandler.handleFakePlayerHit(fake, event.getSource());
            return;
        }
        if (!AddonGameRules.limbSevering(entity)) {
            return;
        }
        if (!(entity instanceof Player) && !AddonGameRules.limbNpcSevering(entity)) {
            return;
        }
        if (!JjcNpcLimbAllowlist.canLoseLimbs(entity)) {
            return;
        }
        float actualDamage = event.getAmount();
        float currentHp = entity.getHealth();
        float maxHp = entity.getMaxHealth();
        if (maxHp <= 0.0f) {
            return;
        }
        LimbCapabilityProvider.get(entity).ifPresent(data -> {
            if (data.getSeverCooldownTicks() > 0) {
                // A short cooldown prevents one burst of damage from severing multiple limbs at once.
                return;
            }
            float hpAfter = currentHp - actualDamage;
            boolean highSever = LimbLossHandler.isHighSeverSource(event.getSource());
            boolean npc = !(entity instanceof Player);
            float hpRatio = currentHp / maxHp;
            float hpAfterRatio = hpAfter / maxHp;
            float lowHpThreshold = 0.25f;
            float meaningfulDamage = npc ? Math.max(5.0f, maxHp * 0.05f) : Math.max(4.0f, maxHp * 0.04f);
            float bigDamageFloor = npc ? Math.max(8.0f, maxHp * 0.1f) : Math.max(6.0f, maxHp * 0.08f);
            float cutDamageFloor = npc ? Math.max(6.0f, maxHp * 0.07f) : Math.max(5.0f, maxHp * 0.06f);
            boolean bigHit = actualDamage >= bigDamageFloor
                    && (actualDamage >= currentHp * 0.3f || actualDamage >= maxHp * (npc ? 0.13f : 0.12f));
            boolean wasLowHp = hpRatio < lowHpThreshold && actualDamage >= meaningfulDamage;
            boolean dropsToLowHp = hpAfter > 0.0f && hpAfterRatio < lowHpThreshold
                    && actualDamage >= Math.max(meaningfulDamage, maxHp * 0.06f);
            boolean lethalHit = hpAfter <= 0.0f && actualDamage >= Math.min(meaningfulDamage, Math.max(2.0f, maxHp * 0.025f));
            // Clean cutting sources increase the chance, but they no longer bypass damage/HP gates.
            boolean severeCut = highSever && actualDamage >= cutDamageFloor
                    && (actualDamage >= currentHp * 0.2f || wasLowHp || dropsToLowHp || lethalHit);
            if (!(bigHit || wasLowHp || dropsToLowHp || lethalHit || severeCut)) {
                return;
            }
            float chance = 0.0f;
            if (bigHit) {
                chance += (npc ? 0.2f : 0.22f) + actualDamage / maxHp * (npc ? 0.24f : 0.28f);
            }
            if (dropsToLowHp) {
                chance += (npc ? 0.16f : 0.18f) + (1.0f - hpAfterRatio) * (npc ? 0.2f : 0.22f);
            }
            if (wasLowHp) {
                chance += npc ? 0.1f : 0.12f;
            }
            if (lethalHit) {
                chance += npc ? 0.12f : 0.13f;
            }
            if (severeCut) {
                chance += (npc ? 0.12f : 0.14f) + Math.min(npc ? 0.22f : 0.24f, actualDamage / maxHp * (npc ? 0.38f : 0.42f));
            }
            // The sever chance is capped so even huge hits do not shred every NPC instantly.
            chance = Math.min(chance, npc ? 0.68f : 0.8f);
            if (severeCut) {
                // Blades/weapons, Sukuna Cleave & Dismantle, and domain sure-hits are far more likely to sever.
                chance *= AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_SEVER_SPECIAL_MULTIPLIER_PERCENT, 300);
                chance = Math.min(chance, npc ? 0.85f : 0.92f);
            }
            chance *= AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_SEVER_CHANCE_PERCENT, 100);
            if (entity instanceof ServerPlayer) {
                ServerPlayer sp = (ServerPlayer)entity;
                boolean hasRCTSkill = LimbLossHandler.hasRCTAdvancement(sp);
                if (!hasRCTSkill) {
                    // Cutting sources should still feel dangerous before RCT unlock, but ordinary trauma stays rare.
                    chance *= severeCut ? 0.5f : 0.2f;
                }
            }
            if (LimbLossHandler.isHeavenlyRestriction(entity)) {
                chance *= AddonGameRules.percentFloat(entity, npc ? AddonGameRules.LIMB_HR_NPC_SEVER_CHANCE_PERCENT : AddonGameRules.LIMB_HR_PLAYER_SEVER_CHANCE_PERCENT, npc ? 4 : 12);
            }
            if (RNG.nextFloat() > chance) {
                return;
            }
            LimbType toSever = LimbLossHandler.pickLimbToSever(data, entity);
            if (toSever == null) {
                return;
            }
            LimbLossHandler.severLimb(entity, data, toSever, event.getSource());
        });
    }

    private static void handleFakePlayerHit(YutaFakePlayerEntity fake, DamageSource source) {
        double technique = fake.getPersistentData().getDouble("PlayerCurseTechnique");
        boolean rctMode = fake.getPersistentData().getBoolean(YutaFakePlayerEntity.KEY_RCT);
        int nextHit = fake.getPersistentData().getInt(YutaFakePlayerEntity.KEY_HIT_COUNT) + 1;
        fake.getPersistentData().putInt(YutaFakePlayerEntity.KEY_HIT_COUNT, nextHit);
        if (rctMode && nextHit % 2 == 0) {
            YutaCopyStore.onLimbRegrown(fake, LimbType.RIGHT_ARM.getSerializedName());
            return;
        }
        YutaCopyStore.spawnLimbCopyItem(fake, LimbType.RIGHT_ARM.getSerializedName(), technique, 0.0D, true, false);
        fake.getPersistentData().putBoolean("jjkaddon_fake_source", true);
    }

    // ===== LIMB SELECTION =====

    /**
     * Chooses which limb should be severed next.
     *
     * <p>The selection prioritizes arms over legs. Damage never auto-selects the head or body; once
     * both arms and both legs are already gone, further damage stops producing new sever events.</p>
     *
     * @param data current limb capability data
     * @param entity victim being evaluated
     * @return selected limb to sever, or {@code null} when nothing valid remains
     */
    private static LimbType pickLimbToSever(LimbData data, LivingEntity entity) {
        ArrayList<LimbType> candidates = new ArrayList<LimbType>();
        for (LimbType type : LimbType.values()) {
            // Head/body are command/explicit-only; normal damage can only remove arms and legs.
            if (type == LimbType.HEAD || type == LimbType.BODY || data.getState(type) != LimbState.INTACT) continue;
            candidates.add(type);
        }
        if (candidates.isEmpty()) {
            return null;
        }
        List<LimbType> arms = candidates.stream().filter(LimbType::isArm).toList();
        List<LimbType> legs = candidates.stream().filter(LimbType::isLeg).toList();
        float roll = RNG.nextFloat();
        if (!arms.isEmpty() && roll < 0.5f) {
            return arms.get(RNG.nextInt(arms.size()));
        }
        if (!legs.isEmpty() && roll < 0.85f) {
            return legs.get(RNG.nextInt(legs.size()));
        }
        // Remaining cases fall back to a shuffled intact-limb list for variety.
        Collections.shuffle(candidates, RNG);
        return (LimbType)((Object)candidates.get(0));
    }

    // ===== SEVER EXECUTION =====

    /**
     * Applies the effects of severing one limb.
     *
     * @param entity entity losing the limb
     * @param data mutable limb capability data for that entity
     * @param type limb being severed
     * @param source damage source that caused the sever, used for directional blood spray when available
     */
    public static void severLimb(LivingEntity entity, LimbData data, LimbType type, DamageSource source) {
        ServerPlayer sp;
        if (entity == null || data == null || !AddonGameRules.limbSevering(entity)) {
            return;
        }
        if (!JjcNpcLimbAllowlist.canLoseLimbs(entity)) {
            return;
        }
        boolean hasRCT = entity.hasEffect((MobEffect)JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        boolean activeRctRegrowth = hasRCT
                && LimbLossHandler.canUseActiveRctRegrow(entity, LimbLossHandler.hasRecentExternalRctHealing(entity));
        if (entity instanceof ServerPlayer) {
            sp = (ServerPlayer)entity;
            String[] words = type.getSerializedName().split("_");
            StringBuilder name = new StringBuilder();
            for (String w : words) {
                if (name.length() > 0) {
                    name.append(' ');
                }
                name.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
            // Display a compact on-screen warning naming the lost limb.
            sp.displayClientMessage((Component)Component.literal((String)("\u00a7c\u2620 " + String.valueOf(name) + "!")), true);
        }
        if (type == LimbType.HEAD || type == LimbType.BODY) {
            if (!hasRCT) {
                // Losing the head or torso without active RCT is immediately fatal.
                data.setState(type, LimbState.SEVERED);
                if (type == LimbType.HEAD) {
                    LimbSounds.playHeadSeverSound(entity);
                } else {
                    LimbSounds.playSeverSound(entity);
                }
                LimbParticles.spawnSeverBloodBurst(entity, type);
                if (AddonGameRules.limbDrops(entity)) {
                    LimbLossHandler.spawnSeveredLimbEntity(entity, type);
                }
                entity.setHealth(0.0f);
                data.setSeverCooldownTicks(AddonGameRules.nonNegativeInt(entity, AddonGameRules.LIMB_SEVER_COOLDOWN_TICKS, 40));
                data.setBloodDripTicks(AddonGameRules.nonNegativeInt(entity, AddonGameRules.LIMB_BLOOD_DRIP_TICKS, 200));
                LimbSyncPacket.sendToTrackingPlayers(entity, data);
                return;
            }
            // With RCT active, the head/torso enters the reversing phase and starts partway restored.
            data.setState(type, LimbState.REVERSING);
            data.setRegenProgress(type, 0.3f);
            if (type == LimbType.HEAD) {
                LimbSounds.playHeadSeverSound(entity);
            } else {
                LimbSounds.playSeverSound(entity);
            }
        } else {
            if (activeRctRegrowth) {
                data.setState(type, LimbState.REVERSING);
                data.setRegenProgress(type, ACTIVE_RCT_SEVER_START_PROGRESS);
                LimbSounds.playRegenStartSound(entity);
            } else {
                data.setState(type, LimbState.SEVERED);
            }
        }
        // Standard sever aftermath uses a 40-tick sever cooldown and 200 ticks of blood dripping.
        data.setSeverCooldownTicks(AddonGameRules.nonNegativeInt(entity, AddonGameRules.LIMB_SEVER_COOLDOWN_TICKS, 40));
        data.setBloodDripTicks(AddonGameRules.nonNegativeInt(entity, AddonGameRules.LIMB_BLOOD_DRIP_TICKS, 200));
        LimbGameplayHandler.enforceEquipmentForMissingLimbs(entity, data);
        LimbSounds.playSeverSound(entity);
        LimbParticles.spawnSeverBloodBurst(entity, type);
        if (source != null && source.getDirectEntity() != null) {
            // Spray blood away from the attacker or projectile impact point for directional feedback.
            Vec3 dir = entity.position().subtract(source.getDirectEntity().position()).normalize();
            LimbParticles.spawnBloodSpray(entity, type, dir);
        }
        SeveredLimbEntity detached = AddonGameRules.limbDrops(entity) ? LimbLossHandler.spawnSeveredLimbEntity(entity, type) : null;
        if (entity instanceof ServerPlayer && detached != null && AddonGameRules.yutaLimbCopy(entity)) {
            YutaCopyStore.attachPlayerLimbCopyData(entity, type.getSerializedName(), detached);
        } else if (detached != null && AddonGameRules.yutaLimbCopy(entity)) {
            YutaCopyStore.attachNpcLimbCopyData(entity, type.getSerializedName(), detached);
        }
        if (AddonGameRules.limbDebuffs(entity)) {
            LimbGameplayHandler.applyLimbDebuffs(entity, data);
        }
        LimbSyncPacket.sendToTrackingPlayers(entity, data);
        if (entity instanceof ServerPlayer) {
            sp = (ServerPlayer)entity;
            // Also send to the victim directly so self-view render state updates immediately.
            LimbSyncPacket.sendToPlayer(sp, entity, data);
        }
    }

    /**
     * Spawns the detached severed limb entity with a small outward toss.
     *
     * @param owner entity that lost the limb
     * @param type limb that should be represented by the detached entity
     */
    private static SeveredLimbEntity spawnSeveredLimbEntity(LivingEntity owner, LimbType type) {
        Level level = owner.level();
        if (!(level instanceof ServerLevel)) {
            return null;
        }
        ServerLevel serverLevel = (ServerLevel)level;
        Vec3 offset = LimbParticles.getLimbOffset(owner, type);
        SeveredLimbEntity limbEntity = new SeveredLimbEntity((Level)serverLevel, owner, type);
        double spawnY = Math.max(owner.getY() + 0.12, owner.getY() + offset.y);
        limbEntity.moveTo(owner.getX() + offset.x, spawnY, owner.getZ() + offset.z);
        // Keep the toss readable and physical; high random velocity made limbs clip and fly unnaturally.
        double throwX = owner.level().getRandom().nextGaussian() * 0.06;
        double throwY = 0.08 + owner.level().getRandom().nextDouble() * 0.05;
        double throwZ = owner.level().getRandom().nextGaussian() * 0.06;
        limbEntity.setDeltaMovement(throwX, throwY, throwZ);
        serverLevel.addFreshEntity((Entity)limbEntity);
        return limbEntity;
    }

    // ===== TICK PROCESSING =====

    /**
     * Ticks cooldowns, blood drips, and regeneration for living entities with limb data.
     *
     * @param event living tick event
     */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (!entity.isAlive() || entity.isRemoved()) {
            LAST_HEALTH.remove(entity.getUUID());
            HEAL_EVENT_TICKS.remove(entity.getUUID());
            entity.getPersistentData().remove(KEY_EXTERNAL_RCT_HEAL_UNTIL);
            return;
        }
        if (!(entity instanceof Player) && !JjcNpcLimbAllowlist.isAllowedNpc(entity)) {
            if (JjcNpcLimbAllowlist.isJjcNpc(entity) && entity.tickCount % 20 == 0) {
                LimbLossHandler.clearUnsupportedNpcLimbState(entity);
            }
            return;
        }
        float healthGain = LimbLossHandler.updateObservedHealth(entity);
        if (!AddonGameRules.limbSystem(entity)) {
            if (entity.tickCount % 20 == 0) {
                LimbCapabilityProvider.get(entity).ifPresent(data -> {
                    if (!data.hasSeveredLimbs()) {
                        return;
                    }
                    LimbSyncPacket.sendToTrackingPlayers(entity, data);
                    if (entity instanceof ServerPlayer sp) {
                        LimbSyncPacket.sendToPlayer(sp, entity, data);
                    }
                });
            }
            return;
        }
        LimbCapabilityProvider.get(entity).ifPresent(data -> {
            if (!data.hasSeveredLimbs() && data.getBloodDripTicks() <= 0) {
                return;
            }
            data.tickCooldown();
            boolean externalRct = LimbLossHandler.hasRecentExternalRctHealing(entity);
            if (healthGain > 0.0f && LimbLossHandler.canRegrowFromHealing(entity, externalRct) && !LimbLossHandler.hadRecentHealEvent(entity)) {
                LimbLossHandler.advanceRegenerationFromHealing(entity, data, healthGain, externalRct);
            }
            if (entity.tickCount % 4 == 0) {
                for (LimbType type : LimbType.values()) {
                    LimbState state = data.getState(type);
                    if (state == LimbState.SEVERED) {
                        LimbParticles.spawnBloodDrip(entity, type);
                        continue;
                    }
                    // Reversing limbs drip less often than fully severed limbs.
                    if (state != LimbState.REVERSING || entity.tickCount % 8 != 0) continue;
                    LimbParticles.spawnBloodDrip(entity, type);
                }
            }
            LimbLossHandler.tickRegeneration(entity, data);
        });
    }

    /**
     * Uses Forge healing events to restore missing limbs when an entity receives normal healing.
     *
     * @param event healing event for any living entity
     */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide || event.getAmount() <= 0.0f) {
            return;
        }
        if (!JjcNpcLimbAllowlist.canLoseLimbs(entity)) {
            return;
        }
        HEAL_EVENT_TICKS.put(entity.getUUID(), entity.tickCount);
        boolean externalRct = LimbLossHandler.hasRecentExternalRctHealing(entity);
        if (!LimbLossHandler.canRegrowFromHealing(entity, externalRct)) {
            return;
        }
        LimbCapabilityProvider.get(entity).ifPresent(data -> LimbLossHandler.advanceRegenerationFromHealing(entity, data, event.getAmount(), externalRct));
    }

    private static float updateObservedHealth(LivingEntity entity) {
        UUID id = entity.getUUID();
        float current = entity.getHealth();
        Float previous = LAST_HEALTH.put(id, Float.valueOf(current));
        Integer healTick = HEAL_EVENT_TICKS.get(id);
        if (healTick != null && entity.tickCount - healTick.intValue() > 40) {
            HEAL_EVENT_TICKS.remove(id);
        }
        if (previous == null) {
            return 0.0f;
        }
        return Math.max(0.0f, current - previous.floatValue());
    }

    private static boolean hadRecentHealEvent(LivingEntity entity) {
        Integer healTick = HEAL_EVENT_TICKS.get(entity.getUUID());
        return healTick != null && entity.tickCount - healTick.intValue() <= 1;
    }

    public static void markExternalRctHealing(LivingEntity target, Entity healer) {
        if (target == null || healer == null || target == healer || target.level().isClientSide) {
            return;
        }
        if (!target.isAlive() || target.isDeadOrDying() || target.isRemoved()) {
            return;
        }
        if (!AddonGameRules.limbExternalRctRegrow(target) || !JjcNpcLimbAllowlist.canLoseLimbs(target)
                || (!(target instanceof Player) && JjcNpcLimbAllowlist.isCurseLike(target))) {
            return;
        }
        long until = target.level().getGameTime() + AddonGameRules.positiveInt(target, AddonGameRules.LIMB_EXTERNAL_RCT_MARK_TICKS, EXTERNAL_RCT_LIMB_MARK_TICKS);
        target.getPersistentData().putLong(KEY_EXTERNAL_RCT_HEAL_UNTIL, until);
    }

    private static boolean hasRecentExternalRctHealing(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        if (!data.contains(KEY_EXTERNAL_RCT_HEAL_UNTIL)) {
            return false;
        }
        long until = data.getLong(KEY_EXTERNAL_RCT_HEAL_UNTIL);
        long now = entity.level().getGameTime();
        if (until >= now) {
            return true;
        }
        data.remove(KEY_EXTERNAL_RCT_HEAL_UNTIL);
        return false;
    }

    private static boolean canUseNormalHealingRegrow(LivingEntity entity) {
        return entity != null
                && !(entity instanceof Player)
                && JjcNpcLimbAllowlist.isAllowedNpc(entity)
                && (!AddonGameRules.limbHrSelfRegrowBlock(entity) || !LimbLossHandler.isHeavenlyRestriction(entity))
                && AddonGameRules.limbHealRegrow(entity);
    }

    private static boolean canRegrowFromHealing(LivingEntity entity, boolean externalRct) {
        if (entity == null || !AddonGameRules.limbSystem(entity) || !AddonGameRules.limbHealRegrow(entity)) {
            return false;
        }
        if (LimbLossHandler.isCurseRctRegrowBlocked(entity)) {
            return false;
        }
        if (externalRct) {
            return AddonGameRules.limbExternalRctRegrow(entity) && JjcNpcLimbAllowlist.canLoseLimbs(entity)
                    && (!AddonGameRules.limbCurseRctRegrowBlock(entity) || entity instanceof Player || !JjcNpcLimbAllowlist.isCurseLike(entity));
        }
        return LimbLossHandler.canUseNormalHealingRegrow(entity);
    }

    private static boolean canUseActiveRctRegrow(LivingEntity entity, boolean externalRct) {
        if (entity == null || !AddonGameRules.limbRegeneration(entity)) {
            return false;
        }
        if (!JjcNpcLimbAllowlist.canLoseLimbs(entity) || LimbLossHandler.isCurseRctRegrowBlocked(entity)) {
            return false;
        }
        if (externalRct) {
            return AddonGameRules.limbExternalRctRegrow(entity);
        }
        return !AddonGameRules.limbHrSelfRegrowBlock(entity) || !LimbLossHandler.isHeavenlyRestriction(entity);
    }

    private static boolean isCurseRctRegrowBlocked(LivingEntity entity) {
        return entity != null
                && !(entity instanceof Player)
                && AddonGameRules.limbCurseRctRegrowBlock(entity)
                && JjcNpcLimbAllowlist.isCurseLike(entity)
                && entity.hasEffect((MobEffect)JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
    }

    static List<LimbType> regenerationTargets(LimbData data, boolean canStartSevered) {
        ArrayList<LimbType> targets = new ArrayList<LimbType>();
        if (data == null) {
            return targets;
        }
        for (LimbType type : LimbType.values()) {
            LimbState state = data.getState(type);
            if (state == LimbState.REVERSING || canStartSevered && state == LimbState.SEVERED) {
                targets.add(type);
            }
        }
        return targets;
    }

    private static void advanceRegenerationFromHealing(LivingEntity entity, LimbData data, float healAmount, boolean externalRct) {
        if (entity == null || data == null || healAmount <= 0.0f || !LimbLossHandler.canRegrowFromHealing(entity, externalRct)) {
            return;
        }
        if (!entity.isAlive() || entity.isDeadOrDying() || entity.isRemoved() || entity.getHealth() <= 0.0f || !data.hasSeveredLimbs()) {
            return;
        }
        float maxHp = Math.max(1.0f, entity.getMaxHealth());
        float regenGain = Math.max(0.01f, healAmount / maxHp * 0.35f);
        regenGain *= AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_HEAL_REGEN_PERCENT, 100);
        regenGain *= LimbLossHandler.limbRegenSpeedMultiplier(entity);
        if (regenGain <= 0.0f) {
            return;
        }
        List<LimbType> targets = LimbLossHandler.regenerationTargets(data, true);
        if (targets.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (LimbType type : targets) {
            LimbState state = data.getState(type);
            if (state == LimbState.SEVERED) {
                data.setState(type, LimbState.REVERSING);
                data.setRegenProgress(type, 0.0f);
                LimbSounds.playRegenStartSound(entity);
                state = LimbState.REVERSING;
                changed = true;
            }
            if (state == LimbState.REVERSING) {
                float progress = data.getRegenProgress(type) + regenGain;
                data.setRegenProgress(type, progress);
                LimbParticles.spawnRegenParticles(entity, type, progress);
                if (progress >= 1.0f) {
                    data.setState(type, LimbState.INTACT);
                    data.setRegenProgress(type, 0.0f);
                    YutaCopyStore.onLimbRegrown(entity, type.getSerializedName());
                    LimbGameplayHandler.restoreEquipmentForRegrownLimb(entity, type);
                    LimbSounds.playRegenCompleteSound(entity);
                    LimbParticles.spawnRegenCompleteBurst(entity, type);
                }
                changed = true;
            }
        }
        if (changed) {
            LimbGameplayHandler.refreshDebuffs(entity, data);
            LimbLossHandler.syncLimbData(entity, data);
        }
    }

    private static void syncLimbData(LivingEntity entity, LimbData data) {
        LimbSyncPacket.sendToTrackingPlayers(entity, data);
        if (entity instanceof ServerPlayer sp) {
            LimbSyncPacket.sendToPlayer(sp, entity, data);
        }
    }

    private static void clearUnsupportedNpcLimbState(LivingEntity entity) {
        LimbCapabilityProvider.get(entity).ifPresent(data -> {
            if (!data.hasSeveredLimbs() && data.getSeverCooldownTicks() <= 0 && data.getBloodDripTicks() <= 0) {
                return;
            }
            for (LimbType type : LimbType.values()) {
                data.setState(type, LimbState.INTACT);
                data.setRegenProgress(type, 0.0f);
            }
            data.setSeverCooldownTicks(0);
            data.setBloodDripTicks(0);
            LimbGameplayHandler.restoreEquipmentForAvailableArms(entity, data);
            LimbGameplayHandler.removeAllModifiers(entity);
            LimbLossHandler.syncLimbData(entity, data);
        });
    }

    /**
     * Advances reverse cursed technique limb restoration.
     *
     * <p>Normal regeneration progresses by {@code 0.02f} per tick. While the entity is in the Zone,
     * the rate doubles to {@code 0.04f} and an additional point of health is restored every 10 ticks.</p>
     *
     * @param entity entity being regenerated
     * @param data mutable limb capability data
     */
    private static void tickRegeneration(LivingEntity entity, LimbData data) {
        float maxHp;
        float regenRate;
        if (entity == null) {
            return;
        }
        if (!AddonGameRules.limbRegeneration(entity)) {
            return;
        }
        if (!entity.isAlive() || entity.isDeadOrDying() || entity.isRemoved() || entity.getHealth() <= 0.0f) {
            return;
        }
        boolean hasRCT = entity.hasEffect((MobEffect)JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        boolean externalRct = LimbLossHandler.hasRecentExternalRctHealing(entity);
        boolean activeRctCanRegrow = hasRCT && LimbLossHandler.canUseActiveRctRegrow(entity, externalRct);
        boolean npcContinuation = !hasRCT && !(entity instanceof Player) && JjcNpcLimbAllowlist.isAllowedNpc(entity)
                && LimbLossHandler.canUseNormalHealingRegrow(entity) && data.hasReversingLimbs();
        if (!activeRctCanRegrow && !npcContinuation) {
            return;
        }
        boolean inZone = entity.hasEffect((MobEffect)JujutsucraftModMobEffects.ZONE.get());
        if (activeRctCanRegrow) {
            regenRate = (inZone ? 0.04f : 0.02f) * AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_REGEN_RATE_PERCENT, 100) * LimbLossHandler.limbRegenSpeedMultiplier(entity);
        } else {
            regenRate = 0.01f * AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_HEAL_REGEN_PERCENT, 100) * LimbLossHandler.limbRegenSpeedMultiplier(entity);
        }
        if (activeRctCanRegrow && inZone) {
            regenRate *= AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_ZONE_REGEN_PERCENT, 100);
        }
        if (activeRctCanRegrow && inZone && entity.tickCount % 10 == 0 && (maxHp = entity.getMaxHealth()) > 0.0f) {
            // Zone grants both faster limb restoration and a small periodic health refill.
            entity.setHealth(Math.min(maxHp, entity.getHealth() + AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_ZONE_REGEN_PERCENT, 100)));
        }
        boolean changed = false;
        List<LimbType> targets = LimbLossHandler.regenerationTargets(data, activeRctCanRegrow);
        if (targets.isEmpty()) {
            return;
        }
        boolean advanced = false;
        for (LimbType type : targets) {
            LimbState state = data.getState(type);
            if (state == LimbState.SEVERED) {
                if (!activeRctCanRegrow) {
                    continue;
                }
                data.setState(type, LimbState.REVERSING);
                data.setRegenProgress(type, Math.max(ACTIVE_RCT_SEVER_START_PROGRESS, regenRate));
                LimbSounds.playRegenStartSound(entity);
                state = LimbState.REVERSING;
                changed = true;
            }
            if (state != LimbState.REVERSING) {
                continue;
            }
            float progress = data.getRegenProgress(type) + regenRate;
            data.setRegenProgress(type, progress);
            LimbParticles.spawnRegenParticles(entity, type, progress);
            advanced = true;
            if (progress >= 1.0f) {
                data.setState(type, LimbState.INTACT);
                data.setRegenProgress(type, 0.0f);
                YutaCopyStore.onLimbRegrown(entity, type.getSerializedName());
                LimbGameplayHandler.restoreEquipmentForRegrownLimb(entity, type);
                LimbSounds.playRegenCompleteSound(entity);
                LimbParticles.spawnRegenCompleteBurst(entity, type);
            }
            changed = true;
        }
        if (advanced && entity.tickCount % 10 == 0) {
            LimbSounds.playRegenPulseSound(entity);
        }
        if (changed) {
            LimbGameplayHandler.refreshDebuffs(entity, data);
            LimbSyncPacket.sendToTrackingPlayers(entity, data);
            if (entity instanceof ServerPlayer) {
                ServerPlayer sp = (ServerPlayer)entity;
                LimbSyncPacket.sendToPlayer(sp, entity, data);
            }
        }
    }

    private static float limbRegenSpeedMultiplier(LivingEntity entity) {
        if (entity != null && !(entity instanceof Player) && JjcNpcLimbAllowlist.isAllowedNpc(entity)) {
            return AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_NPC_REGEN_RATE_PERCENT, 200);
        }
        return 1.0f;
    }

    // ===== TRACKING AND LOGIN SYNC =====

    /**
     * Sends limb data to a server player when they begin tracking a target.
     *
     * @param event Forge tracking event
     */
    @SubscribeEvent
    public static void onPlayerStartTracking(PlayerEvent.StartTracking event) {
        Entity entity = event.getTarget();
        if (!(entity instanceof LivingEntity)) {
            return;
        }
        LivingEntity target = (LivingEntity)entity;
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer sp = (ServerPlayer)player;
        LimbCapabilityProvider.get(target).ifPresent(data -> {
            LimbSyncPacket.sendToPlayer(sp, target, data);
        });
    }

    /**
     * Resends the player's limb state and near-death cooldown data on login.
     *
     * @param event Forge login event
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer sp = (ServerPlayer)player;
        if (!AddonGameRules.limbSystem(sp)) {
            LimbCapabilityProvider.get((LivingEntity)sp).ifPresent(data -> LimbSyncPacket.sendToPlayer(sp, (LivingEntity)sp, data));
            ModNetworking.sendNearDeathCdSync(sp);
            return;
        }
        LimbCapabilityProvider.get((LivingEntity)sp).ifPresent(data -> {
            LimbSyncPacket.sendToPlayer(sp, (LivingEntity)sp, data);
            if (data.hasSeveredLimbs()) {
                LimbSyncPacket.sendToTrackingPlayers((LivingEntity)sp, data);
            }
        });
        ModNetworking.sendNearDeathCdSync(sp);
    }

    /**
     * Resends the player's limb state after changing dimension so the client cache stays current.
     *
     * @param event Forge dimension change event
     */
    @SubscribeEvent
    public static void onPlayerChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer sp = (ServerPlayer)player;
        if (!AddonGameRules.limbSystem(sp)) {
            LimbCapabilityProvider.get((LivingEntity)sp).ifPresent(data -> {
                LimbSyncPacket.sendToPlayer(sp, (LivingEntity)sp, data);
                if (data.hasSeveredLimbs()) {
                    LimbSyncPacket.sendToTrackingPlayers((LivingEntity)sp, data);
                }
            });
            return;
        }
        LimbCapabilityProvider.get((LivingEntity)sp).ifPresent(data -> {
            LimbSyncPacket.sendToPlayer(sp, (LivingEntity)sp, data);
            if (data.hasSeveredLimbs()) {
                LimbSyncPacket.sendToTrackingPlayers((LivingEntity)sp, data);
            }
        });
    }

    /**
     * Determines whether a hit comes from a "high sever" source that should be far more likely to
     * remove a limb: a real weapon/blade, Sukuna's Cleave or Dismantle, or a domain sure-hit.
     *
     * @param source damage source of the hit
     * @return {@code true} for weapon, cleave/dismantle, or sure-hit sources
     */
    private static boolean isHighSeverSource(DamageSource source) {
        if (source == null) {
            return false;
        }
        String msg = source.getMsgId() == null ? "" : source.getMsgId().toLowerCase(java.util.Locale.ROOT);
        if (msg.contains("cleave") || msg.contains("dismantle") || msg.contains("slash") || msg.contains("sukuna") || msg.contains("domain") || msg.contains("malevolent") || msg.contains("cursed")) {
            return true;
        }
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (LimbLossHandler.entityMarksHighSever(direct) || LimbLossHandler.entityMarksHighSever(attacker)) {
            return true;
        }
        if (!(attacker instanceof LivingEntity living)) {
            return false;
        }

        // Wielding a blade/weapon (vanilla or modded subclasses) counts as a clean cutting hit.
        net.minecraft.world.item.Item held = living.getMainHandItem().getItem();
        if (held instanceof net.minecraft.world.item.SwordItem || held instanceof net.minecraft.world.item.AxeItem) {
            return true;
        }
        ResourceLocation itemId = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(held);
        if (itemId != null) {
            String path = itemId.getPath();
            if (LimbLossHandler.itemPathLooksSharpWeapon(path)) {
                return true;
            }
        }

        return false;
    }

    private static boolean entityMarksHighSever(Entity entity) {
        if (entity == null) {
            return false;
        }
        String className = entity.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (className.contains("projectileslash") || className.contains("projectile_slash")
                || className.contains("slash")) {
            return true;
        }
        CompoundTag pd = entity.getPersistentData();
        if (pd.getBoolean("flag_dismantle") || pd.getBoolean("jjkbrp_sukuna_incomplete_surehit_active")) {
            return true;
        }
        double skill = pd.getDouble("skill");
        return skill == 8.0 || skill == 105.0 || skill == 106.0 || skill == 107.0 || skill == 2108.0;
    }

    private static boolean itemPathLooksSharpWeapon(String path) {
        if (path == null) {
            return false;
        }
        String p = path.toLowerCase(java.util.Locale.ROOT);
        return p.contains("sword") || p.contains("katana") || p.contains("blade")
                || p.contains("cleaver") || p.contains("slash") || p.contains("nyoi")
                || p.contains("splitsoul") || p.contains("split_soul") || p.contains("soul")
                || p.contains("scythe") || p.contains("chain") || p.contains("spear")
                || p.contains("staff") || p.contains("hiten") || p.contains("inverted")
                || p.contains("playful") || p.contains("dragon_bone") || p.contains("garuda")
                || p.contains("axe") || p.contains("knife") || p.contains("nanami")
                || p.contains("executioner") || p.contains("cursed_tool")
                || p.contains("weapon");
    }

    public static boolean isHeavenlyRestriction(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        String className = entity.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (className.contains("toji") || className.contains("zeninmaki")
                || className.contains("maki") || className.contains("daido")) {
            return true;
        }
        if (entity.hasEffect((MobEffect)JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get())) {
            return true;
        }
        if (entity instanceof Player player) {
            final boolean[] gifted = {false};
            player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars ->
                    gifted[0] = vars.PlayerCurseTechnique == -1.0 || vars.PlayerCurseTechnique2 == -1.0);
            if (gifted[0]) {
                return true;
            }
        }
        for (net.minecraft.world.item.ItemStack stack : entity.getArmorSlots()) {
            ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (id == null) {
                continue;
            }
            String path = id.getPath().toLowerCase(java.util.Locale.ROOT);
            if (path.contains("toji") || path.contains("maki") || path.contains("physical_gifted")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether the player has unlocked the base RCT advancement used by sever chance scaling.
     *
     * @param player player being checked
     * @return {@code true} when the advancement is complete
     */
    private static boolean hasRCTAdvancement(ServerPlayer player) {
        try {
            Advancement adv = player.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft:reverse_cursed_technique_1"));
            return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
        }
        catch (Exception e) {
            return false;
        }
    }
}
