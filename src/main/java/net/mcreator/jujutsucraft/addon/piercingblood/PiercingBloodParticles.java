package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for the Piercing Blood {@link SimpleParticleType}s (Requirement 17.1).
 *
 * <p>The {@link #PARTICLES} {@link DeferredRegister} is registered on the mod event bus in
 * task 10.2 ({@code BlueRedPurpleNukeMod}); this class only declares the registry entries.</p>
 */
public final class PiercingBloodParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create((IForgeRegistry) ForgeRegistries.PARTICLE_TYPES, (String) "jjkblueredpurple");

    public static final RegistryObject<SimpleParticleType> BLOOD_GLOW = PARTICLES.register("blood_glow", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> BLOOD_ARROW = PARTICLES.register("blood_arrow", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> BLOOD_IMPACT_FLASH = PARTICLES.register("blood_impact_flash", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> BLOOD_ENTITY_IMPACT = PARTICLES.register("blood_entity_impact", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> BLOOD_BLOCK_IMPACT = PARTICLES.register("blood_block_impact", () -> new SimpleParticleType(false));

    private PiercingBloodParticles() {
    }
}
