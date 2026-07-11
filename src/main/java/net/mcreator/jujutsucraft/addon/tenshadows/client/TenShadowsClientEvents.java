package net.mcreator.jujutsucraft.addon.tenshadows.client;

import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.addon.tenshadows.net.TenShadowsInputPacket;
import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadJumpChargeClientState;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TenShadowsClientEvents {
    private static boolean previousCrouch;
    private static boolean previousAttack;

    private TenShadowsClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        boolean crouch = minecraft.options.keyShift.isDown();
        boolean attack = minecraft.options.keyAttack.isDown();
        send(crouch, crouch && !previousCrouch, attack && !previousAttack);
        NueRideController.tickClientRider(minecraft.player, new NueRideController.ControlInput(
                (minecraft.options.keyUp.isDown() ? 1.0F : 0.0F)
                        - (minecraft.options.keyDown.isDown() ? 1.0F : 0.0F),
                (minecraft.options.keyRight.isDown() ? 1.0F : 0.0F)
                        - (minecraft.options.keyLeft.isDown() ? 1.0F : 0.0F),
                minecraft.options.keyJump.isDown(), minecraft.options.keySprint.isDown()));
        ToadJumpChargeClientState.tick(minecraft.player.getVehicle() instanceof ToadEntity);
        previousCrouch = crouch;
        previousAttack = attack;
    }

    private static void send(boolean crouch, boolean crouchEdge, boolean attackEdge) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        float forward = (minecraft.options.keyUp.isDown() ? 1.0F : 0.0F)
                - (minecraft.options.keyDown.isDown() ? 1.0F : 0.0F);
        float strafe = (minecraft.options.keyRight.isDown() ? 1.0F : 0.0F)
                - (minecraft.options.keyLeft.isDown() ? 1.0F : 0.0F);
        ModNetworking.CHANNEL.sendToServer(new TenShadowsInputPacket(crouch, crouchEdge,
                minecraft.options.keyJump.isDown(), minecraft.options.keySprint.isDown(),
                forward, strafe, minecraft.options.keyAttack.isDown(), attackEdge));
    }

    /** Gives every original-model Ten Shadows summon a visible shadow-emergence model animation. */
    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(event.getEntity().getType());
        if (!event.getEntity().getType().is(TenShadowsData.TEN_SHADOWS_TAG)
                || (typeId != null && "divine_dog_totality".equals(typeId.getPath()))
                || event.getEntity().tickCount >= 9) {
            return;
        }
        float progress = Mth.clamp((event.getEntity().tickCount + event.getPartialTick()) / 9.0F,
                0.0F, 1.0F);
        float eased = progress * progress * (3.0F - 2.0F * progress);
        float scale = 0.18F + eased * 0.82F;
        event.getPoseStack().scale(scale, scale, scale);
    }
}
