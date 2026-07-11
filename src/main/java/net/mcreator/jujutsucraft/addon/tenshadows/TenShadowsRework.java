package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraftforge.eventbus.api.IEventBus;

public final class TenShadowsRework {
    private TenShadowsRework() {
    }

    public static void register(IEventBus modBus) {
        TenShadowsEntities.TYPES.register(modBus);
        TenShadowsSounds.SOUNDS.register(modBus);
    }
}
