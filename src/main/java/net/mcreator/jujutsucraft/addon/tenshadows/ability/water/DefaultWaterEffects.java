package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import java.util.List;
import net.mcreator.jujutsucraft.addon.piercingblood.ParticleVfxBackend;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsSounds;
import net.mcreator.jujutsucraft.procedures.ParticleGeneratorProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

/** Normal Piercing Blood's exact VFX grammar with every red element mapped to cyan. */
final class DefaultWaterEffects implements WaterEffects {
    static final DefaultWaterEffects INSTANCE = new DefaultWaterEffects();
    private static final ResourceLocation CLAP = new ResourceLocation("jujutsucraft", "clap");
    private static final ResourceLocation SPLASH = new ResourceLocation("minecraft", "entity.generic.splash");
    private static final ResourceLocation BUCKET_EMPTY = new ResourceLocation("minecraft", "item.bucket.empty");
    private static final ResourceLocation STONE_CRASH = new ResourceLocation("jujutsucraft", "stone_crash");
    private static final DustParticleOptions BLUE_DUST = new DustParticleOptions(
            new Vector3f(0.22F, 0.64F, 0.92F), 1.0F);
    private static final DustParticleOptions BLUE_CORE_DUST = new DustParticleOptions(
            new Vector3f(0.12F, 0.78F, 1.0F), 1.25F);

    private DefaultWaterEffects() {
    }

    @Override
    public void start(ServerLevel level, LivingEntity caster) {
        level.playSound(null, caster.blockPosition(), TenShadowsSounds.WATER_CHARGE.get(),
                SoundSource.PLAYERS, 0.8F, 0.88F);
        play(level, caster.position(), CLAP, SoundSource.PLAYERS, 0.9F, 1.05F);
        play(level, caster.position(), SPLASH, SoundSource.PLAYERS, 0.65F, 1.25F);
    }

    @Override
    public void charge(ServerLevel level, LivingEntity caster, Vec3[] orbs, Vec3[] hands,
            int chargeTicks, int maxChargeTicks, int particleBudget) {
        if (orbs == null || hands == null || orbs.length < 2 || hands.length < 2) {
            return;
        }
        Emitter emitter = new Emitter(level, particleBudget);
        double progress = maxChargeTicks <= 0 ? 1.0D
                : clamp01(chargeTicks / (double)maxChargeTicks);
        emitNormalClump(emitter, orbs[0], chargeTicks, 0, progress);
        emitNormalClump(emitter, orbs[1], chargeTicks, 1, progress);
        emitHandStream(emitter, orbs[0], hands[0], chargeTicks, 0);
        emitHandStream(emitter, orbs[1], hands[1], chargeTicks, 1);
    }

    @Override
    public void fullCharge(ServerLevel level, LivingEntity caster) {
        Emitter emitter = new Emitter(level, ParticleVfxBackend.getBudget());
        Vec3 center = caster.position().add(0.0D, caster.getBbHeight() * 0.52D, 0.0D);
        emitter.emit(ParticleTypes.EXPLOSION, center, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        emitter.emit(glow(), center, 10, 0.35D, 0.45D, 0.35D, 0.02D);
        int ring = 12;
        for (int i = 0; i < ring && emitter.hasBudget(); i++) {
            double angle = Math.PI * 2.0D * i / ring;
            Vec3 at = center.add(Math.cos(angle) * 0.9D,
                    Math.sin(angle * 2.0D) * 0.12D, Math.sin(angle) * 0.9D);
            emitter.emit(i % 2 == 0 ? coreDust() : blueDust(),
                    at, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
        level.playSound(null, caster.blockPosition(), TenShadowsSounds.WATER_FIRE.get(),
                SoundSource.PLAYERS, 1.0F, 0.96F);
        play(level, center, BUCKET_EMPTY, SoundSource.PLAYERS, 1.0F, 0.75F);
    }

    @Override
    public void beam(ServerLevel level, LivingEntity caster, List<Vec3> samples, Vec3 head,
            int particleBudget) {
        Emitter emitter = new Emitter(level, particleBudget);
        if (samples != null && samples.size() >= 2) {
            int segments = samples.size() - 1;
            int maxLines = Math.min(segments, Math.max(0, particleBudget - 6));
            for (int line = 0; line < maxLines && emitter.hasBudget(); line++) {
                int i0 = Math.min(segments - 1,
                        (int)Math.floor(line * (double)segments / Math.max(1, maxLines)));
                int i1 = Math.min(samples.size() - 1,
                        Math.max(i0 + 1,
                                (int)Math.ceil((line + 1) * (double)segments / Math.max(1, maxLines))));
                Vec3 from = samples.get(i0);
                Vec3 to = samples.get(i1);
                if (from != null && to != null && emitter.reserve(1) > 0) {
                    emitBaseBlueLine(level, from, to, 1, 7.0D);
                }
            }
        }
        if (samples != null && !samples.isEmpty() && emitter.hasBudget()) {
            Vec3 origin = samples.get(0);
            if (origin != null) {
                emitter.emit(coreDust(), origin, 1, 0.004D, 0.004D, 0.004D, 0.0D);
            }
        }
        if (head != null && emitter.hasBudget()) {
            emitBeamHead(emitter, head, beamDirection(samples, head));
        }
        if (caster.tickCount % 6 == 0) {
            play(level, caster.position(), SPLASH, SoundSource.PLAYERS, 0.28F, 1.45F);
        }
    }

    @Override
    public void entityImpact(ServerLevel level, Vec3 position, Vec3 direction) {
        Emitter emitter = new Emitter(level, ParticleVfxBackend.getBudget());
        Vec3 safeDirection = safeDirection(direction);
        emitter.emit(PiercingWaterParticles.ENTITY_IMPACT.get(), position,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        emitImpactFlecks(emitter, position, safeDirection, 5, 0.20D);
        play(level, position, SPLASH, SoundSource.NEUTRAL, 0.55F, 0.8F);
    }

    @Override
    public void blockImpact(ServerLevel level, Vec3 position, Vec3 direction) {
        Emitter emitter = new Emitter(level, ParticleVfxBackend.getBudget());
        Vec3 safeDirection = safeDirection(direction);
        emitter.emit(PiercingWaterParticles.BLOCK_IMPACT.get(), position,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        emitImpactFlecks(emitter, position, safeDirection, 6, 0.16D);
        play(level, position, STONE_CRASH, SoundSource.BLOCKS, 0.4F, 1.35F);
    }

    @Override
    public void end(ServerLevel level, LivingEntity caster, PiercingWaterController.EndReason reason) {
        // Keep the original water release cue without adding an end particle cloud.
        play(level, caster.position(), BUCKET_EMPTY, SoundSource.PLAYERS, 0.55F, 1.25F);
    }

    private static void emitNormalClump(Emitter emitter, Vec3 center, int charge,
            int side, double progress) {
        if (center == null) {
            return;
        }
        int motes = 3 + (int)Math.ceil(progress * 4.0D);
        double radius = 0.08D + progress * 0.10D;
        for (int i = 0; i < motes && emitter.hasBudget(); i++) {
            double angle = i * 2.399963229728653D + charge * 0.19D + side * Math.PI;
            Vec3 at = center.add(Math.cos(angle) * radius,
                    Math.sin(angle * 1.7D) * radius * 0.55D, Math.sin(angle) * radius);
            emitter.emit(i % 3 == 0 ? coreDust() : glow(),
                    at, 1, 0.006D, 0.006D, 0.006D, 0.0D);
        }
    }

    private static void emitHandStream(Emitter emitter, Vec3 from, Vec3 hand,
            int charge, int side) {
        if (from == null || hand == null) {
            return;
        }
        Vec3 toHand = hand.subtract(from);
        double length = toHand.length();
        if (length <= 1.0E-6D) {
            return;
        }
        Vec3 direction = toHand.scale(1.0D / length);
        int beads = 4;
        for (int i = 0; i < beads && emitter.hasBudget(); i++) {
            double phase = ((charge * 0.22D + i * 0.23D + side * 0.5D) % 1.0D + 1.0D) % 1.0D;
            Vec3 at = from.lerp(hand, phase);
            Vec3 velocity = direction.scale(0.18D + 0.03D * i);
            emitter.emitDirected(i % 2 == 0 ? glow() : blueDust(), at, velocity);
        }
    }

    private static void emitBaseBlueLine(ServerLevel level, Vec3 from, Vec3 to,
            int count, double speed) {
        ParticleGeneratorProcedure.execute(level, 0.0D, count, 1.0D, speed,
                from.x, to.x, from.y, to.y, from.z, to.z,
                "jujutsucraft:particle_blue");
    }

    private static void emitBeamHead(Emitter emitter, Vec3 head, Vec3 direction) {
        Vec3 safe = safeDirection(direction);
        Vec3 cursor = head.subtract(safe);
        Vec3 step = safe.scale(0.25D);
        for (int i = 0; i < 4 && emitter.hasBudget(); i++) {
            emitter.emit(blueDust(), cursor, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            cursor = cursor.add(step);
        }
    }

    private static Vec3 beamDirection(List<Vec3> samples, Vec3 head) {
        if (samples != null && samples.size() >= 2) {
            for (int i = samples.size() - 1; i > 0; i--) {
                Vec3 current = samples.get(i);
                Vec3 previous = samples.get(i - 1);
                if (current != null && previous != null) {
                    Vec3 direction = current.subtract(previous);
                    if (direction.lengthSqr() > 1.0E-8D) {
                        return direction.normalize();
                    }
                }
            }
        }
        if (head != null && samples != null) {
            for (int i = samples.size() - 1; i >= 0; i--) {
                Vec3 sample = samples.get(i);
                if (sample != null) {
                    Vec3 direction = head.subtract(sample);
                    if (direction.lengthSqr() > 1.0E-8D) {
                        return direction.normalize();
                    }
                }
            }
        }
        return new Vec3(0.0D, 0.0D, 1.0D);
    }

    private static void emitImpactFlecks(Emitter emitter, Vec3 position,
            Vec3 direction, int count, double spread) {
        Vec3[] basis = perpendicularBasis(direction);
        Vec3 side = basis[0];
        Vec3 lift = basis[1];
        for (int i = 0; i < count && emitter.hasBudget(); i++) {
            double angle = Math.PI * 2.0D * i / count + i * 0.41D;
            Vec3 radial = side.scale(Math.cos(angle)).add(lift.scale(Math.sin(angle))).normalize();
            Vec3 at = position.add(radial.scale(spread * (0.45D + i * 0.08D)))
                    .add(direction.scale(0.03D * i));
            emitter.emit(blueDust(), at, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static Vec3[] perpendicularBasis(Vec3 direction) {
        Vec3 safe = safeDirection(direction);
        Vec3 up = Math.abs(safe.y) > 0.82D
                ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = safe.cross(up);
        if (side.lengthSqr() < 1.0E-8D) {
            side = new Vec3(1.0D, 0.0D, 0.0D);
        }
        side = side.normalize();
        Vec3 lift = side.cross(safe);
        lift = lift.lengthSqr() < 1.0E-8D
                ? new Vec3(0.0D, 1.0D, 0.0D) : lift.normalize();
        return new Vec3[] {side, lift};
    }

    private static Vec3 safeDirection(Vec3 direction) {
        return direction != null && direction.lengthSqr() > 1.0E-8D
                ? direction.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
    }

    private static ParticleOptions blueDust() {
        return BLUE_DUST;
    }

    private static ParticleOptions coreDust() {
        return BLUE_CORE_DUST;
    }

    private static ParticleOptions glow() {
        return PiercingWaterParticles.GLOW.get();
    }

    private static double clamp01(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }

    private static void play(ServerLevel level, Vec3 position, ResourceLocation id,
            SoundSource source, float volume, float pitch) {
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(id);
        if (sound != null) {
            level.playSound(null, BlockPos.containing(position), sound, source, volume, pitch);
        }
    }

    private static final class Emitter {
        private final ServerLevel level;
        private int remaining;

        private Emitter(ServerLevel level, int budget) {
            this.level = level;
            remaining = Math.max(0, budget);
        }

        private boolean hasBudget() {
            return remaining > 0;
        }

        private int reserve(int requested) {
            if (remaining <= 0 || requested <= 0) {
                return 0;
            }
            int reserved = Math.min(requested, remaining);
            remaining -= reserved;
            return reserved;
        }

        private void emit(ParticleOptions particle, Vec3 at, int count,
                double spreadX, double spreadY, double spreadZ, double speed) {
            if (particle == null || at == null || remaining <= 0 || count <= 0) {
                return;
            }
            int emitted = Math.min(count, remaining);
            level.sendParticles(particle, at.x, at.y, at.z, emitted,
                    spreadX, spreadY, spreadZ, speed);
            remaining -= emitted;
        }

        private void emitDirected(ParticleOptions particle, Vec3 at, Vec3 velocity) {
            if (particle == null || at == null || velocity == null || remaining <= 0) {
                return;
            }
            level.sendParticles(particle, at.x, at.y, at.z, 0,
                    velocity.x, velocity.y, velocity.z, 1.0D);
            remaining--;
        }
    }
}
