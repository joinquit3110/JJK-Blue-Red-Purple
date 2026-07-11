package net.mcreator.jujutsucraft.addon.todo;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.mcreator.jujutsucraft.entity.TodoAoiEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TodoBondingSystem {
    private static final String KEY_OWNER_UUID = "jjkbrp_todo_bond_owner_uuid";
    private static final String KEY_OWNER_NAME = "jjkbrp_todo_bond_owner_name";
    private static final String KEY_BONDING = "jjkbrp_todo_bonding";
    private static final String KEY_ASSIST_TARGET_ID = "jjkbrp_todo_assist_target_id";
    private static final String KEY_ASSIST_TARGET_UUID = "jjkbrp_todo_assist_target_uuid";
    private static final String KEY_ASSIST_UNTIL = "jjkbrp_todo_assist_until";
    private static final String KEY_LAST_TARGET_ID = "jjkbrp_todo_bond_last_target_id";
    private static final String KEY_LAST_TARGET_UUID = "jjkbrp_todo_bond_last_target_uuid";
    private static final String KEY_LAST_TARGET_TICK = "jjkbrp_todo_bond_last_target_tick";
    private static final String KEY_BF_TODO_ID = "jjkbrp_todo_bf_todo_id";
    private static final String KEY_BF_TARGET_ID = "jjkbrp_todo_bf_target_id";
    private static final String KEY_BF_TARGET_UUID = "jjkbrp_todo_bf_target_uuid";
    private static final String KEY_BF_PREP_UNTIL = "jjkbrp_todo_bf_prep_until";

    private TodoBondingSystem() {
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (event == null || !(event.getEntity() instanceof ServerPlayer owner) || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        if (owner.level().isClientSide() || !AddonGameRules.todoBonding(owner)) {
            return;
        }
        onOwnerAttacks(owner, target);
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event == null || event.getEntity() == null || event.getEntity().level().isClientSide() || event.getAmount() <= 0.0F) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        LivingEntity target = event.getEntity();
        if (attacker instanceof ServerPlayer owner && AddonGameRules.todoBonding(owner)) {
            onOwnerAttacks(owner, target);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof TodoAoiEntity todo) || todo.level().isClientSide() || !AddonGameRules.todoBonding(todo)) {
            return;
        }
        tickBondedTodo(todo);
    }

    public static int setNearbyBonding(ServerPlayer owner, double radius, int value) {
        if (owner == null || !AddonGameRules.todoBonding(owner)) {
            return 0;
        }
        ServerLevel level = owner.serverLevel();
        double safeRadius = Math.max(0.5D, radius);
        int max = maxBonding(owner);
        int clamped = Mth.clamp(value, 0, max);
        int changed = 0;
        for (TodoAoiEntity todo : level.getEntitiesOfClass(TodoAoiEntity.class, owner.getBoundingBox().inflate(safeRadius), TodoAoiEntity::isAlive)) {
            setBonding(todo, owner, clamped);
            changed++;
        }
        return changed;
    }

    public static int clearNearbyBonding(ServerPlayer owner, double radius) {
        if (owner == null) {
            return 0;
        }
        ServerLevel level = owner.serverLevel();
        double safeRadius = Math.max(0.5D, radius);
        int changed = 0;
        for (TodoAoiEntity todo : level.getEntitiesOfClass(TodoAoiEntity.class, owner.getBoundingBox().inflate(safeRadius), TodoAoiEntity::isAlive)) {
            CompoundTag data = todo.getPersistentData();
            UUID boundOwner = readUuid(data, KEY_OWNER_UUID);
            if (boundOwner == null || owner.getUUID().equals(boundOwner)) {
                clearBonding(todo);
                changed++;
            }
        }
        return changed;
    }

    public static List<TodoAoiEntity> nearbyTodos(ServerPlayer owner, double radius) {
        if (owner == null) {
            return List.of();
        }
        return owner.serverLevel().getEntitiesOfClass(TodoAoiEntity.class, owner.getBoundingBox().inflate(Math.max(0.5D, radius)), TodoAoiEntity::isAlive);
    }

    public static int bonding(TodoAoiEntity todo) {
        return todo == null ? 0 : Math.max(0, todo.getPersistentData().getInt(KEY_BONDING));
    }

    public static String ownerName(TodoAoiEntity todo) {
        if (todo == null) {
            return "";
        }
        return todo.getPersistentData().getString(KEY_OWNER_NAME);
    }

    public static void onBlackFlashTimingStarted(ServerPlayer owner) {
        if (owner == null || !AddonGameRules.todoBonding(owner)) {
            return;
        }
        LivingEntity target = resolveRememberedTarget(owner);
        if (target == null) {
            target = findLookTarget(owner);
        }
        if (!validTarget(owner, target)) {
            clearBlackFlashPrep(owner);
            return;
        }
        rememberTarget(owner, target);
        TodoAoiEntity todo = findBestBondedTodo(owner, target);
        if (todo == null) {
            clearBlackFlashPrep(owner);
            return;
        }
        long until = owner.serverLevel().getGameTime() + targetMemoryTicks(owner);
        orderTodoAtTarget(todo, owner, target, true, until);
        CompoundTag data = owner.getPersistentData();
        data.putInt(KEY_BF_TODO_ID, todo.getId());
        data.putInt(KEY_BF_TARGET_ID, target.getId());
        data.putString(KEY_BF_TARGET_UUID, target.getStringUUID());
        data.putLong(KEY_BF_PREP_UNTIL, until);
    }

    public static boolean tryAssistBlackFlashRelease(ServerPlayer owner) {
        if (owner == null || !AddonGameRules.todoBonding(owner)) {
            return false;
        }
        LivingEntity target = resolveBlackFlashTarget(owner);
        if (!validTarget(owner, target)) {
            return false;
        }
        TodoAoiEntity todo = resolvePreparedTodo(owner);
        if (todo == null || !isMaxBondedTo(todo, owner)) {
            todo = findBestBondedTodo(owner, target);
        }
        if (todo == null || !todo.isAlive()) {
            return false;
        }
        orderTodoAtTarget(todo, owner, target, true, owner.serverLevel().getGameTime() + targetMemoryTicks(owner));
        ensureTodoNearTarget(todo, owner, target);
        doBoogieSwap(owner, todo, target);
        clearBlackFlashPrep(owner);
        return true;
    }

    private static void onOwnerAttacks(ServerPlayer owner, LivingEntity target) {
        if (!validTarget(owner, target)) {
            return;
        }
        rememberTarget(owner, target);
        TodoAoiEntity todo = findBestBondedTodo(owner, target);
        if (todo == null) {
            return;
        }
        orderTodoAtTarget(todo, owner, target, false, owner.serverLevel().getGameTime() + targetMemoryTicks(owner));
    }

    private static void tickBondedTodo(TodoAoiEntity todo) {
        ServerPlayer owner = resolveOwner(todo);
        if (owner == null || !isMaxBondedTo(todo, owner)) {
            return;
        }
        LivingEntity current = todo.getTarget();
        if (current == owner) {
            todo.setTarget(null);
        }
        CompoundTag data = todo.getPersistentData();
        long now = ((ServerLevel)todo.level()).getGameTime();
        if (data.getLong(KEY_ASSIST_UNTIL) < now) {
            return;
        }
        LivingEntity target = resolveTarget(todo, KEY_ASSIST_TARGET_ID, KEY_ASSIST_TARGET_UUID);
        if (!validTarget(owner, target)) {
            data.remove(KEY_ASSIST_TARGET_ID);
            data.remove(KEY_ASSIST_TARGET_UUID);
            data.remove(KEY_ASSIST_UNTIL);
            return;
        }
        orderTodoAtTarget(todo, owner, target, false, data.getLong(KEY_ASSIST_UNTIL));
    }

    private static void setBonding(TodoAoiEntity todo, ServerPlayer owner, int value) {
        if (todo == null) {
            return;
        }
        if (value <= 0 || owner == null) {
            clearBonding(todo);
            return;
        }
        CompoundTag data = todo.getPersistentData();
        data.putString(KEY_OWNER_UUID, owner.getStringUUID());
        data.putString(KEY_OWNER_NAME, owner.getGameProfile().getName());
        data.putInt(KEY_BONDING, value);
        todo.setPersistenceRequired();
    }

    private static void clearBonding(TodoAoiEntity todo) {
        if (todo == null) {
            return;
        }
        CompoundTag data = todo.getPersistentData();
        data.remove(KEY_OWNER_UUID);
        data.remove(KEY_OWNER_NAME);
        data.remove(KEY_BONDING);
        data.remove(KEY_ASSIST_TARGET_ID);
        data.remove(KEY_ASSIST_TARGET_UUID);
        data.remove(KEY_ASSIST_UNTIL);
        todo.setTarget(null);
    }

    private static void rememberTarget(ServerPlayer owner, LivingEntity target) {
        CompoundTag data = owner.getPersistentData();
        data.putInt(KEY_LAST_TARGET_ID, target.getId());
        data.putString(KEY_LAST_TARGET_UUID, target.getStringUUID());
        data.putLong(KEY_LAST_TARGET_TICK, owner.serverLevel().getGameTime());
    }

    private static LivingEntity resolveRememberedTarget(ServerPlayer owner) {
        CompoundTag data = owner.getPersistentData();
        long age = owner.serverLevel().getGameTime() - data.getLong(KEY_LAST_TARGET_TICK);
        if (age < 0L || age > targetMemoryTicks(owner)) {
            return null;
        }
        return resolveTarget(owner, KEY_LAST_TARGET_ID, KEY_LAST_TARGET_UUID);
    }

    private static LivingEntity resolveBlackFlashTarget(ServerPlayer owner) {
        CompoundTag data = owner.getPersistentData();
        long now = owner.serverLevel().getGameTime();
        if (data.getLong(KEY_BF_PREP_UNTIL) >= now) {
            LivingEntity prepared = resolveTarget(owner, KEY_BF_TARGET_ID, KEY_BF_TARGET_UUID);
            if (validTarget(owner, prepared)) {
                return prepared;
            }
        }
        LivingEntity remembered = resolveRememberedTarget(owner);
        return remembered != null ? remembered : findLookTarget(owner);
    }

    private static TodoAoiEntity resolvePreparedTodo(ServerPlayer owner) {
        CompoundTag data = owner.getPersistentData();
        if (data.getLong(KEY_BF_PREP_UNTIL) < owner.serverLevel().getGameTime()) {
            return null;
        }
        Entity entity = owner.serverLevel().getEntity(data.getInt(KEY_BF_TODO_ID));
        return entity instanceof TodoAoiEntity todo && todo.isAlive() ? todo : null;
    }

    private static LivingEntity resolveTarget(Entity holder, String idKey, String uuidKey) {
        if (!(holder.level() instanceof ServerLevel level)) {
            return null;
        }
        CompoundTag data = holder.getPersistentData();
        Entity entity = data.contains(idKey) ? level.getEntity(data.getInt(idKey)) : null;
        UUID expected = readUuid(data, uuidKey);
        if (entity instanceof LivingEntity living && living.isAlive() && (expected == null || living.getUUID().equals(expected))) {
            return living;
        }
        if (expected != null) {
            Entity byUuid = level.getEntity(expected);
            if (byUuid instanceof LivingEntity living && living.isAlive()) {
                return living;
            }
        }
        return null;
    }

    private static TodoAoiEntity findBestBondedTodo(ServerPlayer owner, LivingEntity target) {
        if (owner == null || !AddonGameRules.todoBonding(owner)) {
            return null;
        }
        double radius = assistRadius(owner);
        AABB box = owner.getBoundingBox().inflate(radius);
        return owner.serverLevel().getEntitiesOfClass(TodoAoiEntity.class, box,
                        todo -> todo.isAlive() && isMaxBondedTo(todo, owner))
                .stream()
                .min(Comparator.comparingDouble(todo -> target == null ? todo.distanceToSqr(owner) : todo.distanceToSqr(target)))
                .orElse(null);
    }

    private static void orderTodoAtTarget(TodoAoiEntity todo, ServerPlayer owner, LivingEntity target, boolean blackFlashPrep, long untilTick) {
        if (todo == null || owner == null || !validTarget(owner, target)) {
            return;
        }
        CompoundTag data = todo.getPersistentData();
        data.putInt(KEY_ASSIST_TARGET_ID, target.getId());
        data.putString(KEY_ASSIST_TARGET_UUID, target.getStringUUID());
        data.putLong(KEY_ASSIST_UNTIL, untilTick);
        todo.setTarget(target);
        todo.getNavigation().moveTo(target, approachSpeed(owner, blackFlashPrep));
        AddonGlowManager.applyTodoTargetGlow(owner, target);
        if (blackFlashPrep) {
            todo.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 35, 2, false, false));
        }
    }

    private static void ensureTodoNearTarget(TodoAoiEntity todo, ServerPlayer owner, LivingEntity target) {
        double wanted = Math.max(1.4D, swapRange(owner));
        if (todo.distanceToSqr(target) <= wanted * wanted) {
            return;
        }
        Vec3 fromPlayer = target.position().subtract(owner.position());
        Vec3 dir = new Vec3(fromPlayer.x, 0.0D, fromPlayer.z);
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = owner.getLookAngle().multiply(-1.0D, 0.0D, -1.0D);
        }
        dir = dir.normalize();
        Vec3 near = target.position().subtract(dir.scale(Math.max(1.15D, target.getBbWidth() + 0.65D)));
        double y = findSafeY(owner.serverLevel(), near, target.getY());
        float yaw = yawToward(near, target.position());
        todo.moveTo(near.x, y, near.z, yaw, 0.0F);
        todo.setDeltaMovement(Vec3.ZERO);
        todo.hurtMarked = true;
    }

    private static void doBoogieSwap(ServerPlayer owner, TodoAoiEntity todo, LivingEntity target) {
        ServerLevel level = owner.serverLevel();
        Vec3 playerPos = owner.position();
        Vec3 todoPos = todo.position();
        float playerYaw = yawToward(todoPos.add(0.0D, owner.getEyeHeight(), 0.0D), target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D));
        float playerPitch = pitchToward(todoPos.add(0.0D, owner.getEyeHeight(), 0.0D), target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D));
        playClap(level, todoPos.add(target.position()).scale(0.5D), owner);
        spawnBoogieParticles(level, owner.position().add(0.0D, owner.getBbHeight() * 0.5D, 0.0D));
        spawnBoogieParticles(level, todo.position().add(0.0D, todo.getBbHeight() * 0.5D, 0.0D));
        owner.teleportTo(level, todoPos.x, todoPos.y, todoPos.z, playerYaw, playerPitch);
        owner.setDeltaMovement(Vec3.ZERO);
        todo.moveTo(playerPos.x, playerPos.y, playerPos.z, owner.getYRot(), 0.0F);
        todo.setDeltaMovement(Vec3.ZERO);
        todo.hurtMarked = true;
        todo.setTarget(target);
        todo.getNavigation().moveTo(target, Math.max(1.2D, approachSpeed(owner, false)));
        spawnBoogieParticles(level, owner.position().add(0.0D, owner.getBbHeight() * 0.5D, 0.0D));
        spawnBoogieParticles(level, todo.position().add(0.0D, todo.getBbHeight() * 0.5D, 0.0D));
    }

    private static LivingEntity findLookTarget(ServerPlayer owner) {
        Vec3 eye = owner.getEyePosition(1.0F);
        Vec3 look = owner.getLookAngle().normalize();
        double range = Math.min(32.0D, assistRadius(owner));
        AABB search = owner.getBoundingBox().expandTowards(look.scale(range)).inflate(3.0D);
        LivingEntity best = null;
        double bestAlong = Double.MAX_VALUE;
        for (LivingEntity candidate : owner.serverLevel().getEntitiesOfClass(LivingEntity.class, search, LivingEntity::isAlive)) {
            if (!validTarget(owner, candidate)) {
                continue;
            }
            Vec3 to = candidate.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            if (along <= 0.0D || along > range) {
                continue;
            }
            Vec3 closest = eye.add(look.scale(along));
            double width = Math.max(1.0D, candidate.getBbWidth() * 0.75D + 0.6D);
            if (candidate.getBoundingBox().inflate(width).distanceToSqr(closest) <= width * width && along < bestAlong) {
                bestAlong = along;
                best = candidate;
            }
        }
        return best;
    }

    private static boolean validTarget(ServerPlayer owner, LivingEntity target) {
        if (owner == null || target == null || target == owner || !target.isAlive()) {
            return false;
        }
        if (target instanceof TodoAoiEntity todo && isBondedTo(todo, owner)) {
            return false;
        }
        return target.level() == owner.level();
    }

    private static boolean isMaxBondedTo(TodoAoiEntity todo, ServerPlayer owner) {
        return todo != null && isBondedTo(todo, owner) && bonding(todo) >= maxBonding(owner);
    }

    private static boolean isBondedTo(TodoAoiEntity todo, ServerPlayer owner) {
        if (todo == null || owner == null) {
            return false;
        }
        UUID stored = readUuid(todo.getPersistentData(), KEY_OWNER_UUID);
        return owner.getUUID().equals(stored);
    }

    private static ServerPlayer resolveOwner(TodoAoiEntity todo) {
        if (todo == null || !(todo.level() instanceof ServerLevel level)) {
            return null;
        }
        UUID ownerId = readUuid(todo.getPersistentData(), KEY_OWNER_UUID);
        return ownerId == null ? null : level.getServer().getPlayerList().getPlayer(ownerId);
    }

    private static UUID readUuid(CompoundTag data, String key) {
        if (data == null || !data.contains(key)) {
            return null;
        }
        try {
            String raw = data.getString(key);
            return raw == null || raw.isBlank() ? null : UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static void clearBlackFlashPrep(ServerPlayer owner) {
        if (owner == null) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        data.remove(KEY_BF_TODO_ID);
        data.remove(KEY_BF_TARGET_ID);
        data.remove(KEY_BF_TARGET_UUID);
        data.remove(KEY_BF_PREP_UNTIL);
    }

    private static int maxBonding(Entity entity) {
        return AddonGameRules.positiveInt(entity, AddonGameRules.TODO_BONDING_MAX, 100);
    }

    private static int targetMemoryTicks(Entity entity) {
        return AddonGameRules.positiveInt(entity, AddonGameRules.TODO_BONDING_TARGET_MEMORY_TICKS, 120);
    }

    private static double assistRadius(Entity entity) {
        return AddonGameRules.positiveInt(entity, AddonGameRules.TODO_BONDING_ASSIST_RADIUS_BLOCKS, 64);
    }

    private static double swapRange(Entity entity) {
        return AddonGameRules.positiveInt(entity, AddonGameRules.TODO_BONDING_BLACK_FLASH_SWAP_RANGE_BLOCKS, 6);
    }

    private static double approachSpeed(Entity entity, boolean blackFlashPrep) {
        double base = AddonGameRules.percent(entity, AddonGameRules.TODO_BONDING_APPROACH_SPEED_PERCENT, 180);
        return Math.max(1.05D, blackFlashPrep ? base * 1.18D : base);
    }

    private static void playClap(ServerLevel level, Vec3 pos, Entity ruleSource) {
        SoundEvent clap = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jujutsucraft", "clap"));
        if (clap == null) {
            clap = SoundEvents.UI_BUTTON_CLICK.get();
        }
        float volume = (float)Math.max(0.1D, AddonGameRules.percent(ruleSource, AddonGameRules.TODO_BONDING_CLAP_VOLUME_PERCENT, 300));
        level.playSound(null, BlockPos.containing(pos), clap, SoundSource.PLAYERS, volume, 1.0F);
    }

    private static void spawnBoogieParticles(ServerLevel level, Vec3 pos) {
        ParticleOptions particle = (ParticleOptions)JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get();
        level.sendParticles(particle, pos.x, pos.y, pos.z, 18, 0.35D, 0.45D, 0.35D, 0.18D);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, pos.x, pos.y, pos.z, 10, 0.25D, 0.35D, 0.25D, 0.04D);
    }

    private static double findSafeY(ServerLevel level, Vec3 near, double fallbackY) {
        BlockPos base = BlockPos.containing(near.x, fallbackY, near.z);
        for (int dy = 1; dy >= -2; dy--) {
            BlockPos feet = base.offset(0, dy, 0);
            if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return feet.getY();
            }
        }
        return fallbackY;
    }

    private static float yawToward(Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        return (float)(Mth.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0F;
    }

    private static float pitchToward(Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        return (float)(-(Mth.atan2(delta.y, horizontal) * (180.0D / Math.PI)));
    }
}
