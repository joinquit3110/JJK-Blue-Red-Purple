package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

import net.mcreator.jujutsucraft.JujutsucraftMod;
import net.mcreator.jujutsucraft.procedures.SetupAnimationsProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.PacketDistributor;

public final class TenShadowsPlayerAnimations {
    private static final String KEY_CLEAR_AT = "jjkbrp_ts_animation_clear_at";
    public static final String CLEAR_ANIMATION = "jjkbrp_ts_clear_animation";

    private TenShadowsPlayerAnimations() {
    }

    public static void play(LivingEntity living, String animation) {
        if (!(living instanceof ServerPlayer player)) {
            return;
        }
        SetupAnimationsProcedure.JujutsucraftModAnimationMessage ownMessage =
                new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animation, player.getId(), true);
        JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> player), ownMessage);
        JujutsucraftMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY.with(() -> player),
                new SetupAnimationsProcedure.JujutsucraftModAnimationMessage(animation, player.getId(), true));
    }

    public static void playLoop(LivingEntity living, String animation) {
        if (living != null) {
            living.getPersistentData().remove(KEY_CLEAR_AT);
        }
        play(living, animation);
    }

    public static void playRelease(LivingEntity living, String animation, int clearAfterTicks) {
        if (living == null) {
            return;
        }
        play(living, animation);
        living.getPersistentData().putLong(KEY_CLEAR_AT,
                living.level().getGameTime() + Math.max(1, clearAfterTicks));
    }

    public static void tick(LivingEntity living) {
        if (living == null || !living.getPersistentData().contains(KEY_CLEAR_AT)) {
            return;
        }
        if (living.level().getGameTime() >= living.getPersistentData().getLong(KEY_CLEAR_AT)) {
            living.getPersistentData().remove(KEY_CLEAR_AT);
            play(living, CLEAR_ANIMATION);
        }
    }

    public static void clear(LivingEntity living) {
        if (living != null) {
            living.getPersistentData().remove(KEY_CLEAR_AT);
        }
        play(living, CLEAR_ANIMATION);
    }
}
