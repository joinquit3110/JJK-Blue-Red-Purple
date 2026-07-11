package net.mcreator.jujutsucraft.addon.tenshadows.client;

import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.Minecraft;

/** Local-only visibility helpers for riding inside a Toad without obstructing first person. */
public final class ToadFirstPersonView {
    private ToadFirstPersonView() {
    }

    public static boolean hidesBody(ToadEntity toad) {
        Minecraft minecraft = Minecraft.getInstance();
        return toad != null && minecraft.player != null
                && minecraft.player.getVehicle() == toad
                && toad.hasPassenger(minecraft.player)
                && minecraft.options.getCameraType().isFirstPerson();
    }
}
