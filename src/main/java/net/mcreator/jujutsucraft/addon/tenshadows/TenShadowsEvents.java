package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.Set;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.FallRecoveryController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.water.PiercingWaterController;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.net.TenShadowsSyncPacket;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiEntity;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiShibuyaEntity;
import net.mcreator.jujutsucraft.entity.SukunaFushiguroEntity;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

/** Forge-side bridge for the server-authoritative Ten Shadows controllers. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TenShadowsEvents {
    private static final Set<String> DIVINE_DOGS = Set.of(
            "divine_dog_white", "divine_dog_black", "divine_dog_totality");
    private static final String KEY_LAST_REVEAL_INTERACT = "jjkbrp_ts_last_reveal_interact";
    private static final int SYNC_INTERVAL = 10;

    private TenShadowsEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }

        TenShadowsSelectionUi.update(player);

        if (player.tickCount % SYNC_INTERVAL == 0 && isTenShadowsUser(player)) {
            sync(player);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide) {
            return;
        }

        if (isTenShadowsUser(living)) {
            if (!living.getPersistentData().contains(TenShadowsTargeting.KEY_STANCE)) {
                living.getPersistentData().putInt(TenShadowsTargeting.KEY_STANCE, 0);
            }
            TenShadowsTargeting.tick(living);
            TenShadowsBehavior.tick(living);
        }
    }

    /** Final target veto for original-model summons whose base AI may reacquire between behavior ticks. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOwnedSummonTargetChange(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob summon) || summon.level().isClientSide
                || event.getNewTarget() == null || !TenShadowsData.isBaseSummon(summon)
                || summon.getPersistentData().getString("OWNER_UUID").isBlank()) {
            return;
        }
        LivingEntity owner = TenShadowsData.ownerOf(summon);
        if (owner == null || !TenShadowsBehavior.allowsTarget(owner, summon, event.getNewTarget())) {
            event.setNewTarget(null);
            summon.getNavigation().stop();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        tryReveal(event, event.getTarget());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        tryReveal(event, event.getTarget());
    }

    private static void tryReveal(PlayerInteractEvent event, Entity dog) {
        Player player = event.getEntity();
        if (player.level().isClientSide || event.getHand() != InteractionHand.MAIN_HAND
                || !isDivineDog(dog) || !TenShadowsData.isOwnedBy(dog, player)) {
            return;
        }

        long now = player.level().getGameTime();
        CompoundTag data = player.getPersistentData();
        if (data.contains(KEY_LAST_REVEAL_INTERACT) && data.getLong(KEY_LAST_REVEAL_INTERACT) == now) {
            return;
        }
        data.putLong(KEY_LAST_REVEAL_INTERACT, now);
        boolean totality = isDivineDogTotality(dog);
        if (totality) {
            SoundEvent howl = ForgeRegistries.SOUND_EVENTS.getValue(
                    new ResourceLocation("minecraft", "entity.wolf.howl"));
            player.level().playSound(null, dog.blockPosition(),
                    howl != null ? howl : SoundEvents.WOLF_GROWL, SoundSource.NEUTRAL, 2.0F, 1.0F);
        }
        TenShadowsTargeting.activateReveal(player);
        // Do not cancel or override the result: the base dog's bark/howl interaction must still run.
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide || event.getAmount() <= 0.0F) {
            return;
        }
        if (TenShadowsBehavior.interceptDamage(event.getEntity(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide) {
            TenShadowsTargeting.clearAll(event.getEntity(), false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVariantDismount(EntityMountEvent event) {
        if (event.isMounting() || !(event.getEntityMounting() instanceof LivingEntity rider)) {
            return;
        }
        // Client-side cancellation also rejects the server's legitimate passenger-removal packet,
        // leaving the local player attached to a discarded wave/ox and producing severe jitter.
        if (rider.level().isClientSide) {
            return;
        }
        if (TenShadowsRideControl.controllerDismountAllowed(rider)) {
            return;
        }
        Entity mount = event.getEntityBeingMounted();
        boolean heldVariant = mount instanceof RabbitWaveEntity
                || mount instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE;
        if (!heldVariant) {
            return;
        }
        CompoundTag data = rider.getPersistentData();
        boolean fresh = rider.level().getGameTime() - data.getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L;
        boolean crouchHeld = fresh ? data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH) : rider.isShiftKeyDown();
        if (crouchHeld) {
            event.setCanceled(true);
        }
    }

    private static boolean isDivineDog(Entity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id != null && "jujutsucraft".equals(id.getNamespace()) && DIVINE_DOGS.contains(id.getPath());
    }

    private static boolean isDivineDogTotality(Entity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id != null && "jujutsucraft".equals(id.getNamespace())
                && "divine_dog_totality".equals(id.getPath());
    }

    private static boolean isTenShadowsUser(LivingEntity living) {
        CompoundTag data = living.getPersistentData();
        if (data.contains(TenShadowsTargeting.KEY_STANCE)
                || data.getBoolean(TenShadowsTargeting.KEY_REVEAL)
                || data.hasUUID(TenShadowsTargeting.KEY_TARGET)
                || data.hasUUID(TenShadowsTargeting.KEY_ALLY)
                || PiercingWaterController.isActive(living)
                || FallRecoveryController.isActive(living)) {
            return true;
        }
        if (living instanceof Player player) {
            JujutsucraftModVariables.PlayerVariables vars = player
                    .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            return vars != null && (Double.compare(vars.PlayerCurseTechnique, 6.0D) == 0
                    || Double.compare(vars.PlayerCurseTechnique2, 6.0D) == 0);
        }
        return living instanceof FushiguroMegumiEntity
                || living instanceof FushiguroMegumiShibuyaEntity
                || living instanceof SukunaFushiguroEntity;
    }

    public static void syncNow(ServerPlayer player) {
        if (player != null) {
            sync(player);
        }
    }

    private static void sync(ServerPlayer player) {
        TenShadowsMove[] moves = TenShadowsMove.values();
        int[] cooldowns = new int[moves.length];
        for (int i = 0; i < moves.length; i++) {
            cooldowns[i] = (int)Math.min(Integer.MAX_VALUE, TenShadowsCosts.remaining(player, moves[i]));
        }
        CompoundTag data = player.getPersistentData();
        TenShadowsSyncPacket packet = new TenShadowsSyncPacket(cooldowns,
                TenShadowsTargeting.offensive(player), data.getInt(TenShadowsTargeting.KEY_AIM_MODE),
                hudLabel(player));
        ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    private static String hudLabel(ServerPlayer player) {
        if (PiercingWaterController.isActive(player)) {
            return "Piercing Water";
        }
        if (FallRecoveryController.isActive(player)) {
            return "Fall Cover";
        }
        Entity vehicle = player.getVehicle();
        if (vehicle instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE) {
            return "Piercing Ox Ride";
        }
        if (vehicle instanceof RabbitWaveEntity) {
            return "Rabbit Surf";
        }
        if (player.getPersistentData().getBoolean(TenShadowsTargeting.KEY_REVEAL)) {
            return "Divine Dog Reveal";
        }
        return "";
    }
}
