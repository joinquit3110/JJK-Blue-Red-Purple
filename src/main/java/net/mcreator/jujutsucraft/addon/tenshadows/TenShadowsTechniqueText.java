package net.mcreator.jujutsucraft.addon.tenshadows;

import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/** Routes Ten Shadows variants through the addon's standard world-space technique text box. */
public final class TenShadowsTechniqueText {
    private static final int TEXT_COLOR = 0xFFFFFFFF;

    private TenShadowsTechniqueText() {
    }

    public static void show(LivingEntity caster, TenShadowsMove move) {
        if (caster == null || move == null) {
            return;
        }
        showLiteral(caster, displayName(move), baseTechniqueColor(move));
    }

    /** Canonical name shared by the original HUD, skill wheel and technique text box. */
    public static String displayName(TenShadowsMove move) {
        if (move == null) {
            return "";
        }
        return switch (move) {
            case SHADOW_HOUNDS -> "Divine Dog: Shadow Hounds";
            case REVEAL -> "Divine Dog: Reveal";
            case FALL_COVER -> "Ten Shadows: Fall Cover";
            case ELEPHANT_CATCH -> "Max Elephant: Falling Catch";
            case RABBIT_SURF -> "Rabbit Escape: Surf Wave";
            // Plain Shift must retain the original Elephant name; only look-down becomes Piercing Water.
            case ELEPHANT_STOMP -> "Max Elephant";
            case PIERCING_WATER -> "Max Elephant: Piercing Water";
            case OROCHI_GRAB -> "Great Serpent: Constrict";
            case TOAD_TRAP -> "Toad: Tongue Trap";
            case OX_CHARGE -> "Piercing Ox: Charge";
            case OX_RIDE -> "Piercing Ox: Unbroken Drive";
        };
    }

    public static void showFallCover(LivingEntity caster, boolean nue) {
        int color = nue
                ? baseTechniqueColor("entity.jujutsucraft.nue", 8.0D)
                : baseTechniqueColor(TenShadowsMove.RABBIT_SURF);
        showLiteral(caster, nue ? "Nue: Falling Wings" : "Rabbit Escape: Rising Wave", color);
    }

    private static int baseTechniqueColor(TenShadowsMove move) {
        return switch (move) {
            case SHADOW_HOUNDS, REVEAL -> baseTechniqueColor("entity.jujutsucraft.divine_dog_black", 6.0D);
            case FALL_COVER, RABBIT_SURF -> baseTechniqueColor("entity.jujutsucraft.rabbit_escape", 12.0D);
            case ELEPHANT_CATCH, ELEPHANT_STOMP, PIERCING_WATER ->
                    baseTechniqueColor("entity.jujutsucraft.max_elephant", 11.0D);
            case OROCHI_GRAB -> baseTechniqueColor("entity.jujutsucraft.great_serpent", 9.0D);
            case TOAD_TRAP -> baseTechniqueColor("entity.jujutsucraft.toad", 10.0D);
            case OX_CHARGE, OX_RIDE -> baseTechniqueColor("entity.jujutsucraft.piercing_ox", 14.0D);
        };
    }

    private static int baseTechniqueColor(String translationKey, double selectId) {
        String normalSummonName = Component.translatable(translationKey).getString();
        return ModNetworking.techniqueTextBoxColor(normalSummonName, false, false, selectId);
    }

    private static void showLiteral(LivingEntity caster, String name, int bgColor) {
        if (caster == null) {
            return;
        }
        ModNetworking.showTechniqueNameTextBox(caster, name, bgColor, TEXT_COLOR, true);
        ModNetworking.protectTechniqueTextBox(caster, ModNetworking.TECHNIQUE_NAME_TEXTBOX_TICKS);
    }
}
