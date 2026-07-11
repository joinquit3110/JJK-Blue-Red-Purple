package net.mcreator.jujutsucraft.addon.tenshadows.ability.toad;

import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only presentation for a player carried inside a normal Toad. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ToadClientEvents {
    private ToadClientEvents() {
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == event.getEntity()
                && minecraft.options.getCameraType().isFirstPerson()
                && event.getEntity().getVehicle() instanceof ToadEntity) {
            event.setCanceled(true);
        }
    }
}
