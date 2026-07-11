package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Null-safe sound routing for the Piercing Blood rework.
 *
 * <p>All helpers resolve their {@link SoundEvent} lazily from {@link ForgeRegistries#SOUND_EVENTS}
 * so that a missing or renamed sound never throws; when a sound cannot be resolved the call is
 * skipped silently. Every helper is a server-side broadcast ({@code level.playSound(null, ...)}),
 * matching the design's server-authority split — the {@code null} player argument makes the base
 * game broadcast the sound to every client tracking the position.
 *
 * <p>Sound choices are drawn from the base {@code jujutsucraft} sound registry:
 * <ul>
 *   <li>start clap — {@code jujutsucraft:clap} (activation cue, Req 3.1)</li>
 *   <li>entity cut — {@code jujutsucraft:crush} (beam/shard flesh hit, Req 6.5)</li>
 *   <li>block cut — {@code jujutsucraft:stone_crash} (terrain carve, Req 6.6)</li>
 *   <li>shard whoosh — {@code jujutsucraft:sword_sweep} (shard acceleration, Req 16.1)</li>
 *   <li>shard hit — {@code jujutsucraft:strong_hit} (shard pierce, Req 16.2)</li>
 * </ul>
 *
 * <p>Requirements: 3.1, 6.5, 6.6, 16.1, 16.2.
 */
public final class SoundRouter {

    private static final ResourceLocation START_CLAP = new ResourceLocation("jujutsucraft", "clap");
    private static final ResourceLocation ENTITY_CUT = new ResourceLocation("jujutsucraft", "crush");
    private static final ResourceLocation BLOCK_CUT = new ResourceLocation("jujutsucraft", "stone_crash");
    private static final ResourceLocation SHARD_WHOOSH = new ResourceLocation("jujutsucraft", "sword_sweep");
    private static final ResourceLocation SHARD_HIT = new ResourceLocation("jujutsucraft", "strong_hit");
    private static final ResourceLocation FULL_CHARGE_EXPLODE = new ResourceLocation("minecraft", "entity.generic.explode");
    private static final ResourceLocation FULL_CHARGE_BLAST = new ResourceLocation("minecraft", "entity.firework_rocket.large_blast");

    private SoundRouter() {
    }

    /**
     * Plays the {@code jujutsucraft:clap} activation cue once at the caster's position.
     * No-op on the client, for a null caster/level, or if the sound cannot be resolved.
     * (Req 3.1)
     */
    public static void playStartClap(LevelAccessor level, Entity caster) {
        if (caster == null) {
            return;
        }
        broadcast(level, caster.getX(), caster.getY(), caster.getZ(), START_CLAP, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /**
     * Plays the entity-cut sound at a struck living entity's position. (Req 6.5)
     */
    public static void playEntityCut(LevelAccessor level, Entity target) {
        if (target == null) {
            return;
        }
        playEntityCut(level, target.getX(), target.getY(), target.getZ());
    }

    /**
     * Plays the entity-cut sound at the given world position. (Req 6.5)
     */
    public static void playEntityCut(LevelAccessor level, double x, double y, double z) {
        broadcast(level, x, y, z, ENTITY_CUT, SoundSource.NEUTRAL, 0.6F, randomPitch(0.9F, 0.5F));
    }

    /**
     * Plays the block-cut sound at a destroyed block's position. (Req 6.6)
     */
    public static void playBlockCut(LevelAccessor level, BlockPos pos) {
        if (pos == null) {
            return;
        }
        playBlockCut(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /**
     * Plays the block-cut sound at the given world position. (Req 6.6)
     */
    public static void playBlockCut(LevelAccessor level, double x, double y, double z) {
        broadcast(level, x, y, z, BLOCK_CUT, SoundSource.BLOCKS, 0.5F, randomPitch(0.9F, 0.4F));
    }

    /**
     * Plays the whoosh sound as a shard accelerates toward its steering target. (Req 16.1)
     */
    public static void shardWhoosh(Entity shard) {
        if (shard == null) {
            return;
        }
        broadcast(shard.level(), shard.getX(), shard.getY(), shard.getZ(), SHARD_WHOOSH, SoundSource.NEUTRAL, 0.4F,
                randomPitch(1.2F, 0.3F));
    }

    /**
     * Plays the hit sound at a shard's pierce position. (Req 16.2)
     */
    public static void shardHit(Entity shard) {
        if (shard == null) {
            return;
        }
        broadcast(shard.level(), shard.getX(), shard.getY(), shard.getZ(), SHARD_HIT, SoundSource.NEUTRAL, 0.7F,
                randomPitch(1.0F, 0.4F));
    }

    /**
     * Plays the hit sound at an explicit position (e.g. resolved pierce point). (Req 16.2)
     */
    public static void shardHit(LevelAccessor level, Vec3 pos) {
        if (pos == null) {
            return;
        }
        broadcast(level, pos.x, pos.y, pos.z, SHARD_HIT, SoundSource.NEUTRAL, 0.7F, randomPitch(1.0F, 0.4F));
    }

    /** Plays the base-style full-charge pop around the caster. */
    public static void playFullCharge(LevelAccessor level, Entity caster) {
        if (caster == null) {
            return;
        }
        double x = caster.getX();
        double y = caster.getY() + caster.getBbHeight() * 0.5D;
        double z = caster.getZ();
        broadcast(level, x, y, z, FULL_CHARGE_EXPLODE, SoundSource.PLAYERS, 0.9F, 1.05F);
        broadcast(level, x, y, z, FULL_CHARGE_BLAST, SoundSource.PLAYERS, 1.0F, 1.25F);
    }

    /**
     * Resolves a sound null-safely and broadcasts it server-side. Skips silently when the level is
     * absent, client-side, or the sound cannot be resolved.
     */
    private static void broadcast(LevelAccessor level, double x, double y, double z, ResourceLocation id,
                                  SoundSource source, float volume, float pitch) {
        if (!(level instanceof Level serverLevel) || serverLevel.isClientSide()) {
            return;
        }
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(id);
        if (sound == null) {
            return;
        }
        serverLevel.playSound(null, BlockPos.containing(x, y, z), sound, source, volume, pitch);
    }

    private static float randomPitch(float base, float spread) {
        return base + (float) (Math.random() * spread) - spread * 0.5F;
    }
}
