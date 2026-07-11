package net.mcreator.jujutsucraft.addon.limb;

import net.mcreator.jujutsucraft.JujutsucraftMod;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.RctAwakeningCutscenePacket;
import net.mcreator.jujutsucraft.addon.yuta.YutaCopyStore;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.procedures.SetupAnimationsProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Server-authoritative RCT Level 3 unlock cutscene: invulnerability, lift/landing motion,
 * player-animation dispatch, particles, and client light/music packet.
 */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple")
public final class RctAwakeningCutscene {
    private static final int LAND_TICK = 1200;
    private static final int PHASE_4_LAND_TICKS = 19;
    private static final int CLEAR_ANIMATION_TICK = LAND_TICK + PHASE_4_LAND_TICKS;
    public static final int TOTAL_TICKS = CLEAR_ANIMATION_TICK + 2;
    public static final int SOUND_TICKS = 1200;
    public static final String ANIMATION = "honored_1";
    private static final String PHASE_2_ANIMATION = "honored_2";
    private static final String PHASE_2_HOLD_ANIMATION = "honored_2_hold";
    private static final String PHASE_3_ANIMATION = "honored_3";
    private static final String PHASE_4_ANIMATION = "honored_4";
    private static final String PHASE_4_MID_HOLD_ANIMATION = "honored_4_mid_hold";
    private static final String PHASE_4_LAND_ANIMATION = "honored_4_land";
    private static final double SOUND_RADIUS = 50.0;

    private static final int PHASE_1_TICKS = 83;
    private static final int PHASE_2_MOTION_TICKS = 176;
    private static final int PHASE_2_HOLD_TICKS = 0;
    private static final int PHASE_3_TICKS = 80;
    // After honored_3 finishes (arms swept into the "one hand raised" pose) the cutscene holds that
    // pose while the "throughout heaven and earth... i am the honored one" quote plays, then descends.
    private static final int PHASE_3_HOLD_TICKS = 180;
    private static final int PHASE_4_DESCEND_DELAY_TICKS = 0;
    private static final int PHASE_4_AIR_TICKS = 155;
    private static final int LIMB_RECOVER_LEAD_TICKS = 10;
    private static final int PHASE_2_START = PHASE_1_TICKS;
    private static final int LIFT_START = PHASE_2_START;
    private static final int LIFT_END = LIFT_START + PHASE_2_MOTION_TICKS;
    private static final int LIMB_RECOVER_START = 0;
    private static final int LIMB_RECOVER_END = PHASE_1_TICKS - LIMB_RECOVER_LEAD_TICKS;
    private static final int PHASE_2_HOLD_START = LIFT_END;
    private static final int PHASE_3_START = PHASE_2_HOLD_START + PHASE_2_HOLD_TICKS;
    // honored_3 loops on its last frame (hold_on_last_frame), so no new clip is sent during the hold;
    // the character simply keeps the raised-hand pose until phase 4 begins.
    private static final int PHASE_3_ANIM_END = PHASE_3_START + PHASE_3_TICKS;
    private static final int PHASE_4_START = PHASE_3_ANIM_END + PHASE_3_HOLD_TICKS;
    private static final int DESCEND_START = PHASE_4_START + PHASE_4_DESCEND_DELAY_TICKS;
    private static final int DESCEND_MOTION_TICKS = LAND_TICK - DESCEND_START;
    private static final int PHASE_4_MID_HOLD_START = PHASE_4_START + PHASE_4_AIR_TICKS;
    private static final int CROW_SPAWN_TICK = LIFT_END + 5;
    // Honored-quote text boxes shown during the phase-3 hold (default white box, black text; the
    // client renderer upper-cases the text). Duration is capped at 100 ticks by the text-box packet.
    private static final String QUOTE_LINE_1 = "THROUGHOUT HEAVEN AND EARTH...";
    private static final String QUOTE_LINE_2 = "...I AM THE HONORED ONE";
    private static final int QUOTE_TEXTBOX_TICKS = 95;
    private static final int QUOTE_TEXTBOX_PRIORITY = 60;
    private static final int QUOTE_LINE_1_TICK = PHASE_3_ANIM_END + 12;
    private static final int QUOTE_LINE_2_TICK = QUOTE_LINE_1_TICK + 84;
    private static final double LIFT_HEIGHT = 29.0;
    private static final int CROW_LIFETIME_TICKS = 50;
    private static final double CROW_SPEED = 0.95;
    private static final String KEY_ACTIVE = "jjkbrp_rct_awakening_active";
    private static final String KEY_TICKS = "jjkbrp_rct_awakening_ticks";
    private static final String KEY_X = "jjkbrp_rct_awakening_x";
    private static final String KEY_Y = "jjkbrp_rct_awakening_y";
    private static final String KEY_Z = "jjkbrp_rct_awakening_z";
    private static final String KEY_HEALTH_START = "jjkbrp_rct_awakening_health_start";
    private static final String KEY_CINEMATIC_CROW = "jjkbrp_rct_cinematic_crow";
    private static final String KEY_CROW_AGE = "jjkbrp_rct_cinematic_crow_age";
    private static final String KEY_CROW_DX = "jjkbrp_rct_cinematic_crow_dx";
    private static final String KEY_CROW_DY = "jjkbrp_rct_cinematic_crow_dy";
    private static final String KEY_CROW_DZ = "jjkbrp_rct_cinematic_crow_dz";
    private static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0f, 0.78f, 0.26f), 1.35f);

    private RctAwakeningCutscene() {
    }

    public static boolean start(ServerPlayer player) {
        if (player == null || player.level().isClientSide() || !AddonGameRules.rctAwakeningCutscene(player)) {
            return false;
        }
        CompoundTag data = player.getPersistentData();
        data.putBoolean(KEY_ACTIVE, true);
        data.putInt(KEY_TICKS, 0);
        data.putDouble(KEY_X, player.getX());
        data.putDouble(KEY_Y, player.getY());
        data.putDouble(KEY_Z, player.getZ());
        data.putFloat(KEY_HEALTH_START, Math.max(1.0f, Math.min(player.getHealth(), player.getMaxHealth())));
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, TOTAL_TICKS + 10, 10, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, TOTAL_TICKS + 30, 0, false, false));
        sendAnimation(player, ANIMATION, true);
        if (player.level() instanceof ServerLevel level) {
            sendCutscenePacketToNearby(level, player);
            spawnOpeningBurst(level, player);
        }
        return true;
    }

    public static boolean cancel(ServerPlayer player) {
        if (player == null || player.level().isClientSide() || !isActive(player)) {
            return false;
        }
        finish(player, false);
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (!isActive(player)) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        int ticks = data.getInt(KEY_TICKS);
        if (ticks >= TOTAL_TICKS || player.isRemoved() || player.isDeadOrDying()) {
            finish(player, true);
            return;
        }

        double x = data.getDouble(KEY_X);
        double y = data.getDouble(KEY_Y) + heightAt(ticks);
        double z = data.getDouble(KEY_Z);
        if (player.level() instanceof ServerLevel level) {
            clearLiftPath(level, player, x, data.getDouble(KEY_Y), z, ticks);
        }
        player.teleportTo(x, y, z);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.hurtMarked = true;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 10, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20, 0, false, false));

        if (player.level() instanceof ServerLevel level) {
            if (ticks == PHASE_2_START) {
                sendAnimation(player, PHASE_2_ANIMATION, true);
            } else if (PHASE_2_HOLD_TICKS > 0 && ticks == PHASE_2_HOLD_START) {
                sendAnimation(player, PHASE_2_HOLD_ANIMATION, true);
            } else if (ticks == PHASE_3_START) {
                sendAnimation(player, PHASE_3_ANIMATION, true);
            } else if (ticks == PHASE_4_START) {
                sendAnimation(player, PHASE_4_ANIMATION, true);
            } else if (ticks == PHASE_4_MID_HOLD_START) {
                sendAnimation(player, PHASE_4_MID_HOLD_ANIMATION, true);
            } else if (ticks == LAND_TICK) {
                sendAnimation(player, PHASE_4_LAND_ANIMATION, true);
            } else if (ticks == CLEAR_ANIMATION_TICK) {
                sendAnimation(player, "empty", true);
            }
            if (ticks == QUOTE_LINE_1_TICK) {
                sendHonoredQuote(player, QUOTE_LINE_1);
            } else if (ticks == QUOTE_LINE_2_TICK) {
                sendHonoredQuote(player, QUOTE_LINE_2);
            }
            spawnTickParticles(level, player, ticks);
            spawnCinematicCrows(level, player, ticks);
        }
        healTowardFull(player, data, ticks);
        recoverLimbs(player, ticks, false);
        data.putInt(KEY_TICKS, ticks + 1);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide() || !living.getPersistentData().getBoolean(KEY_CINEMATIC_CROW)) {
            return;
        }
        CompoundTag data = living.getPersistentData();
        int age = data.getInt(KEY_CROW_AGE);
        if (age >= CROW_LIFETIME_TICKS || living.isRemoved()) {
            living.discard();
            return;
        }
        Vec3 motion = new Vec3(data.getDouble(KEY_CROW_DX), data.getDouble(KEY_CROW_DY), data.getDouble(KEY_CROW_DZ));
        living.setNoGravity(true);
        living.setDeltaMovement(motion);
        living.move(MoverType.SELF, motion);
        living.hurtMarked = true;
        if (living instanceof Mob mob) {
            mob.setNoAi(true);
        }
        data.putInt(KEY_CROW_AGE, age + 1);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            event.setCanceled(true);
            event.setAmount(0.0f);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player)) {
            event.setCanceled(true);
            player.setHealth(Math.max(player.getHealth(), 1.0f));
        }
    }

    public static boolean isActive(LivingEntity entity) {
        return entity != null && entity.getPersistentData().getBoolean(KEY_ACTIVE);
    }

    private static void finish(ServerPlayer player, boolean completed) {
        CompoundTag data = player.getPersistentData();
        double x = data.getDouble(KEY_X);
        double y = data.getDouble(KEY_Y);
        double z = data.getDouble(KEY_Z);
        data.putBoolean(KEY_ACTIVE, false);
        data.remove(KEY_TICKS);
        data.remove(KEY_X);
        data.remove(KEY_Y);
        data.remove(KEY_Z);
        data.remove(KEY_HEALTH_START);
        player.teleportTo(x, y, z);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.hurtMarked = true;
        if (completed) {
            player.setHealth(player.getMaxHealth());
            recoverLimbs(player, TOTAL_TICKS, true);
        }
        sendAnimation(player, "empty", true);
        if (player.level() instanceof ServerLevel level) {
            sendCutsceneStopPacketToNearby(level, player);
        }
    }

    private static double heightAt(int ticks) {
        if (ticks < LIFT_START) {
            return 0.0;
        }
        if (ticks <= LIFT_END) {
            return LIFT_HEIGHT * easeInOut((double)(ticks - LIFT_START) / (double)Math.max(1, LIFT_END - LIFT_START));
        }
        if (ticks < DESCEND_START) {
            return LIFT_HEIGHT;
        }
        if (ticks <= LAND_TICK) {
            return LIFT_HEIGHT * (1.0 - easeInOut((double)(ticks - DESCEND_START) / (double)Math.max(1, DESCEND_MOTION_TICKS)));
        }
        return 0.0;
    }

    private static double easeInOut(double value) {
        double t = Math.max(0.0, Math.min(1.0, value));
        return t * t * (3.0 - 2.0 * t);
    }

    private static void sendAnimation(ServerPlayer player, String animationName, boolean override) {
        JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> player),
                new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animationName, player.getId(), override));
        JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY.with(() -> player),
                new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animationName, player.getId(), override));
    }

    private static void sendHonoredQuote(ServerPlayer player, String text) {
        ModNetworking.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new ModNetworking.TechniqueTextBoxPacket(player.getId(), text, 0, QUOTE_TEXTBOX_TICKS,
                        0xFFFFFFFF, 0xFF090909, QUOTE_TEXTBOX_PRIORITY));
    }

    private static void sendCutscenePacketToNearby(ServerLevel level, ServerPlayer player) {
        double radiusSqr = SOUND_RADIUS * SOUND_RADIUS;
        RctAwakeningCutscenePacket packet = new RctAwakeningCutscenePacket(player.getId(), TOTAL_TICKS, SOUND_TICKS);
        for (ServerPlayer nearby : level.players()) {
            if (nearby.distanceToSqr(player) <= radiusSqr) {
                ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> nearby), packet);
            }
        }
    }

    private static void sendCutsceneStopPacketToNearby(ServerLevel level, ServerPlayer player) {
        double radiusSqr = SOUND_RADIUS * SOUND_RADIUS;
        RctAwakeningCutscenePacket packet = new RctAwakeningCutscenePacket(player.getId(), 0, 0);
        for (ServerPlayer nearby : level.players()) {
            if (nearby.distanceToSqr(player) <= radiusSqr) {
                ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> nearby), packet);
            }
        }
    }

    private static void spawnOpeningBurst(ServerLevel level, ServerPlayer player) {
        level.sendParticles(ParticleTypes.FLASH, player.getX(), player.getY() + 1.6, player.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(GOLD_DUST, player.getX(), player.getY() + 1.0, player.getZ(), 120, 2.2, 2.2, 2.2, 0.03);
    }

    private static void spawnTickParticles(ServerLevel level, ServerPlayer player, int ticks) {
        if (ticks % 2 == 0) {
            double y = player.getY() + 1.1;
            level.sendParticles(GOLD_DUST, player.getX(), y, player.getZ(), 8, 1.0, 1.1, 1.0, 0.012);
        }
        if (ticks % 10 == 0) {
            level.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 2.2, player.getZ(), 10, 0.45, 0.45, 0.45, 0.018);
        }
    }

    private static void spawnCinematicCrows(ServerLevel level, ServerPlayer player, int ticks) {
        if (ticks != CROW_SPAWN_TICK) {
            return;
        }
        spawnCrowPass(level, player, -0.55);
        spawnCrowPass(level, player, 0.55);
    }

    private static void spawnCrowPass(ServerLevel level, ServerPlayer player, double flockOffset) {
        Entity crow = ((EntityType<?>)JujutsucraftModEntities.CROW.get()).create(level);
        if (crow == null) {
            return;
        }
        CompoundTag cutsceneData = player.getPersistentData();
        double baseY = cutsceneData.getDouble(KEY_Y);
        Vec3 look = horizontal(player.getLookAngle());
        Vec3 side = new Vec3(-look.z, 0.0, look.x).normalize();
        Vec3 start = new Vec3(player.getX(), baseY + 32.0, player.getZ())
                .add(look.scale(2.2))
                .add(side.scale(-10.0 + flockOffset));
        Vec3 motion = side.scale(CROW_SPEED).add(look.scale(0.02));
        float yaw = (float)(Math.toDegrees(Math.atan2(motion.z, motion.x)) - 90.0);
        crow.moveTo(start.x, start.y, start.z, yaw, 0.0f);
        crow.setNoGravity(true);
        crow.setDeltaMovement(motion);
        crow.getPersistentData().putBoolean(KEY_CINEMATIC_CROW, true);
        crow.getPersistentData().putInt(KEY_CROW_AGE, 0);
        crow.getPersistentData().putDouble(KEY_CROW_DX, motion.x);
        crow.getPersistentData().putDouble(KEY_CROW_DY, motion.y);
        crow.getPersistentData().putDouble(KEY_CROW_DZ, motion.z);
        if (crow instanceof Mob mob) {
            mob.setNoAi(true);
        }
        level.addFreshEntity(crow);
    }

    private static void clearLiftPath(ServerLevel level, ServerPlayer player, double x, double baseY, double z, int ticks) {
        if (ticks < LIFT_START || ticks > LIFT_END) {
            return;
        }
        double previousHeight = heightAt(Math.max(LIFT_START, ticks - 1));
        double currentHeight = heightAt(ticks);
        int minY = (int)Math.floor(baseY + Math.min(previousHeight, currentHeight));
        int maxY = (int)Math.ceil(baseY + Math.max(previousHeight, currentHeight) + 2.2);
        int centerX = (int)Math.floor(x);
        int centerZ = (int)Math.floor(z);
        for (int yy = minY; yy <= maxY; yy++) {
            for (int xx = centerX - 1; xx <= centerX + 1; xx++) {
                for (int zz = centerZ - 1; zz <= centerZ + 1; zz++) {
                    breakLiftBlock(level, player, new BlockPos(xx, yy, zz));
                }
            }
        }
    }

    private static void breakLiftBlock(ServerLevel level, ServerPlayer player, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()
                || state.is(Blocks.BEDROCK)
                || state.is(Blocks.BARRIER)
                || state.getDestroySpeed(level, pos) < 0.0f
                || state.getFluidState().isSource()) {
            return;
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                (double)pos.getX() + 0.5, (double)pos.getY() + 0.5, (double)pos.getZ() + 0.5,
                8, 0.28, 0.28, 0.28, 0.035);
        level.destroyBlock(pos, false, player);
    }

    private static Vec3 horizontal(Vec3 vector) {
        Vec3 out = new Vec3(vector.x, 0.0, vector.z);
        if (out.lengthSqr() < 1.0E-4) {
            return new Vec3(0.0, 0.0, 1.0);
        }
        return out.normalize();
    }

    private static void recoverLimbs(ServerPlayer player, int ticks, boolean finish) {
        float progress = finish ? 1.0f : limbRecoveryProgress(ticks);
        LimbCapabilityProvider.get((LivingEntity)player).ifPresent(data -> {
            boolean changed = false;
            boolean completed = false;
            for (LimbType type : LimbType.values()) {
                LimbState state = data.getState(type);
                if (state == LimbState.INTACT) {
                    continue;
                }
                if (finish || progress >= 1.0f) {
                    data.setState(type, LimbState.INTACT);
                    data.setRegenProgress(type, 0.0f);
                    YutaCopyStore.onLimbRegrown(player, type.getSerializedName());
                    LimbGameplayHandler.restoreEquipmentForRegrownLimb(player, type);
                    LimbSounds.playRegenCompleteSound(player);
                    LimbParticles.spawnRegenCompleteBurst(player, type);
                    completed = true;
                } else {
                    data.setState(type, LimbState.REVERSING);
                    data.setRegenProgress(type, Math.max(data.getRegenProgress(type), progress));
                }
                changed = true;
            }
            if (changed && (finish || completed || ticks % 5 == 0)) {
                LimbGameplayHandler.refreshDebuffs((LivingEntity)player, data);
                LimbSyncPacket.sendToTrackingPlayers((LivingEntity)player, data);
                LimbSyncPacket.sendToPlayer(player, (LivingEntity)player, data);
            }
        });
    }

    private static float limbRecoveryProgress(int ticks) {
        double value = (double)(ticks - LIMB_RECOVER_START) / (double)Math.max(1, LIMB_RECOVER_END - LIMB_RECOVER_START);
        return (float)Math.max(0.0, Math.min(1.0, value));
    }

    private static void healTowardFull(ServerPlayer player, CompoundTag data, int ticks) {
        float maxHealth = player.getMaxHealth();
        if (maxHealth <= 0.0f) {
            return;
        }
        float startHealth = data.contains(KEY_HEALTH_START) ? data.getFloat(KEY_HEALTH_START) : player.getHealth();
        startHealth = Math.max(1.0f, Math.min(startHealth, maxHealth));
        float progress = (float)Math.max(0.0, Math.min(1.0, (double)(ticks + 1) / (double)Math.max(1, TOTAL_TICKS)));
        float targetHealth = startHealth + (maxHealth - startHealth) * progress;
        if (player.getHealth() < targetHealth) {
            player.setHealth(Math.min(maxHealth, targetHealth));
        }
    }
}
