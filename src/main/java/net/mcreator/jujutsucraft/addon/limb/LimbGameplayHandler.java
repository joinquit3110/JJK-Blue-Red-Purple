package net.mcreator.jujutsucraft.addon.limb;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.mcreator.jujutsucraft.addon.limb.LimbData;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Applies gameplay penalties caused by missing limbs.
 *
 * <p>This handler owns persistent attribute modifiers, forced item drops, sprint suppression, and
 * reduced jump strength so that severed limbs have tangible combat and movement consequences.</p>
 */
@Mod.EventBusSubscriber(modid="jjkblueredpurple")
public class LimbGameplayHandler {
    /** UUID used for the left-arm-related mining/utility modifier slot. */
    private static final UUID LEFT_ARM_MINING_UUID = UUID.fromString("a1b2c3d4-1111-4000-8000-000000000001");
    /** UUID used for the right-arm attack damage penalty modifier. */
    private static final UUID RIGHT_ARM_ATTACK_UUID = UUID.fromString("a1b2c3d4-2222-4000-8000-000000000002");
    /** UUID used for the leg movement speed penalty modifier. */
    private static final UUID LEG_SPEED_UUID = UUID.fromString("a1b2c3d4-3333-4000-8000-000000000003");
    private static final String STORED_MAINHAND_KEY = "jjkbrp_limb_stored_mainhand";
    private static final String STORED_OFFHAND_KEY = "jjkbrp_limb_stored_offhand";
    private static final String DROPPED_ITEM_UUID_SUFFIX = "_drop_uuid";
    private static final String DROPPED_ITEM_CLAIM_SUFFIX = "_drop_claim";
    private static final String NPC_DROPPED_WEAPON_CLAIM_KEY = "jjkbrp_npc_limb_weapon_claim";
    /**
     * Tracks the previous vertical motion of each player so jump starts can be detected reliably.
     */
    private static final Map<UUID, Double> PREV_DELTA_Y = new ConcurrentHashMap<UUID, Double>();

    public static void forgetPlayer(UUID playerId) {
        if (playerId != null) {
            PREV_DELTA_Y.remove(playerId);
        }
    }

    // ===== ATTRIBUTE MODIFIERS =====

    /**
     * Applies all limb-related attribute penalties to an entity.
     *
     * @param entity entity receiving penalties
     * @param data current limb capability data
     */
    public static void applyLimbDebuffs(LivingEntity entity, LimbData data) {
        LimbGameplayHandler.removeAllModifiers(entity);
        if (!AddonGameRules.limbDebuffs(entity)) {
            if (entity instanceof ServerPlayer sp) {
                sp.getPersistentData().remove("jjkbrp_strike_damage_penalty");
            }
            return;
        }
        int missingArms = data.countSeveredArms();
        int missingLegs = data.countSeveredLegs();
        if (missingArms > 0) {
            // One arm removes 25% strike damage; both arms remove 50%.
            float damagePenalty = (missingArms >= 2 ? 0.5f : 0.25f) * AddonGameRules.percentFloat(entity, AddonGameRules.LIMB_ARM_DAMAGE_PENALTY_PERCENT, 100);
            AttributeInstance atkDmg = entity.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atkDmg != null) {
                atkDmg.removeModifier(RIGHT_ARM_ATTACK_UUID);
                atkDmg.addTransientModifier(new AttributeModifier(RIGHT_ARM_ATTACK_UUID, "jjkbrp_limb_arm_strike_damage", (double)(-damagePenalty), AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            if (entity instanceof ServerPlayer) {
                ServerPlayer sp = (ServerPlayer)entity;
                // This persistent key is used by other systems to read the current strike penalty.
                sp.getPersistentData().putFloat("jjkbrp_strike_damage_penalty", damagePenalty);
            }
        }
        if (missingLegs > 0) {
            // One missing leg heavily slows movement; two missing legs nearly immobilize the player.
            double speedPenalty = (missingLegs >= 2 ? -0.95 : -0.6) * AddonGameRules.percent(entity, AddonGameRules.LIMB_LEG_SLOW_PENALTY_PERCENT, 100);
            AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attr != null) {
                attr.removeModifier(LEG_SPEED_UUID);
                attr.addTransientModifier(new AttributeModifier(LEG_SPEED_UUID, "jjkbrp_limb_leg_slow", speedPenalty, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
    }

    /**
     * Removes every limb-related attribute modifier from the entity.
     *
     * @param entity entity to clean up
     */
    public static void removeAllModifiers(LivingEntity entity) {
        AttributeInstance moveSpd = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance atkDmg = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkDmg != null) {
            atkDmg.removeModifier(RIGHT_ARM_ATTACK_UUID);
        }
        if (moveSpd != null) {
            moveSpd.removeModifier(LEG_SPEED_UUID);
        }
    }

    /**
     * Reapplies or removes penalties based on the entity's current limb state.
     *
     * @param entity entity whose penalties should be refreshed
     * @param data current limb capability data
     */
    public static void refreshDebuffs(LivingEntity entity, LimbData data) {
        LimbGameplayHandler.restoreEquipmentForAvailableArms(entity, data);
        if (!AddonGameRules.limbDebuffs(entity)) {
            LimbGameplayHandler.removeAllModifiers(entity);
            return;
        }
        if (data.hasSeveredLimbs()) {
            LimbGameplayHandler.applyLimbDebuffs(entity, data);
        } else {
            LimbGameplayHandler.removeAllModifiers(entity);
        }
    }

    /**
     * Drops held equipment whose matching arm is currently unavailable.
     *
     * @param entity entity whose hands should be enforced
     * @param data current limb state for the entity
     */
    public static void enforceEquipmentForMissingLimbs(LivingEntity entity, LimbData data) {
        if (entity == null || data == null || !AddonGameRules.limbDebuffs(entity)) {
            return;
        }
        boolean player = entity instanceof Player;
        if (!player && !AddonGameRules.limbNpcItemDrops(entity)) {
            return;
        }
        if (data.isLimbMissing(LimbType.LEFT_ARM)) {
            LimbGameplayHandler.dropHandItem(entity, EquipmentSlot.OFFHAND, LimbType.LEFT_ARM);
        }
        if (data.isLimbMissing(LimbType.RIGHT_ARM)) {
            LimbGameplayHandler.dropHandItem(entity, EquipmentSlot.MAINHAND, LimbType.RIGHT_ARM);
        }
        if (player && data.isLimbMissing(LimbType.LEFT_ARM) && data.isLimbMissing(LimbType.RIGHT_ARM)) {
            Player p = (Player)entity;
            int selected = p.getInventory().selected;
            ItemStack hotbarItem = p.getInventory().getItem(selected);
            if (!hotbarItem.isEmpty()) {
                ItemStack droppedStack = hotbarItem.copy();
                p.getInventory().setItem(selected, ItemStack.EMPTY);
                ItemEntity dropped = p.drop(droppedStack, false);
                LimbGameplayHandler.tossDroppedItem(p, dropped, LimbType.RIGHT_ARM);
            }
        }
    }

    private static void dropHandItem(LivingEntity entity, EquipmentSlot slot, LimbType limb) {
        ItemStack held = entity.getItemBySlot(slot);
        if (held.isEmpty()) {
            return;
        }
        String storedKey = LimbGameplayHandler.storeNpcHandItem(entity, slot, held);
        ItemStack droppedStack = held.copy();
        if (storedKey != null) {
            LimbGameplayHandler.markNpcDroppedWeapon(entity, storedKey, droppedStack);
        }
        entity.setItemSlot(slot, ItemStack.EMPTY);
        ItemEntity dropped;
        if (entity instanceof Player player) {
            dropped = player.drop(droppedStack, false);
        } else {
            dropped = entity.spawnAtLocation(droppedStack);
        }
        if (storedKey != null && dropped != null) {
            LimbGameplayHandler.rememberNpcDroppedItem(entity, storedKey, dropped);
        }
        LimbGameplayHandler.tossDroppedItem(entity, dropped, limb);
    }

    private static String storeNpcHandItem(LivingEntity entity, EquipmentSlot slot, ItemStack held) {
        if (entity instanceof Player || held.isEmpty()) {
            return null;
        }
        String key = LimbGameplayHandler.storedItemKey(slot);
        if (key == null) {
            return null;
        }
        CompoundTag persistent = entity.getPersistentData();
        if (persistent.contains(key)) {
            return null;
        }
        CompoundTag itemTag = new CompoundTag();
        held.save(itemTag);
        persistent.put(key, itemTag);
        return key;
    }

    private static void markNpcDroppedWeapon(LivingEntity entity, String storedKey, ItemStack droppedStack) {
        if (entity instanceof Player || storedKey == null || droppedStack == null || droppedStack.isEmpty()) {
            return;
        }
        String claimId = UUID.randomUUID().toString();
        entity.getPersistentData().putString(storedKey + DROPPED_ITEM_CLAIM_SUFFIX, claimId);
        droppedStack.getOrCreateTag().putString(NPC_DROPPED_WEAPON_CLAIM_KEY, claimId);
    }

    private static void rememberNpcDroppedItem(LivingEntity entity, String storedKey, ItemEntity dropped) {
        if (entity instanceof Player || storedKey == null || dropped == null) {
            return;
        }
        entity.getPersistentData().putUUID(storedKey + DROPPED_ITEM_UUID_SUFFIX, dropped.getUUID());
    }

    public static void restoreEquipmentForAvailableArms(LivingEntity entity, LimbData data) {
        if (entity == null || data == null || entity instanceof Player) {
            return;
        }
        if (!data.isLimbMissing(LimbType.RIGHT_ARM)) {
            LimbGameplayHandler.restoreEquipmentForRegrownLimb(entity, LimbType.RIGHT_ARM);
        }
        if (!data.isLimbMissing(LimbType.LEFT_ARM)) {
            LimbGameplayHandler.restoreEquipmentForRegrownLimb(entity, LimbType.LEFT_ARM);
        }
    }

    public static void restoreEquipmentForRegrownLimb(LivingEntity entity, LimbType limb) {
        if (entity == null || limb == null || entity instanceof Player) {
            return;
        }
        EquipmentSlot slot = LimbGameplayHandler.handSlotForLimb(limb);
        if (slot == null) {
            return;
        }
        String key = LimbGameplayHandler.storedItemKey(slot);
        if (key == null) {
            return;
        }
        CompoundTag persistent = entity.getPersistentData();
        if (!persistent.contains(key)) {
            return;
        }
        ItemStack restored = ItemStack.of(persistent.getCompound(key));
        LimbGameplayHandler.discardRememberedDroppedItem(entity, key);
        LimbGameplayHandler.removeClaimedNpcWeaponCopies(entity, key);
        persistent.remove(key);
        persistent.remove(key + DROPPED_ITEM_UUID_SUFFIX);
        persistent.remove(key + DROPPED_ITEM_CLAIM_SUFFIX);
        if (restored.isEmpty()) {
            return;
        }
        if (entity.getItemBySlot(slot).isEmpty()) {
            entity.setItemSlot(slot, restored);
            return;
        }
        ItemEntity dropped = entity.spawnAtLocation(restored);
        if (dropped != null) {
            dropped.setPickUpDelay(20);
        }
    }

    private static void discardRememberedDroppedItem(LivingEntity entity, String storedKey) {
        CompoundTag persistent = entity.getPersistentData();
        String uuidKey = storedKey + DROPPED_ITEM_UUID_SUFFIX;
        if (!persistent.hasUUID(uuidKey) || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Entity dropped = level.getEntity(persistent.getUUID(uuidKey));
        if (dropped instanceof ItemEntity item && item.isAlive()) {
            item.discard();
        }
    }

    private static void removeClaimedNpcWeaponCopies(LivingEntity entity, String storedKey) {
        CompoundTag persistent = entity.getPersistentData();
        String claimId = persistent.getString(storedKey + DROPPED_ITEM_CLAIM_SUFFIX);
        if (claimId.isBlank() || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            boolean changed = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); ++i) {
                ItemStack stack = player.getInventory().getItem(i);
                if (!LimbGameplayHandler.isClaimedNpcWeapon(stack, claimId)) {
                    continue;
                }
                player.getInventory().setItem(i, ItemStack.EMPTY);
                changed = true;
            }
            if (changed) {
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
            }
        }
        for (Entity nearby : level.getEntities(entity, entity.getBoundingBox().inflate(96.0D), candidate -> candidate instanceof ItemEntity)) {
            ItemEntity item = (ItemEntity)nearby;
            if (LimbGameplayHandler.isClaimedNpcWeapon(item.getItem(), claimId)) {
                item.discard();
            }
        }
    }

    private static boolean isClaimedNpcWeapon(ItemStack stack, String claimId) {
        if (stack == null || stack.isEmpty() || claimId == null || claimId.isBlank() || !stack.hasTag()) {
            return false;
        }
        return claimId.equals(stack.getOrCreateTag().getString(NPC_DROPPED_WEAPON_CLAIM_KEY));
    }

    private static EquipmentSlot handSlotForLimb(LimbType limb) {
        return switch (limb) {
            case RIGHT_ARM -> EquipmentSlot.MAINHAND;
            case LEFT_ARM -> EquipmentSlot.OFFHAND;
            default -> null;
        };
    }

    private static String storedItemKey(EquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND -> STORED_MAINHAND_KEY;
            case OFFHAND -> STORED_OFFHAND_KEY;
            default -> null;
        };
    }

    private static void tossDroppedItem(LivingEntity entity, ItemEntity dropped, LimbType limb) {
        if (dropped == null) {
            return;
        }
        Vec3 look = entity.getLookAngle();
        if (look.lengthSqr() < 1.0E-4) {
            look = Vec3.directionFromRotation(0.0f, entity.getYRot());
        }
        Vec3 side = new Vec3(-look.z, 0.0, look.x).normalize();
        double sideSign = limb == LimbType.LEFT_ARM ? 1.0 : -1.0;
        double randomSide = (entity.getRandom().nextDouble() - 0.5) * 0.12;
        Vec3 motion = look.normalize().scale(0.18 + entity.getRandom().nextDouble() * 0.08)
                .add(side.scale(sideSign * (0.16 + entity.getRandom().nextDouble() * 0.08) + randomSide))
                .add(0.0, 0.22 + entity.getRandom().nextDouble() * 0.08, 0.0);
        dropped.setDeltaMovement(motion);
        dropped.setPickUpDelay(20);
    }

    // ===== PER-TICK GAMEPLAY ENFORCEMENT =====

    /**
     * Enforces held-item drops, sprint restrictions, and jump suppression for missing limbs.
     *
     * @param event living tick event
     */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (!AddonGameRules.limbDebuffs(entity)) {
            LimbGameplayHandler.removeAllModifiers(entity);
            return;
        }
        LimbCapabilityProvider.get(entity).ifPresent(data -> {
            if (entity.tickCount % 20 == 0) {
                LimbGameplayHandler.refreshDebuffs(entity, data);
            }
            LimbGameplayHandler.enforceEquipmentForMissingLimbs(entity, data);
            if (!(entity instanceof Player player)) {
                if (data.countSeveredLegs() >= 2 && !entity.isSleeping() && !entity.isFallFlying() && entity.getPose() != Pose.SWIMMING) {
                    entity.setPose(Pose.SWIMMING);
                }
                return;
            }
            int missingLegs = data.countSeveredLegs();
            if (missingLegs >= 2) {
                // Players with no legs cannot sustain sprinting.
                player.setSprinting(false);
            }
        });
        if (!(entity instanceof Player player)) {
            return;
        }
        LimbCapabilityProvider.get(player).ifPresent(data -> {
            int missingLegs = data.countSeveredLegs();
            if (missingLegs == 0) {
                return;
            }
            UUID uuid = player.getUUID();
            double prevY = PREV_DELTA_Y.getOrDefault(uuid, 0.0);
            double currY = player.getDeltaMovement().y;
            // A transition from non-positive Y velocity to positive Y velocity marks the start of a jump.
            if (prevY <= 0.0 && currY > 0.0) {
                if (missingLegs >= 2) {
                    // No legs means jumps are fully suppressed.
                    player.setDeltaMovement(player.getDeltaMovement().multiply(1.0, 0.0, 1.0));
                } else if (missingLegs == 1) {
                    // One missing leg preserves only 40% of normal upward impulse.
                    player.setDeltaMovement(player.getDeltaMovement().multiply(1.0, 0.4, 1.0));
                }
            }
            PREV_DELTA_Y.put(uuid, currY);
        });
    }

    // ===== PRONE WHEN BOTH LEGS ARE GONE =====

    /**
     * Forces a player with both legs missing into a prone/crawling pose at the end of each tick.
     *
     * <p>Run on {@link TickEvent.PlayerTickEvent.Phase#END} so it overrides the vanilla pose decision
     * made earlier in the tick. The server side reads authoritative capability data and syncs the pose
     * to other clients; the local client reads the synchronized {@link ClientLimbCache} so its own
     * pose matches instead of snapping back to standing.</p>
     *
     * @param event player tick event
     */
    @SubscribeEvent
    public static void onPlayerPoseTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = event.player;
        if (player == null || !AddonGameRules.limbDebuffs(player)) {
            return;
        }
        boolean bothLegsGone;
        if (player.level().isClientSide) {
            ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(player.getId());
            bothLegsGone = snapshot != null && snapshot.isLimbMissing(LimbType.LEFT_LEG) && snapshot.isLimbMissing(LimbType.RIGHT_LEG);
        } else {
            bothLegsGone = LimbCapabilityProvider.get((LivingEntity)player).map(data -> data.countSeveredLegs() >= 2).orElse(Boolean.valueOf(false)).booleanValue();
        }
        if (!bothLegsGone) {
            return;
        }
        // Do not fight sleeping or elytra poses; otherwise lay the player out on the ground.
        if (player.isSleeping() || player.isFallFlying() || player.getPose() == Pose.SWIMMING) {
            return;
        }
        player.setPose(Pose.SWIMMING);
    }
}
