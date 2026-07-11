package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Addon-owned, gravity-free sprites for the Piercing Water presentation. */
public final class PiercingWaterParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(
            ForgeRegistries.PARTICLE_TYPES, "jjkblueredpurple");

    public static final RegistryObject<SimpleParticleType> GLOW = particle("piercing_water_glow");
    public static final RegistryObject<SimpleParticleType> ENTITY_IMPACT = particle("piercing_water_entity_impact");
    public static final RegistryObject<SimpleParticleType> BLOCK_IMPACT = particle("piercing_water_block_impact");

    private PiercingWaterParticles() {
    }

    private static RegistryObject<SimpleParticleType> particle(String name) {
        return PARTICLES.register(name, () -> new SimpleParticleType(false));
    }
}
