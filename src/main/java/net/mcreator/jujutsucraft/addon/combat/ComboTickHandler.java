package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.quest.QuestStorage;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge event handler for the combo system.
 * Handles grabbed-entity motion freeze and combo reset on death/logout/dimension change.
 */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ComboTickHandler {

    /**
     * Freezes grabbed entities every tick so they cannot escape the hold.
     */
    @SubscribeEvent
    public static void onLivingTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.getServer() == null) return;
        for (var level : event.getServer().getAllLevels()) {
            long tick = level.getGameTime();
            BeatdownClashSystem.tickNpcMash(level, tick);
            GuardSystem.tickDelayedDeflects(level);
            ComboHandler.tickDelayedEntityAnimations(level);
            NpcCombatBrain.tickLevel(level, tick);
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof LivingEntity living) {
                    ComboHandler.tickAnimationCleanup(level, living);
                }
            }
        }
        // Grabbed entity freeze is handled inside ComboHandler.tickGrabHold/tickBeatdown
        // via direct teleport + setDeltaMovement(ZERO), so no additional tick needed here.
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player == null || player.level().isClientSide()) return;
        if (GuardSystem.shouldSuppressBaseGuardAnimation(player)) {
            player.setShiftKeyDown(false);
            player.setPose(Pose.STANDING);
            player.setSwimming(false);
            player.setSprinting(false);
            player.getPersistentData().putBoolean("PRESS_Z", false);
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, Math.max(motion.y, 0.0), motion.z);
            player.hurtMarked = true;
        }
        GuardSystem.tickQueuedGuard(player);
        GuardSystem.tickGuardRisingEdgeReset(player);
        if (!AddonGameRules.enabled(player, AddonGameRules.COMBO_SYSTEM_ENABLED)) return;
        ComboHandler.tickCombo(player.level(), player);
    }

    /**
     * Resets combo state when a player or entity dies.
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        ComboHandler.resetCombo(entity);

        // Also release if this entity was a grabbed target
        if (entity.getPersistentData().getBoolean("jjkbrp_grabbed")) {
            entity.getPersistentData().putBoolean("jjkbrp_grabbed", false);
            entity.getPersistentData().putBoolean("jjkbrp_beatdown_locked", false);
            entity.getPersistentData().remove("jjkbrp_grabbed_by");
            entity.getPersistentData().remove("jjkbrp_grab_lock_until");
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player player = event.getEntity();
        if (original == null || player == null || player.level().isClientSide()) return;
        CombatTrainingHandler.copyTrainingData(original, player);
        QuestStorage.copyQuestProgress(original, player);
    }

    /**
     * Runs one-time removed-branch migrations when a player joins the world. Refunds any
     * Training_Point previously invested in retired branches (idempotent via PersistentData flags).
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (player == null || player.level().isClientSide()) return;
        MartialSkills.migrateFootwork(player);
        MartialSkills.migrateRemovedSlip(player);
    }

    /**
     * Resets combo state when a player logs out.
     */
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        if (player == null) return;
        ComboHandler.resetCombo(player);
    }

    /**
     * Resets combo state when a player changes dimension.
     */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Player player = event.getEntity();
        if (player == null) return;
        ComboHandler.resetCombo(player);
    }
}
