package net.mcreator.jujutsucraft.addon.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.mcreator.jujutsucraft.entity.PurpleEntity;
import net.mcreator.jujutsucraft.entity.ProjectileSlashEntity;
import net.mcreator.jujutsucraft.entity.RedEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.procedures.SetRangedAmmoProcedure;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Server-side training dummy used to test the defensive martial systems (guard / perfect-guard / parry /
 * auto-counter / dodge / perfect-dodge / projectile-deflect) without needing another player.
 *
 * <p>Dummies are plain vanilla mobs (sun-immune Husk / Stray) with their AI disabled so they stand still;
 * this handler fully drives their behaviour:</p>
 * <ul>
 *   <li><b>melee</b> dummy: every cycle it throws a short burst of telegraphed swings - it plays the arm
 *       swing first, then lands the hit {@link #MELEE_TELEGRAPH_TICKS} ticks later, giving a reaction
 *       window to guard/parry/perfect-guard/dodge, and the hit comes from a living source so a parry can
 *       trigger Auto_Counter.</li>
 *   <li><b>ranged</b> dummy: periodically fires a compact four-technique pool: Red, Purple, Dismantle,
 *       and World Cutting Slash.</li>
 * </ul>
 *
 * <p>Spawned / cleared through {@code /martialtraining dummy melee|ranged|clear}.</p>
 */
public final class MartialTrainingDummy {

    private MartialTrainingDummy() {
    }

    /** Persistent tag marking a mob as a training dummy and storing its mode ("melee"/"ranged"). */
    public static final String KEY_DUMMY_MODE = "jjkbrp_training_dummy";
    /** Persistent tag storing the spawning player's UUID (informational; targeting uses nearest player). */
    public static final String KEY_DUMMY_OWNER = "jjkbrp_training_owner";

    public static final String MODE_MELEE = "melee";
    public static final String MODE_RANGED = "ranged";

    // --- Melee tuning ---
    private static final int MELEE_CYCLE_TICKS = 80;     // 4s between bursts
    private static final int MELEE_BURST_HITS = 3;        // "a few hits" per burst
    private static final int MELEE_BURST_SPACING = 16;    // 0.8s between swings in a burst
    private static final int MELEE_TELEGRAPH_TICKS = 10;  // swing -> hit delay (reaction window)
    private static final double MELEE_ACQUIRE_RANGE = 5.0;
    private static final double MELEE_REACH = 3.3;        // hit only connects if still in reach (dodge whiffs it)
    private static final float MELEE_DAMAGE = 4.0f;

    // --- Ranged tuning ---
    private static final int RANGED_CYCLE_TICKS = 60;     // 3s between volleys
    private static final int RANGED_SECOND_SHOT_PHASE = 30;
    private static final int RANGED_CHANT_TICKS = 26;
    private static final double RANGED_ACQUIRE_RANGE = 24.0;
    private static final int RANGED_MOVE_COUNT = 4;
    private static final int RANGED_MOVE_RED = 0;
    private static final int RANGED_MOVE_PURPLE = 1;
    private static final int RANGED_MOVE_DISMANTLE = 2;
    private static final int RANGED_MOVE_WCS = 3;
    private static final String KEY_PENDING_RANGED_MOVE = "jjkbrp_dummy_pending_ranged_move";
    private static final String KEY_PENDING_RANGED_RELEASE = "jjkbrp_dummy_pending_ranged_release";
    private static final String KEY_RANGED_GLOW_UNTIL = "jjkbrp_dummy_ranged_glow_until";
    private static final String KEY_RANGED_LAST_NOTICE_TICK = "jjkbrp_dummy_ranged_last_notice_tick";

    /** Spawns a training dummy ~3 blocks in front of the owner. Returns the spawned mob, or {@code null}. */
    public static Mob spawn(ServerPlayer owner, String mode) {
        if (owner == null) {
            return null;
        }
        ServerLevel level = owner.serverLevel();
        boolean ranged = MODE_RANGED.equalsIgnoreCase(mode);
        // Use JJC NPCs (the modpack blocks vanilla mob spawns). Both are humanoid curse users.
        EntityType<?> type = ranged
                ? JujutsucraftModEntities.CURSE_USER_1.get()
                : JujutsucraftModEntities.CURSE_USER.get();
        Entity created = type.create(level);
        if (!(created instanceof Mob dummy)) {
            if (created != null) {
                created.discard();
            }
            return null;
        }
        Vec3 look = owner.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        }
        Vec3 pos = owner.position().add(flat.normalize().scale(ranged ? 8.0 : 3.0));
        float faceYaw = owner.getYRot() + 180.0f;
        dummy.moveTo(pos.x, owner.getY(), pos.z, faceYaw, 0.0f);
        dummy.setYBodyRot(faceYaw);
        dummy.setYHeadRot(faceYaw);
        dummy.setNoAi(true);
        dummy.setPersistenceRequired();
        dummy.setInvulnerable(false);
        dummy.setCustomName(Component.literal("Training Dummy (" + (ranged ? MODE_RANGED : MODE_MELEE) + ")"));
        dummy.setCustomNameVisible(true);
        if (dummy.getAttribute(Attributes.MAX_HEALTH) != null) {
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
            dummy.setHealth(200.0f);
        }
        CompoundTag data = dummy.getPersistentData();
        data.putString(KEY_DUMMY_MODE, ranged ? MODE_RANGED : MODE_MELEE);
        data.putString(KEY_DUMMY_OWNER, owner.getStringUUID());
        level.addFreshEntity(dummy);
        return dummy;
    }

    /** Removes every training dummy within a wide radius of the owner. Returns how many were removed. */
    public static int clear(ServerPlayer owner) {
        if (owner == null) {
            return 0;
        }
        int[] count = {0};
        owner.serverLevel().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(256.0),
                m -> !m.getPersistentData().getString(KEY_DUMMY_MODE).isEmpty())
                .forEach(m -> {
                    m.discard();
                    count[0]++;
                });
        return count[0];
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !(entity instanceof Mob dummy)) {
            return;
        }
        CompoundTag data = dummy.getPersistentData();
        String mode = data.getString(KEY_DUMMY_MODE);
        if (mode.isEmpty() || !(dummy.level() instanceof ServerLevel level)) {
            return;
        }
        boolean ranged = MODE_RANGED.equals(mode);
        Player target = level.getNearestPlayer(dummy, ranged ? RANGED_ACQUIRE_RANGE : MELEE_ACQUIRE_RANGE);
        if (target == null || !target.isAlive() || target.isSpectator()) {
            if (ranged) {
                data.putInt(KEY_PENDING_RANGED_MOVE, 0);
                data.putLong(KEY_PENDING_RANGED_RELEASE, 0L);
                data.putLong(KEY_RANGED_GLOW_UNTIL, 0L);
                dummy.setGlowingTag(false);
            }
            return;
        }
        faceTarget(dummy, target);
        long now = dummy.tickCount;
        if (ranged) {
            tickRanged(level, dummy, target, now);
        } else {
            tickMelee(dummy, target, now);
        }
    }

    private static void tickMelee(Mob dummy, Player target, long now) {
        int phase = (int) Math.floorMod(now, (long) MELEE_CYCLE_TICKS);
        for (int k = 0; k < MELEE_BURST_HITS; k++) {
            int swingPhase = k * MELEE_BURST_SPACING;
            if (phase == swingPhase && withinReach(dummy, target)) {
                dummy.swing(InteractionHand.MAIN_HAND);
            }
            if (phase == swingPhase + MELEE_TELEGRAPH_TICKS && withinReach(dummy, target)) {
                target.hurt(dummy.damageSources().mobAttack(dummy), MELEE_DAMAGE);
            }
        }
    }

    private static void tickRanged(ServerLevel level, Mob dummy, Player target, long now) {
        CompoundTag data = dummy.getPersistentData();
        int pendingStored = data.getInt(KEY_PENDING_RANGED_MOVE);
        if (pendingStored > 0) {
            int pending = pendingStored - 1;
            faceTarget(dummy, target);
            long release = data.getLong(KEY_PENDING_RANGED_RELEASE);
            setRangedTelegraphGlow(dummy, Math.max(now + 2L, release + 8L));
            chantWarning(level, dummy, target, pending, Math.max(0L, release - now));
            if (now >= release) {
                data.putInt(KEY_PENDING_RANGED_MOVE, 0);
                data.putLong(KEY_PENDING_RANGED_RELEASE, 0L);
                fireMove(level, dummy, target, pending);
            }
            return;
        }
        int phase = (int) Math.floorMod(now, (long) RANGED_CYCLE_TICKS);
        if (phase == 0 || phase == RANGED_SECOND_SHOT_PHASE) {
            int move = dummy.getRandom().nextInt(RANGED_MOVE_COUNT);
            int windup = RANGED_CHANT_TICKS;
            data.putInt(KEY_PENDING_RANGED_MOVE, move + 1);
            data.putLong(KEY_PENDING_RANGED_RELEASE, now + windup);
            data.putLong(KEY_RANGED_LAST_NOTICE_TICK, 0L);
            setRangedTelegraphGlow(dummy, now + windup + 8L);
            chantWarning(level, dummy, target, move, windup);
        } else {
            updateRangedTelegraphGlow(dummy, now);
        }
    }

    private static void fireMove(ServerLevel level, Mob dummy, Player target, int move) {
        faceTarget(dummy, target);
        setRangedTelegraphGlow(dummy, dummy.tickCount + 10L);
        if (target instanceof ServerPlayer player) {
            player.displayClientMessage(Component.literal("Training dummy uses: " + moveName(move)), true);
        }
        switch (Math.floorMod(move, RANGED_MOVE_COUNT)) {
            case RANGED_MOVE_RED -> fireRed(level, dummy);
            case RANGED_MOVE_PURPLE -> firePurple(level, dummy);
            case RANGED_MOVE_DISMANTLE -> fireProjectileSlash(level, dummy, false);
            default -> fireProjectileSlash(level, dummy, true);
        }
    }

    private static boolean isChantMove(int move) {
        return true;
    }

    private static void chantWarning(ServerLevel level, Mob dummy, Player target, int move, long remainingTicks) {
        if (level == null || dummy == null) {
            return;
        }
        if (remainingTicks % 6 == 0) {
            level.playSound(null, dummy.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE,
                    SoundSource.HOSTILE, 0.65f,
                    Math.floorMod(move, RANGED_MOVE_COUNT) == RANGED_MOVE_WCS ? 0.72f : 0.95f);
        }
        level.sendParticles(ParticleTypes.ENCHANT,
                dummy.getX(), dummy.getY() + dummy.getBbHeight() * 0.72, dummy.getZ(),
                8, 0.35, 0.45, 0.35, 0.04);
        updateRangedTelegraphGlow(dummy, dummy.tickCount);
        long lastNotice = dummy.getPersistentData().getLong(KEY_RANGED_LAST_NOTICE_TICK);
        boolean firstNotice = lastNotice <= 0L;
        boolean cadenceNotice = dummy.tickCount - lastNotice >= 8L;
        boolean releaseNotice = remainingTicks <= 4L && dummy.tickCount != lastNotice;
        if (target instanceof ServerPlayer player && (firstNotice || cadenceNotice || releaseNotice)) {
            dummy.getPersistentData().putLong(KEY_RANGED_LAST_NOTICE_TICK, dummy.tickCount);
            String verb = isChantMove(move) ? "chants" : "prepares";
            player.displayClientMessage(Component.literal("Training dummy " + verb + ": "
                    + moveName(move) + " (" + Math.max(0L, remainingTicks) + "t)"), true);
        }
    }

    private static void setRangedTelegraphGlow(Mob dummy, long untilTick) {
        if (dummy == null) {
            return;
        }
        dummy.getPersistentData().putLong(KEY_RANGED_GLOW_UNTIL,
                Math.max(dummy.getPersistentData().getLong(KEY_RANGED_GLOW_UNTIL), untilTick));
        dummy.setGlowingTag(true);
    }

    private static void updateRangedTelegraphGlow(Mob dummy, long now) {
        if (dummy == null) {
            return;
        }
        long until = dummy.getPersistentData().getLong(KEY_RANGED_GLOW_UNTIL);
        dummy.setGlowingTag(until > 0L && now <= until);
    }

    private static String moveName(int move) {
        return switch (Math.floorMod(move, RANGED_MOVE_COUNT)) {
            case RANGED_MOVE_RED -> "Red";
            case RANGED_MOVE_PURPLE -> "Purple";
            case RANGED_MOVE_DISMANTLE -> "Dismantle";
            default -> "World Cutting Slash";
        };
    }

    private static void fireRed(ServerLevel level, Mob dummy) {
        RedEntity red = JujutsucraftModEntities.RED.get().create(level);
        if (red == null) {
            return;
        }
        Vec3 look = normalizedLook(dummy);
        Vec3 pos = dummy.position().add(0.0, dummy.getBbHeight() * 0.70, 0.0).add(look.scale(1.35));
        red.moveTo(pos.x, pos.y, pos.z, dummy.getYRot(), dummy.getXRot());
        orientProjectile(red, dummy);
        red.getEntityData().set(RedEntity.DATA_flag_start, true);
        configureDummyProjectile(red, dummy, look, 2.35, 2.0, 10.0, 2.0);
        level.addFreshEntity(red);
    }

    private static void firePurple(ServerLevel level, Mob dummy) {
        PurpleEntity purple = JujutsucraftModEntities.PURPLE.get().create(level);
        if (purple == null) {
            return;
        }
        Vec3 look = normalizedLook(dummy);
        Vec3 pos = dummy.position().add(0.0, dummy.getBbHeight() * 0.72, 0.0).add(look.scale(1.45));
        purple.moveTo(pos.x, pos.y, pos.z, dummy.getYRot(), dummy.getXRot());
        orientProjectile(purple, dummy);
        configureDummyProjectile(purple, dummy, look, 1.45, 5.0, 16.0, 5.0);
        purple.getPersistentData().putBoolean("explode", true);
        level.addFreshEntity(purple);
    }

    private static void fireProjectileSlash(ServerLevel level, Mob dummy, boolean worldCutting) {
        ProjectileSlashEntity slash = JujutsucraftModEntities.PROJECTILE_SLASH.get().create(level);
        if (slash == null) {
            return;
        }
        Vec3 look = normalizedLook(dummy);
        Vec3 pos = dummy.position().add(0.0, dummy.getBbHeight() * 0.65, 0.0).add(look.scale(1.2));
        slash.moveTo(pos.x, pos.y, pos.z, dummy.getYRot(), dummy.getXRot());
        orientProjectile(slash, dummy);
        slash.setNoAi(true);
        SetRangedAmmoProcedure.execute(dummy, slash);
        slash.getPersistentData().putDouble("skill", worldCutting ? 2108.0 : 105.0);
        slash.getPersistentData().putDouble("size", worldCutting ? 5.0 : 1.0);
        slash.getPersistentData().putDouble("cnt6", worldCutting ? 6.0 : 1.0);
        slash.getPersistentData().putDouble("Damage", worldCutting ? 14.0 : 8.0);
        slash.getPersistentData().putBoolean("jjkbrp_world_cutting_slash", worldCutting);
        slash.getPersistentData().putBoolean("flag_dismantle", !worldCutting);
        double speed = worldCutting ? 2.2 : 1.15;
        slash.getPersistentData().putDouble("x_power", look.x * speed);
        slash.getPersistentData().putDouble("y_power", look.y * speed);
        slash.getPersistentData().putDouble("z_power", look.z * speed);
        if (worldCutting) {
            slash.getEntityData().set(ProjectileSlashEntity.DATA_mode, 1);
        }
        slash.setAnimation("idle1");
        level.addFreshEntity(slash);
    }

    private static void configureDummyProjectile(LivingEntity projectile, Mob dummy, Vec3 look,
                                                 double speed, double cnt6, double damage, double size) {
        CompoundTag data = projectile.getPersistentData();
        data.putString("OWNER_UUID", dummy.getStringUUID());
        data.putDouble("NameRanged_ranged", 0.0);
        data.putDouble("x_power", look.x * speed);
        data.putDouble("y_power", look.y * speed);
        data.putDouble("z_power", look.z * speed);
        data.putDouble("cnt6", cnt6);
        data.putDouble("Damage", damage);
        data.putDouble("size", size);
        projectile.setDeltaMovement(look.scale(speed));
        Attribute sizeAttribute = (Attribute) JujutsucraftModAttributes.SIZE.get();
        if (projectile.getAttributes().hasAttribute(sizeAttribute) && projectile.getAttribute(sizeAttribute) != null) {
            projectile.getAttribute(sizeAttribute).setBaseValue(size);
        }
    }

    private static void orientProjectile(Entity projectile, LivingEntity source) {
        projectile.setYRot(source.getYRot());
        projectile.setXRot(source.getXRot());
        projectile.setYBodyRot(source.getYRot());
        projectile.setYHeadRot(source.getYRot());
        projectile.yRotO = source.getYRot();
        projectile.xRotO = source.getXRot();
        if (projectile instanceof LivingEntity living) {
            living.yBodyRotO = source.getYRot();
            living.yHeadRotO = source.getYRot();
        }
    }

    private static boolean withinReach(Mob dummy, Player target) {
        return dummy.distanceToSqr(target) <= MELEE_REACH * MELEE_REACH;
    }

    private static void faceTarget(Mob dummy, Player target) {
        double dx = target.getX() - dummy.getX();
        double dz = target.getZ() - dummy.getZ();
        double dy = target.getY() + target.getBbHeight() * 0.48
                - (dummy.getY() + dummy.getBbHeight() * 0.62);
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.max(0.001, horizontal))));
        dummy.setYRot(yaw);
        dummy.setXRot(pitch);
        dummy.setYBodyRot(yaw);
        dummy.setYHeadRot(yaw);
        dummy.yRotO = yaw;
        dummy.xRotO = pitch;
    }

    private static Vec3 normalizedLook(LivingEntity entity) {
        Vec3 look = entity.getLookAngle();
        if (look.lengthSqr() < 1.0e-6) {
            return new Vec3(0.0, 0.0, 1.0);
        }
        return look.normalize();
    }
}
