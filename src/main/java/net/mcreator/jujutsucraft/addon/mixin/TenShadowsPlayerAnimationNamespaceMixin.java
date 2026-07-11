package net.mcreator.jujutsucraft.addon.mixin;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import java.util.Set;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsPlayerAnimations;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.SetupAnimationsProcedure", remap = false)
public abstract class TenShadowsPlayerAnimationNamespaceMixin {
    private static final Set<String> JJKBRP_TEN_SHADOWS_ANIMATIONS = Set.of(
            "ox_ride", "ox_ride_release", "rabbit_surf", "rabbit_surf_release",
            "elephant_catch_ride", "elephant_catch_land",
            "toad_inside", "toad_inside_release", "nue_ride", "nue_recovery_ride", "nue_giant_ride",
            "piercing_water_charge", "piercing_water_release");

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "setAnimationClientside", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$loadTenShadowsAnimation(Player player, String animation, boolean override,
                                                       CallbackInfo ci) {
        if (player.getVehicle() instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE
                && !"ox_ride".equals(animation) && !"ox_ride_release".equals(animation)) {
            // Keep the single PlayerAnimator ride clip active; adding a second PlayerModel fallback
            // doubles the rotations and folds the rider's arms into their face.
            ci.cancel();
            return;
        }
        if (!JJKBRP_TEN_SHADOWS_ANIMATIONS.contains(animation)
                || !(player instanceof AbstractClientPlayer clientPlayer)) {
            if (TenShadowsPlayerAnimations.CLEAR_ANIMATION.equals(animation)
                    && player instanceof AbstractClientPlayer clearPlayer) {
                ModifierLayer clearLayer = (ModifierLayer)PlayerAnimationAccess
                        .getPlayerAssociatedData(clearPlayer)
                        .get(new ResourceLocation("jujutsucraft", "player_animation"));
                if (clearLayer != null) {
                    clearLayer.setAnimation(null);
                }
                ci.cancel();
            }
            return;
        }
        ModifierLayer layer = (ModifierLayer)PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer)
                .get(new ResourceLocation("jujutsucraft", "player_animation"));
        if (layer != null && (override || !layer.isActive())) {
            KeyframeAnimation clip = PlayerAnimationRegistry.getAnimation(
                    new ResourceLocation("jjkblueredpurple", animation));
            if (clip == null) {
                clip = PlayerAnimationRegistry.getAnimation(new ResourceLocation("jujutsucraft", animation));
            }
            if (clip != null) {
                layer.setAnimation((IAnimation)new KeyframeAnimationPlayer(clip));
            } else {
                // Never leave a previous looping ride pose active when an optional clip is missing.
                layer.setAnimation(null);
            }
        }
        ci.cancel();
    }
}
