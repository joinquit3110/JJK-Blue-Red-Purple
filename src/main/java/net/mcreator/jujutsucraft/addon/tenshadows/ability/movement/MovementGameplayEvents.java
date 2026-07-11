package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.water.PiercingWaterController;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge bridge for movement recovery, controlled Nue, tagged elephants and Piercing Water. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MovementGameplayEvents {
    private MovementGameplayEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        FallRecoveryController.tickPlayer(player);
        NueRideController.tickRider(player);
        TenShadowsPlayerAnimations.tick(player);
        if (PiercingWaterController.isActive(player)) {
            PiercingWaterController.tick(player);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide) {
            return;
        }
        if (living instanceof MaxElephantEntity elephant && ElephantController.isVariant(elephant)) {
            ElephantController.tickTagged(elephant);
        }
        if (living instanceof NueEntity nue && nue.getPassengers().isEmpty()) {
            NueRideController.stopControlledRide(nue);
        }
        if (!(living instanceof ServerPlayer) && PiercingWaterController.isActive(living)) {
            PiercingWaterController.tick(living);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide) {
            return;
        }
        boolean protectedRider = FallRecoveryController.isActive(living)
                || ElephantController.protectsFall(living);
        boolean protectedElephant = living instanceof MaxElephantEntity elephant
                && ElephantController.isVariant(elephant);
        if (!protectedRider && !protectedElephant) {
            return;
        }
        living.fallDistance = 0.0F;
        event.setDistance(0.0F);
        event.setDamageMultiplier(0.0F);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDismount(EntityMountEvent event) {
        if (event.isMounting() || !(event.getEntityMounting() instanceof ServerPlayer rider)) {
            return;
        }
        if (rider.level().isClientSide) {
            return;
        }
        Entity mount = event.getEntityBeingMounted();
        if (TenShadowsRideControl.controllerDismountAllowed(rider)) {
            if (mount instanceof NueEntity nue) {
                boolean controlled = NueRideController.isControlledNue(nue);
                NueRideController.stopControlledRide(nue);
                if (controlled && !NueRideController.isRecoveryNue(nue)) {
                    TenShadowsPlayerAnimations.clear(rider);
                }
            }
            return;
        }
        long now = rider.level().getGameTime();
        boolean inputFresh = now - rider.getPersistentData().getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L;
        boolean shiftHeld = inputFresh
                ? rider.getPersistentData().getBoolean(TenShadowsData.KEY_INPUT_CROUCH)
                : rider.isShiftKeyDown();
        if (shiftHeld && TenShadowsRideControl.suppressesShiftDismount(rider)) {
            event.setCanceled(true);
        } else if (mount instanceof NueEntity nue) {
            boolean controlled = NueRideController.isControlledNue(nue);
            NueRideController.stopControlledRide(nue);
            if (controlled && !NueRideController.isRecoveryNue(nue)) {
                TenShadowsPlayerAnimations.clear(rider);
            }
        }
    }

}
