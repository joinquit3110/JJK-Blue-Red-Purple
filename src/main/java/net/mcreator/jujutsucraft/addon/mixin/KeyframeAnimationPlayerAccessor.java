package net.mcreator.jujutsucraft.addon.mixin;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = KeyframeAnimationPlayer.class, remap = false)
public interface KeyframeAnimationPlayerAccessor {
    @Accessor("firstPersonConfiguration")
    void jjkbrp$setFirstPersonConfiguration(FirstPersonConfiguration configuration);

    @Accessor("firstPersonMode")
    void jjkbrp$setFirstPersonMode(FirstPersonMode mode);
}
