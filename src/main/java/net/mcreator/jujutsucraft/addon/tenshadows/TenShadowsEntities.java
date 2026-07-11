package net.mcreator.jujutsucraft.addon.tenshadows;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowHoundEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowZoneEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi.OrochiEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class TenShadowsEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(
            ForgeRegistries.ENTITY_TYPES, "jjkblueredpurple");

    public static final RegistryObject<EntityType<ShadowHoundEntity>> SHADOW_HOUND = TYPES.register(
            "shadow_hound", () -> EntityType.Builder.<ShadowHoundEntity>of(ShadowHoundEntity::new, MobCategory.MISC)
                    .sized(1.35F, 1.15F).fireImmune().clientTrackingRange(12).updateInterval(1)
                    .build("shadow_hound"));
    public static final RegistryObject<EntityType<ShadowZoneEntity>> SHADOW_ZONE = TYPES.register(
            "shadow_zone", () -> EntityType.Builder.<ShadowZoneEntity>of(ShadowZoneEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F).fireImmune().noSummon().clientTrackingRange(8).updateInterval(10)
                    .build("shadow_zone"));
    public static final RegistryObject<EntityType<OrochiEntity>> OROCHI = TYPES.register(
            "orochi_manifestation", () -> EntityType.Builder.<OrochiEntity>of(OrochiEntity::new, MobCategory.MISC)
                    .sized(1.4F, 2.0F).fireImmune().clientTrackingRange(16).updateInterval(1)
                    .build("orochi_manifestation"));
    public static final RegistryObject<EntityType<OxEntity>> OX = TYPES.register(
            "piercing_ox_manifestation", () -> EntityType.Builder.<OxEntity>of(OxEntity::new, MobCategory.MISC)
                    .sized(2.4F, 2.1F).fireImmune().clientTrackingRange(16).updateInterval(1)
                    .build("piercing_ox_manifestation"));
    public static final RegistryObject<EntityType<RabbitWaveEntity>> RABBIT_WAVE = TYPES.register(
            "rabbit_wave", () -> EntityType.Builder.<RabbitWaveEntity>of(RabbitWaveEntity::new, MobCategory.MONSTER)
                    .sized(3.6F, 1.4F).fireImmune().clientTrackingRange(14).updateInterval(1)
                    .build("rabbit_wave"));
    public static final RegistryObject<EntityType<TongueEntity>> TONGUE = TYPES.register(
            "toad_tongue", () -> EntityType.Builder.<TongueEntity>of(TongueEntity::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F).clientTrackingRange(12).updateInterval(1)
                    .build("toad_tongue"));

    private TenShadowsEntities() {
    }
}
