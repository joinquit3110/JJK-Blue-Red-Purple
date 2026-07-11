package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class TenShadowsMountMessageMixin {
    @Inject(method = {"handleSetEntityPassengersPacket", "m_6403_"}, at = @At("TAIL"),
            remap = false, require = 0)
    private void jjkbrp$hideShiftDismountHint(ClientboundSetPassengersPacket packet, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (TenShadowsRideControl.suppressesOnboardMessage(minecraft.player)) {
            minecraft.gui.setOverlayMessage(Component.empty(), false);
        }
    }

    @Redirect(method = "handleSetEntityPassengersPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/GameNarrator;sayNow(Lnet/minecraft/network/chat/Component;)V"),
            remap = false, require = 0)
    private void jjkbrp$hideShiftDismountNarrationDev(GameNarrator narrator, Component message) {
        narrateUnlessControlled(narrator, message);
    }

    @Redirect(method = "m_6403_", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/GameNarrator;m_168785_(Lnet/minecraft/network/chat/Component;)V"),
            remap = false, require = 0)
    private void jjkbrp$hideShiftDismountNarrationRuntime(GameNarrator narrator, Component message) {
        narrateUnlessControlled(narrator, message);
    }

    private static void narrateUnlessControlled(GameNarrator narrator, Component message) {
        if (!TenShadowsRideControl.suppressesOnboardMessage(Minecraft.getInstance().player)) {
            narrator.sayNow(message);
        }
    }
}
