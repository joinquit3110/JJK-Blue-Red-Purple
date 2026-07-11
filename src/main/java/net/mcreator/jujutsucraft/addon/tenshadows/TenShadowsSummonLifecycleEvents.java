package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Adds a shadow-emergence/dissolve lifecycle to owned original Ten Shadows summons. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TenShadowsSummonLifecycleEvents {
    private static final int SPAWN_TICKS = 9;
    private static final int DISMISS_TICKS = 7;
    private static final Map<ServerLevel, List<LifecycleFx>> ACTIVE = new WeakHashMap<>();

    private TenShadowsSummonLifecycleEvents() {
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk()
                || !isOwnedOriginalSummon(event.getEntity())) {
            return;
        }
        Entity summon = event.getEntity();
        schedule(level, summon, false);
        if (!lifecycleAudioEnabled(summon)) {
            return;
        }
        level.playSound(null, summon.blockPosition(), TenShadowsSounds.SHADOW_LAUNCH.get(),
                SoundSource.PLAYERS, 1.05F, spawnPitch(summon));
        level.playSound(null, summon.blockPosition(), creatureCue(summon),
                SoundSource.NEUTRAL, 0.85F, creaturePitch(summon));
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isOwnedOriginalSummon(event.getEntity())) {
            return;
        }
        Entity.RemovalReason reason = event.getEntity().getRemovalReason();
        if (reason == Entity.RemovalReason.UNLOADED_TO_CHUNK
                || reason == Entity.RemovalReason.CHANGED_DIMENSION) {
            return;
        }
        schedule(level, event.getEntity(), true);
        if (!lifecycleAudioEnabled(event.getEntity())) {
            return;
        }
        level.playSound(null, event.getEntity().blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                SoundSource.PLAYERS, 1.0F, 0.58F);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        List<LifecycleFx> effects = ACTIVE.get(level);
        if (effects == null || effects.isEmpty()) {
            return;
        }
        effects.removeIf(effect -> effect.tick(level));
        if (effects.isEmpty()) {
            ACTIVE.remove(level);
        }
    }

    private static boolean isOwnedOriginalSummon(Entity entity) {
        return TenShadowsData.isBaseSummon(entity)
                && entity.getPersistentData().getBoolean("Ambush")
                && !entity.getPersistentData().getString("OWNER_UUID").isBlank();
    }

    private static void schedule(ServerLevel level, Entity entity, boolean dismissing) {
        double radius = Mth.clamp(Math.max(entity.getBbWidth() * 0.65D, 0.7D), 0.7D, 2.8D);
        double height = Mth.clamp(entity.getBbHeight(), 0.8D, 5.0D);
        ACTIVE.computeIfAbsent(level, ignored -> new ArrayList<>())
                .add(new LifecycleFx(entity.position(), radius, height, dismissing));
    }

    private static SoundEvent creatureCue(Entity entity) {
        String path = entityTypePath(entity);
        return switch (path) {
            case "great_serpent" -> SoundEvents.WARDEN_EMERGE;
            case "max_elephant", "piercing_ox" -> SoundEvents.RAVAGER_ROAR;
            default -> SoundEvents.EVOKER_PREPARE_SUMMON;
        };
    }

    /** These base summons already own their audio; the addon contributes only lifecycle particles. */
    private static boolean lifecycleAudioEnabled(Entity entity) {
        String path = entityTypePath(entity);
        return !path.startsWith("divine_dog") && switch (path) {
            case "nue", "toad", "toad_2", "rabbit_escape", "round_deer" -> false;
            default -> true;
        };
    }

    private static String entityTypePath(Entity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id == null ? "" : id.getPath();
    }

    private static float spawnPitch(Entity entity) {
        return entity.getBbHeight() >= 3.0F ? 0.58F : 0.78F;
    }

    private static float creaturePitch(Entity entity) {
        return entity.getBbHeight() >= 3.0F ? 0.68F : 0.92F;
    }

    private static final class LifecycleFx {
        private final Vec3 origin;
        private final double radius;
        private final double height;
        private final boolean dismissing;
        private int age;

        private LifecycleFx(Vec3 origin, double radius, double height, boolean dismissing) {
            this.origin = origin;
            this.radius = radius;
            this.height = height;
            this.dismissing = dismissing;
        }

        private boolean tick(ServerLevel level) {
            int duration = dismissing ? DISMISS_TICKS : SPAWN_TICKS;
            double progress = Mth.clamp((age + 1.0D) / duration, 0.0D, 1.0D);
            double ringRadius = dismissing
                    ? radius * (0.35D + progress * 0.9D)
                    : radius * (1.25D - progress * 0.75D);
            double y = origin.y + height * (dismissing ? 0.15D + progress * 0.62D : progress * 0.52D);
            int points = Math.max(10, Mth.ceil(radius * 8.0D));
            for (int point = 0; point < points; point++) {
                double angle = Math.PI * 2.0D * point / points + age * 0.36D;
                double x = origin.x + Math.cos(angle) * ringRadius;
                double z = origin.z + Math.sin(angle) * ringRadius;
                level.sendParticles(point % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.ASH,
                        x, y, z, 1, 0.035D, 0.055D, 0.035D, dismissing ? 0.025D : 0.012D);
            }
            level.sendParticles(ParticleTypes.POOF, origin.x, y, origin.z,
                    dismissing ? 5 : 3, ringRadius * 0.35D, 0.12D, ringRadius * 0.35D, 0.035D);
            age++;
            return age >= duration;
        }
    }
}
