package net.mcreator.jujutsucraft.addon.mixin;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.core.util.Ease;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Crossfades beatdown punch animations on the local/remote player so the x16 flurry transitions
 * smoothly instead of snapping between clips.
 *
 * <p>The base mod's {@code SetupAnimationsProcedure.setAnimationClientside} starts each kosmx player
 * animation with the no-fade {@code ModifierLayer.setAnimation(IAnimation)} overload, so every
 * re-triggered punch jumps straight to its first keyframe. This redirect swaps in the faded overload
 * ({@code setAnimation(IAnimation, AbstractFadeModifier)}) for the addon's beatdown clips only, blending
 * from the current pose over a short, gamerule-configurable window.</p>
 */
@Mixin(targets = {"net.mcreator.jujutsucraft.procedures.SetupAnimationsProcedure"}, remap = false)
public class PlayerAnimationFadeMixin {
    /** Beatdown attacker/victim animation ids that should crossfade between hits. */
    private static final Set<String> JJKBRP_BEATDOWN_ANIMS = Set.copyOf(List.of(
            ComboConstants.ANIM_BEATDOWN_CROSS_L, ComboConstants.ANIM_BEATDOWN_CROSS_R,
            ComboConstants.ANIM_BEATDOWN_HOOK_L, ComboConstants.ANIM_BEATDOWN_HOOK_R,
            ComboConstants.ANIM_BEATDOWN_JAB_L, ComboConstants.ANIM_BEATDOWN_JAB_R,
            ComboConstants.ANIM_BEATDOWN_SWORD_R_1, ComboConstants.ANIM_BEATDOWN_SWORD_R_2,
            ComboConstants.ANIM_BEATDOWN_SWORD_L_1, ComboConstants.ANIM_BEATDOWN_SWORD_L_2,
            ComboConstants.ANIM_BEATDOWN_SWORD_BOTH_1, ComboConstants.ANIM_BEATDOWN_SWORD_BOTH_2,
            ComboConstants.ANIM_BEATDOWN_SWORD_BOTH_3, ComboConstants.ANIM_BEATDOWN_SWORD_BOTH_4,
            ComboConstants.ANIM_BEATDOWN_HEAVY_R, ComboConstants.ANIM_BEATDOWN_JUMPKICK_R,
            ComboConstants.ANIM_THROW, ComboConstants.ANIM_GRAB_SWORD_THROW_R,
            ComboConstants.ANIM_GRAB_SWORD_THROW_L, ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_L,
            ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_R, ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_L,
            ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_R, ComboConstants.ANIM_BEATDOWN_SLASH_OVERHEAD_R,
            ComboConstants.ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS,
            ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_L_HOLD,
            ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_R_HOLD,
            ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_L_HOLD,
            ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_R_HOLD,
            ComboConstants.ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD,
            ComboConstants.ANIM_BEATDOWN_COOLHEAVY_HOLD,
            ComboConstants.ANIM_BEATDOWN_VICTIM_CROSS_L, ComboConstants.ANIM_BEATDOWN_VICTIM_CROSS_R,
            ComboConstants.ANIM_BEATDOWN_VICTIM_HOOK_L, ComboConstants.ANIM_BEATDOWN_VICTIM_HOOK_R,
            ComboConstants.ANIM_BEATDOWN_VICTIM_JAB_L, ComboConstants.ANIM_BEATDOWN_VICTIM_JAB_R,
            ComboConstants.ANIM_BEATDOWN_VICTIM_COOLHEAVY,
            ComboConstants.ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD));
    private static final Set<String> JJKBRP_CUTSCENE_FADE_ANIMS = Set.of(
            "gojo_revival", "gojo_flight", "gojo_flight_reverse",
            "gojo_flight_to_revival_bridge", "gojo_revival_after_flight",
            "gojo_flight_intro");
    private static final Set<String> JJKBRP_NEAR_DEATH_FADE_ANIMS = Set.of(
            "honored_2", "honored_2_hold", "honored_3", "honored_4",
            "honored_4_hold", "honored_4_mid_hold", "honored_4_land");
    private static final Set<String> JJKBRP_FIRST_PERSON_ANIMS = Set.of(
            ComboConstants.ANIM_GRAB_1, ComboConstants.ANIM_GRAB_HOLD,
            ComboConstants.ANIM_GRAB_SWORD_R, ComboConstants.ANIM_GRAB_SWORD_R_HOLD,
            ComboConstants.ANIM_GRAB_SWORD_L, ComboConstants.ANIM_GRAB_SWORD_L_HOLD,
            ComboConstants.ANIM_GRAB_SWORD_THROW_R, ComboConstants.ANIM_GRAB_SWORD_THROW_L,
            ComboConstants.ANIM_VICTIM_GRAB_1, ComboConstants.ANIM_VICTIM_GRAB_1_HOLD,
            "guard_deflect_r", "guard_deflect_l",
            "gojo_revival", "gojo_flight", "gojo_flight_reverse",
            "gojo_flight_to_revival_bridge", "gojo_revival_after_flight",
            "gojo_flight_intro",
            "honored_1", "honored_2", "honored_2_hold", "honored_3", "honored_4",
            "honored_4_hold", "honored_4_mid_hold", "honored_4_land");
    private static final ResourceLocation JJKBRP_PLAYER_ANIMATION_LAYER =
            new ResourceLocation("jujutsucraft", "player_animation");
    private static final Map<UUID, String> JJKBRP_STATIC_HOLD_ACTIVE_ANIMS = new HashMap<>();
    private static final Map<UUID, NearDeathAnimationState> JJKBRP_NEAR_DEATH_ACTIVE_ANIMS = new HashMap<>();
    /**
     * Near-death phase clips (honored_*) are authored so each clip's final keyframe pose exactly
     * matches the next clip's first keyframe (verified: honored_2->3, honored_3->4,
     * honored_4->mid_hold and mid_hold->land are all frame-perfect; honored_1->2 is aligned in the
     * animation files). Because the poses are continuous, we must NOT crossfade these transitions.
     *
     * <p>The phase clips also end exactly on their swap tick (e.g. honored_2 is 8.8s = 176 ticks and
     * is replaced after 176 ticks). At that instant the outgoing {@code KeyframeAnimationPlayer} has
     * already reached the end of its timeline, so {@code replaceAnimationWithFade} has no live source
     * pose to blend from and falls back to the vanilla/base model pose. Fading from the vanilla pose
     * into a far-from-vanilla clip (honored_3 lies back at body=-86, honored_4 raises the arms) is the
     * visible "snap" reported between phase 2->3 and 3->4. A direct {@code setAnimation} (fade 0)
     * starts the next clip on its first keyframe, which already equals the currently displayed pose,
     * so the hand-off is seamless.</p>
     */
    private static final int JJKBRP_NEAR_DEATH_TRANSITION_FADE_TICKS = 0;
    /**
     * Cutscene-entry blend for {@code honored_1}. Unlike the phase-to-phase swaps, the animation that
     * plays when the cutscene starts replaces whatever combat/idle pose the player was in, so a short
     * crossfade here smooths the hand-off into phase 1. This is safe from the vanilla-fallback snap
     * because honored_1's first keyframe already sits within a few degrees of the vanilla pose.
     */
    private static final int JJKBRP_NEAR_DEATH_ENTRY_FADE_TICKS = 4;
    private static final int JJKBRP_NEAR_DEATH_REPLAY_WINDOW_TICKS = 1600;

    @Inject(method = {"setAnimationClientside"}, at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$clearAnimation(Player player, String anim, boolean override, CallbackInfo ci) {
        if (!(player instanceof AbstractClientPlayer clientPlayer)) {
            return;
        }
        if (jjkbrp$isClearAnimation(anim)) {
            IAnimation animation = PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer)
                    .get(JJKBRP_PLAYER_ANIMATION_LAYER);
            if (animation instanceof ModifierLayer<?> layer) {
                ((ModifierLayer<IAnimation>) layer).setAnimation(null);
            }
            JJKBRP_STATIC_HOLD_ACTIVE_ANIMS.remove(clientPlayer.getUUID());
            JJKBRP_NEAR_DEATH_ACTIVE_ANIMS.remove(clientPlayer.getUUID());
            ci.cancel();
            return;
        }
        if (jjkbrp$shouldSuppressNearDeathReplay(clientPlayer, anim)) {
            ci.cancel();
        }
    }

    /**
     * Replaces the no-fade {@code setAnimation} call with a faded one for beatdown clips.
     *
     * @param instance the player's animation modifier layer
     * @param newAnimation the keyframe animation player being started
     * @param player the player whose animation is changing (captured from the target method)
     * @param anim the animation id being played
     * @param override whether the base mod is forcing a replay
     */
    @Redirect(method = {"setAnimationClientside"}, at = @At(value = "INVOKE", target = "Ldev/kosmx/playerAnim/api/layered/ModifierLayer;setAnimation(Ldev/kosmx/playerAnim/api/layered/IAnimation;)V"), remap = false)
    private static void jjkbrp$crossfadeBeatdown(ModifierLayer instance, IAnimation newAnimation, Player player, String anim, boolean override) {
        jjkbrp$configureFirstPerson(newAnimation, anim);
        UUID playerId = player != null ? player.getUUID() : null;
        boolean staticHold = jjkbrp$isStaticHoldAnimation(anim);
        if (playerId != null) {
            String activeStaticHold = JJKBRP_STATIC_HOLD_ACTIVE_ANIMS.get(playerId);
            if (staticHold && anim != null && anim.equals(activeStaticHold) && instance.isActive()) {
                return;
            }
            if (staticHold && anim != null) {
                JJKBRP_STATIC_HOLD_ACTIVE_ANIMS.put(playerId, anim);
            } else {
                JJKBRP_STATIC_HOLD_ACTIVE_ANIMS.remove(playerId);
            }
        }
        if (jjkbrp$isNearDeathAnimation(anim) && !JJKBRP_NEAR_DEATH_FADE_ANIMS.contains(anim)
                && !jjkbrp$isNearDeathEntryAnim(anim)) {
            instance.setAnimation(newAnimation);
            return;
        }
        int fade = PlayerAnimationFadeMixin.jjkbrp$fadeTicks(anim);
        if (fade > 0 && anim != null && (JJKBRP_BEATDOWN_ANIMS.contains(anim)
                || JJKBRP_CUTSCENE_FADE_ANIMS.contains(anim)
                || JJKBRP_NEAR_DEATH_FADE_ANIMS.contains(anim)
                || jjkbrp$isNearDeathEntryAnim(anim))) {
            instance.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, Ease.INOUTSINE), newAnimation);
        } else {
            instance.setAnimation(newAnimation);
        }
    }

    /**
     * Reads the configured crossfade length, defaulting safely when no value is synced.
     *
     * @return crossfade length in ticks
     */
    private static int jjkbrp$fadeTicks(String anim) {
        Minecraft mc = Minecraft.getInstance();
        if (jjkbrp$isNearDeathEntryAnim(anim)) {
            return JJKBRP_NEAR_DEATH_ENTRY_FADE_TICKS;
        }
        if (anim != null && JJKBRP_NEAR_DEATH_FADE_ANIMS.contains(anim)) {
            return JJKBRP_NEAR_DEATH_TRANSITION_FADE_TICKS;
        }
        if (jjkbrp$isNearDeathAnimation(anim)) {
            return 0;
        }
        if (anim != null && JJKBRP_BEATDOWN_ANIMS.contains(anim)) {
            return 0;
        }
        if (anim != null && JJKBRP_CUTSCENE_FADE_ANIMS.contains(anim)) {
            return 2;
        }
        if (jjkbrp$isSukunaSlashAnimation(anim) || jjkbrp$isStaticHoldAnimation(anim)) {
            return 0;
        }
        return AddonGameRules.clientIntValue(mc != null ? mc.level : null, AddonGameRules.BEATDOWN_ANIM_FADE_TICKS, 3);
    }

    private static boolean jjkbrp$isSukunaSlashAnimation(String anim) {
        return ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_L.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_R.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_L.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_R.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_OVERHEAD_R.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS.equals(anim);
    }

    private static boolean jjkbrp$isStaticHoldAnimation(String anim) {
        return ComboConstants.ANIM_VICTIM_GRAB_1.equals(anim)
                || ComboConstants.ANIM_VICTIM_GRAB_1_HOLD.equals(anim)
                || ComboConstants.ANIM_GRAB_HOLD.equals(anim)
                || ComboConstants.ANIM_GRAB_SWORD_R_HOLD.equals(anim)
                || ComboConstants.ANIM_GRAB_SWORD_L_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_L_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_HOOK_R_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_L_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_CROSS_R_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_COOLHEAVY_HOLD.equals(anim)
                || ComboConstants.ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD.equals(anim);
    }

    private static void jjkbrp$configureFirstPerson(IAnimation animation, String anim) {
        if (!(animation instanceof KeyframeAnimationPlayer player)
                || anim == null
                || (!JJKBRP_BEATDOWN_ANIMS.contains(anim) && !JJKBRP_FIRST_PERSON_ANIMS.contains(anim))) {
            return;
        }
        KeyframeAnimationPlayerAccessor accessor = (KeyframeAnimationPlayerAccessor) player;
        accessor.jjkbrp$setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
        accessor.jjkbrp$setFirstPersonConfiguration(
                new FirstPersonConfiguration(true, true, false, false));
    }

    private static boolean jjkbrp$isClearAnimation(String anim) {
        return "empty".equals(anim) || "reset".equals(anim);
    }

    private static boolean jjkbrp$isNearDeathAnimation(String anim) {
        return anim != null && (anim.startsWith("near_death_") || anim.startsWith("honored_"));
    }

    private static boolean jjkbrp$isNearDeathEntryAnim(String anim) {
        return "honored_1".equals(anim);
    }

    private static boolean jjkbrp$shouldSuppressNearDeathReplay(AbstractClientPlayer player, String anim) {
        int step = jjkbrp$nearDeathStep(anim);
        if (step <= 0) {
            return false;
        }
        UUID playerId = player.getUUID();
        long now = jjkbrp$clientGameTime();
        NearDeathAnimationState current = JJKBRP_NEAR_DEATH_ACTIVE_ANIMS.get(playerId);
        if (current != null && !current.isFresh(now)) {
            JJKBRP_NEAR_DEATH_ACTIVE_ANIMS.remove(playerId);
            current = null;
        }

        IAnimation animation = PlayerAnimationAccess.getPlayerAssociatedData(player)
                .get(JJKBRP_PLAYER_ANIMATION_LAYER);
        boolean layerActive = animation instanceof ModifierLayer<?> layer && layer.isActive();
        if (current != null && (step < current.step()
                || (step == current.step() && current.animation().equals(anim) && layerActive))) {
            return true;
        }

        JJKBRP_NEAR_DEATH_ACTIVE_ANIMS.put(playerId, new NearDeathAnimationState(anim, step, now));
        return false;
    }

    private static int jjkbrp$nearDeathStep(String anim) {
        if ("honored_1".equals(anim)) {
            return 10;
        }
        if ("honored_2".equals(anim)) {
            return 20;
        }
        if ("honored_2_hold".equals(anim)) {
            return 21;
        }
        if ("honored_3".equals(anim)) {
            return 30;
        }
        if ("honored_4".equals(anim)) {
            return 40;
        }
        if ("honored_4_hold".equals(anim)) {
            return 41;
        }
        if ("honored_4_mid_hold".equals(anim)) {
            return 42;
        }
        if ("honored_4_land".equals(anim)) {
            return 43;
        }
        return 0;
    }

    private static long jjkbrp$clientGameTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.level != null ? mc.level.getGameTime() : 0L;
    }

    private record NearDeathAnimationState(String animation, int step, long gameTime) {
        boolean isFresh(long now) {
            return now <= 0L || now - gameTime <= JJKBRP_NEAR_DEATH_REPLAY_WINDOW_TICKS;
        }
    }
}
