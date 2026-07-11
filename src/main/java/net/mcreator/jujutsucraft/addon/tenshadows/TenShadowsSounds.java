package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class TenShadowsSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(
            ForgeRegistries.SOUND_EVENTS, "jjkblueredpurple");
    public static final RegistryObject<SoundEvent> SHADOW_LAUNCH = sound("shadow_launch");
    public static final RegistryObject<SoundEvent> SHADOW_IMPACT = sound("shadow_impact");
    public static final RegistryObject<SoundEvent> WATER_CHARGE = sound("water_charge");
    public static final RegistryObject<SoundEvent> WATER_FIRE = sound("water_fire");
    public static final RegistryObject<SoundEvent> TONGUE_SNAP = sound("tongue_snap");
    public static final RegistryObject<SoundEvent> OX_RUMBLE = sound("ox_rumble");
    public static final RegistryObject<SoundEvent> OROCHI_BITE = sound("orochi_bite");

    private TenShadowsSounds() {
    }

    private static RegistryObject<SoundEvent> sound(String path) {
        ResourceLocation id = new ResourceLocation("jjkblueredpurple", path);
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(id));
    }
}
