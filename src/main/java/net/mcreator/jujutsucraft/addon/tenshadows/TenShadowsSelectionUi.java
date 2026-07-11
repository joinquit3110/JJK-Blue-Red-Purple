package net.mcreator.jujutsucraft.addon.tenshadows;

import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Keeps JujutsuCraft's selected-skill HUD aligned with every live Shift route. */
public final class TenShadowsSelectionUi {
    private static final String KEY_SNAPSHOT_SELECT = "jjkbrp_ts_ui_original_select";
    private static final String KEY_SNAPSHOT_NAME = "jjkbrp_ts_ui_original_name";
    private static final String KEY_SNAPSHOT_FINAL_COST = "jjkbrp_ts_ui_original_final_cost";
    private static final String KEY_SNAPSHOT_RAW_COST = "jjkbrp_ts_ui_original_raw_cost";

    private TenShadowsSelectionUi() {
    }

    public static void update(Player player) {
        if (player == null) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        int selected = (int)Math.round(vars.PlayerSelectCurseTechnique);
        double active = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        if (Math.round(active) != 6L) {
            restoreOrClear(player, vars, data, selected);
            return;
        }

        Variant variant = resolveVariant(player, selected);
        if (variant == null) {
            restoreOrClear(player, vars, data, selected);
            return;
        }
        if (!data.contains(KEY_SNAPSHOT_SELECT)) {
            saveOriginal(player, vars, data, selected);
        } else if (data.getInt(KEY_SNAPSHOT_SELECT) != selected) {
            clearSnapshot(data);
            saveOriginal(player, vars, data, selected);
        }

        String name = variant.name() == null ? data.getString(KEY_SNAPSHOT_NAME) : variant.name();
        double rawCost = TenShadowsRules.ce(player, variant.move());
        double finalCost = TenShadowsCosts.effectiveActivationCost(player, rawCost);
        if (name.equals(vars.PlayerSelectCurseTechniqueName)
                && Double.compare(finalCost, vars.PlayerSelectCurseTechniqueCost) == 0
                && Double.compare(rawCost, vars.PlayerSelectCurseTechniqueCostOrgin) == 0) {
            return;
        }
        vars.PlayerSelectCurseTechniqueName = name;
        vars.PlayerSelectCurseTechniqueCost = finalCost;
        vars.PlayerSelectCurseTechniqueCostOrgin = rawCost;
        vars.syncPlayerVariables(player);
    }

    /** Shared resolver for the addon's wheel builder and the original selected-skill HUD. */
    public static Selection resolveVariantSelection(Player player, int selected, String originalName) {
        Variant variant = player == null ? null : resolveVariant(player, selected);
        if (variant == null) {
            return null;
        }
        double rawCost = TenShadowsRules.ce(player, variant.move());
        return new Selection(variant.name() == null ? originalName : variant.name(),
                TenShadowsCosts.effectiveActivationCost(player, rawCost), rawCost);
    }

    private static Variant resolveVariant(Player player, int selected) {
        if (!player.isShiftKeyDown()) {
            return null;
        }
        boolean lookDown = TenShadowsData.isLookingAtFeet(player,
                TenShadowsRules.value(player, TenShadowsRules.LOOK_DOWN_PITCH, 55));
        return switch (selected) {
            case 6 -> enabled(player, TenShadowsMove.SHADOW_HOUNDS)
                    ? variant(TenShadowsMove.SHADOW_HOUNDS) : null;
            case 9 -> enabled(player, TenShadowsMove.OROCHI_GRAB)
                    ? variant(TenShadowsMove.OROCHI_GRAB) : null;
            case 10 -> enabled(player, TenShadowsMove.TOAD_TRAP)
                    ? variant(TenShadowsMove.TOAD_TRAP) : null;
            case 11 -> lookDown
                    ? enabled(player, TenShadowsMove.PIERCING_WATER)
                            ? variant(TenShadowsMove.PIERCING_WATER) : null
                    : enabled(player, TenShadowsMove.ELEPHANT_STOMP)
                            ? variant(TenShadowsMove.ELEPHANT_STOMP) : null;
            case 12 -> enabled(player, TenShadowsMove.RABBIT_SURF)
                    ? variant(TenShadowsMove.RABBIT_SURF) : null;
            case 14 -> lookDown
                    ? enabled(player, TenShadowsMove.OX_RIDE)
                            ? variant(TenShadowsMove.OX_RIDE) : null
                    : enabled(player, TenShadowsMove.OX_CHARGE)
                            ? variant(TenShadowsMove.OX_CHARGE) : null;
            default -> null;
        };
    }

    private static Variant variant(TenShadowsMove move) {
        return new Variant(move, TenShadowsTechniqueText.displayName(move));
    }

    private static boolean enabled(Player player, TenShadowsMove move) {
        return TenShadowsRules.enabled(player, switch (move) {
            case SHADOW_HOUNDS -> TenShadowsRules.DOG_HOUNDS;
            case ELEPHANT_STOMP -> TenShadowsRules.ELEPHANT_STOMP;
            case PIERCING_WATER -> TenShadowsRules.PIERCING_WATER;
            case RABBIT_SURF -> TenShadowsRules.RABBIT_SURF;
            case OROCHI_GRAB -> TenShadowsRules.OROCHI;
            case TOAD_TRAP -> TenShadowsRules.TOAD_TRAP;
            case OX_CHARGE -> TenShadowsRules.OX_CHARGE;
            case OX_RIDE -> TenShadowsRules.OX_RIDE;
            default -> TenShadowsRules.MASTER;
        });
    }

    private static void saveOriginal(Player player, JujutsucraftModVariables.PlayerVariables vars,
                                     CompoundTag data, int selected) {
        String name = vars.PlayerSelectCurseTechniqueName;
        double rawCost = vars.PlayerSelectCurseTechniqueCostOrgin;
        double finalCost = vars.PlayerSelectCurseTechniqueCost;
        // Base JJC changes Elephant into its own crouch route before this tick; the addon owns that route.
        if (selected == 11 && Component.translatable("jujutsu.technique.choso3").getString().equals(name)) {
            name = Component.translatable("entity.jujutsucraft.max_elephant").getString();
            rawCost = 750.0D;
            finalCost = TenShadowsCosts.effectiveActivationCost(player, rawCost);
        }
        data.putInt(KEY_SNAPSHOT_SELECT, selected);
        data.putString(KEY_SNAPSHOT_NAME, name == null ? "" : name);
        data.putDouble(KEY_SNAPSHOT_FINAL_COST, Math.max(0.0D, finalCost));
        data.putDouble(KEY_SNAPSHOT_RAW_COST, Math.max(0.0D, rawCost));
    }

    private static void restoreOrClear(Player player, JujutsucraftModVariables.PlayerVariables vars,
                                       CompoundTag data, int selected) {
        if (!data.contains(KEY_SNAPSHOT_SELECT)) {
            return;
        }
        if (data.getInt(KEY_SNAPSHOT_SELECT) != selected) {
            clearSnapshot(data);
            return;
        }
        vars.PlayerSelectCurseTechniqueName = data.getString(KEY_SNAPSHOT_NAME);
        vars.PlayerSelectCurseTechniqueCost = data.getDouble(KEY_SNAPSHOT_FINAL_COST);
        vars.PlayerSelectCurseTechniqueCostOrgin = data.getDouble(KEY_SNAPSHOT_RAW_COST);
        clearSnapshot(data);
        vars.syncPlayerVariables(player);
    }

    private static void clearSnapshot(CompoundTag data) {
        data.remove(KEY_SNAPSHOT_SELECT);
        data.remove(KEY_SNAPSHOT_NAME);
        data.remove(KEY_SNAPSHOT_FINAL_COST);
        data.remove(KEY_SNAPSHOT_RAW_COST);
    }

    private record Variant(TenShadowsMove move, String name) {
    }

    public record Selection(String name, double finalCost, double rawCost) {
    }
}
