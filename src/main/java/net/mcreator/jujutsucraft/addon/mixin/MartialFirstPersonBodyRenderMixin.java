package net.mcreator.jujutsucraft.addon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import net.mcreator.jujutsucraft.addon.ClientPacketHandler;
import net.mcreator.jujutsucraft.addon.combat.ComboState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class MartialFirstPersonBodyRenderMixin {
    @Inject(method = {"render", "m_7392_"}, at = @At("HEAD"),
            cancellable = true, remap = false, require = 0)
    private void jjkbrp$hideMartialFirstPersonBody(AbstractClientPlayer player, float entityYaw,
                                                   float partialTicks, PoseStack poseStack,
                                                   MultiBufferSource buffer, int packedLight,
                                                   CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || player != mc.player) return;
        if (FirstPersonMode.isFirstPersonPass()) return;
        boolean firstPerson = mc.options != null && mc.options.getCameraType().isFirstPerson();
        if (!firstPerson) return;
        if (jjkbrp$isMartialFirstPersonActive()) {
            ci.cancel();
        }
    }

    @Unique
    private static boolean jjkbrp$isMartialFirstPersonActive() {
        if (!ClientPacketHandler.ClientMartialCache.isFresh(3500L)) return false;
        int state = ClientPacketHandler.ClientMartialCache.state;
        return state == ComboState.GRAB_STARTUP.ordinal()
                || state == ComboState.GRAB_HOLD.ordinal()
                || state == ComboState.GRAB_THROW.ordinal()
                || state == ComboState.BEATDOWN.ordinal()
                || state == ComboState.BEATDOWN_FINISHER.ordinal()
                || state == ComboState.COUNTER_BEATDOWN.ordinal()
                || ClientPacketHandler.ClientMartialCache.clashFresh();
    }
}
