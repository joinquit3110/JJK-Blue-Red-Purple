package net.mcreator.jujutsucraft.addon.tenshadows.ability.toad;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.mcreator.jujutsucraft.entity.MahoragaFrogEntity;
import net.mcreator.jujutsucraft.entity.Toad2Entity;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge bridge that makes the otherwise testable Toad controllers active in normal gameplay. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ToadGameplayEvents {
    private ToadGameplayEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ToadRideController.tickRider(player);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide) {
            return;
        }
        if (isJjcFrog(living)) {
            living.fallDistance = 0.0F;
        }
        if (living instanceof ToadEntity toad) {
            ToadCombatController.tickTagged(toad);
        }
        ToadCombatController.cleanupBrokenTrapForVictim(living);
        if (living instanceof Mob mob && TongueEntity.isFrozenByTongues(mob)) {
            tickNpcTongueEscape(mob);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        tryMount(event, event.getTarget());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        tryMount(event, event.getTarget());
    }

    private static void tryMount(PlayerInteractEvent event, Entity target) {
        Player player = event.getEntity();
        if (player.isShiftKeyDown()) {
            // Let ToadEntity's original TenShadowsTechniqueProcedure return the summon. That path
            // restores TenShadowsTechnique6, CE refund state and the base skill-wheel lifecycle.
            return;
        }
        if (player.level().isClientSide || !(target instanceof ToadEntity toad)
                || !ToadRideController.tryMount(toad, player)) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity living = event.getEntity();
        boolean protectedToad = isJjcFrog(living);
        boolean protectedRider = living.getVehicle() instanceof ToadEntity toad
                && ToadRideController.isControlledToad(toad);
        if (!protectedToad && !protectedRider) {
            return;
        }
        living.fallDistance = 0.0F;
        event.setDistance(0.0F);
        event.setDamageMultiplier(0.0F);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (isJjcFrog(event.getEntity()) && event.getSource().is(DamageTypes.FALL)) {
            event.getEntity().fallDistance = 0.0F;
            event.setCanceled(true);
            return;
        }
        if (event.getAmount() > 0.0F && event.getEntity() instanceof ToadEntity toad
                && ToadCombatController.dismissTrapToadOnHit(toad)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!event.isCanceled() && ToadRideController.redirectDamage(event.getEntity(), event.getSource(),
                event.getAmount())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingKnockBack(LivingKnockBackEvent event) {
        double resistance = event.getEntity().getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        double effectiveStrength = event.getStrength() * Math.max(0.0D, 1.0D - resistance);
        if (effectiveStrength > 1.0E-4D) {
            ToadCombatController.breakTrapForVictim(event.getEntity());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity redirected = ToadRideController.redirectTarget(event.getNewTarget());
        if (redirected != event.getNewTarget()) {
            event.setNewTarget(redirected);
        }
    }

    @SubscribeEvent
    public static void onDismount(EntityMountEvent event) {
        if (event.isMounting() || !(event.getEntityMounting() instanceof LivingEntity rider)
                || !(event.getEntityBeingMounted() instanceof ToadEntity toad)) {
            return;
        }
        if (TenShadowsRideControl.controllerDismountAllowed(rider)) {
            ToadRideController.onDismount(toad, rider);
            return;
        }
        ToadRideController.onDismount(toad, rider);
    }

    private static void tickNpcTongueEscape(Mob mob) {
        Optional<UUID> group = TongueEntity.frozenGroup(mob);
        if (group.isEmpty()) {
            return;
        }
        TongueEntity tongue = mob.level().getEntitiesOfClass(TongueEntity.class,
                        mob.getBoundingBox().inflate(24.0D), candidate -> candidate.isAlive()
                                && candidate.groupId().filter(group.get()::equals).isPresent())
                .stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        if (tongue == null) {
            return;
        }
        mob.setTarget(tongue);
        mob.getLookControl().setLookAt(tongue, 45.0F, 45.0F);
        if (mob.tickCount % 8 == 0) {
            mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            mob.doHurtTarget(tongue);
        }
    }

    private static boolean isJjcFrog(LivingEntity living) {
        return living instanceof ToadEntity
                || living instanceof Toad2Entity
                || living instanceof MahoragaFrogEntity;
    }
}
