package net.mcreator.jujutsucraft.addon;

import net.mcreator.jujutsucraft.addon.limb.LimbEntityRegistry;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.mcreator.jujutsucraft.addon.tenshadows.client.renderer.OrochiRenderer;
import net.mcreator.jujutsucraft.addon.tenshadows.client.renderer.OxRenderer;
import net.mcreator.jujutsucraft.addon.tenshadows.client.renderer.RabbitWaveRenderer;
import net.mcreator.jujutsucraft.addon.tenshadows.client.renderer.ShadowHoundRenderer;
import net.mcreator.jujutsucraft.addon.tenshadows.client.renderer.ShadowZoneRenderer;
import net.mcreator.jujutsucraft.addon.tenshadows.client.renderer.TongueRenderer;
import net.mcreator.jujutsucraft.addon.yuta.YutaFakePlayerRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class YutaClientEntityRenderers {
    private YutaClientEntityRenderers() {
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer((EntityType)LimbEntityRegistry.YUTA_FAKE_PLAYER.get(), YutaFakePlayerRenderer::new);
        event.registerEntityRenderer(TenShadowsEntities.SHADOW_HOUND.get(), ShadowHoundRenderer::new);
        event.registerEntityRenderer(TenShadowsEntities.SHADOW_ZONE.get(), ShadowZoneRenderer::new);
        event.registerEntityRenderer(TenShadowsEntities.OROCHI.get(), OrochiRenderer::new);
        event.registerEntityRenderer(TenShadowsEntities.OX.get(), OxRenderer::new);
        event.registerEntityRenderer(TenShadowsEntities.RABBIT_WAVE.get(), RabbitWaveRenderer::new);
        event.registerEntityRenderer(TenShadowsEntities.TONGUE.get(), TongueRenderer::new);
    }
}
