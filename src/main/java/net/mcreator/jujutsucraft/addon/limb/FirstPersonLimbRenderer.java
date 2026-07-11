package net.mcreator.jujutsucraft.addon.limb;

import net.mcreator.jujutsucraft.addon.limb.ClientLimbCache;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthClientState;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * First-person held-item suppression for the local player's missing/regrowing arms.
 *
 * <p>The arm tissue itself is drawn by {@link net.mcreator.jujutsucraft.addon.mixin.LimbFirstPersonArmMixin},
 * which redirects the vanilla empty-hand first-person arm render. This handler only hides an item
 * still held in a missing/regrowing hand so it does not float in front of the camera. It must
 * <em>not</em> cancel the empty-hand render, otherwise the vanilla arm path (and therefore the tissue
 * mixin) would never run.</p>
 */
@Mod.EventBusSubscriber(modid="jjkblueredpurple", value={Dist.CLIENT}, bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class FirstPersonLimbRenderer {

    private FirstPersonLimbRenderer() {
    }

    /**
     * Hides the held item in first person when the holding arm is missing/regrowing.
     *
     * @param event Forge first-person hand (held item) render event
     */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        HumanoidArm mainArm = player.getMainArm();
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
        LimbType type = arm == HumanoidArm.RIGHT ? LimbType.RIGHT_ARM : LimbType.LEFT_ARM;
        int id = player.getId();
        ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(id);
        LimbState state = snapshot != null ? snapshot.getState(type) : LimbState.INTACT;
        boolean missing = state == LimbState.SEVERED || state == LimbState.REVERSING
                || LimbRegrowthClientState.isInClothingDelay(id, type);
        // Only suppress a held item. The empty-hand arm render must proceed so LimbFirstPersonArmMixin
        // can draw the tissue (or hide the severed arm) on the correctly posed first-person arm.
        if (missing && !event.getItemStack().isEmpty()) {
            event.setCanceled(true);
        }
    }
}
