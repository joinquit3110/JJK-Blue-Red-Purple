package net.mcreator.jujutsucraft.addon.ui;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.IConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * Client-side option backing the {@code Combo_Animation_Settings} (Req 4.15): three independent on/off
 * flags (pop / milestone / decay) for the Combo_HUD effects.
 *
 * <p>This is the minimal "client config" wiring asked for by task 17.1. Rather than build a bespoke
 * options screen, it uses a standard Forge {@link ModConfig.Type#CLIENT} {@link ForgeConfigSpec} (the
 * same mechanism the base mod uses in {@code JujutsucraftConfig}), persisted to
 * {@code config/jjkblueredpurple-combo-animations.toml}. Players toggle the three flags there (or via a
 * config-editor mod such as Configured), and on config load/reload the values are pushed into the
 * in-memory {@link ComboAnimationSettings} that {@link ComboHudOverlay} reads each frame.</p>
 *
 * <p>The pure {@link ComboAnimations} helpers resolve instantly to their end-state when a flag is
 * disabled, so toggling a flag updates the HUD immediately with no animation (Req 4.15). Until the
 * config is loaded, {@link ComboAnimationSettings} keeps its enabled-by-default state, so the HUD always
 * works even before/without this config.</p>
 */
public final class ComboAnimationConfig {

    /** Built config spec registered as the CLIENT config for this addon's combo animation flags. */
    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue HIT_POP;
    private static final ForgeConfigSpec.BooleanValue MILESTONE;
    private static final ForgeConfigSpec.BooleanValue DECAY;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Combo_HUD animation toggles (Martial UI Overhaul). Disabling a flag removes that",
                        "effect with no animation; the HUD still shows the combo state instantly.")
                .push("combo_animation_settings");
        HIT_POP = builder
                .comment("Combo_Hit_Animation: pop/scale-punch on the combo counter when the hit count grows.")
                .define("hitPop", true);
        MILESTONE = builder
                .comment("Milestone_Transition: smooth color tween when the combo crosses a milestone.")
                .define("milestone", true);
        DECAY = builder
                .comment("Combo_Decay_Animation: fade-out when the combo decays/ends.")
                .define("decay", true);
        builder.pop();
        SPEC = builder.build();
    }

    private ComboAnimationConfig() {
    }

    /**
     * Registers the client config and the load/reload listeners so {@link ComboAnimationSettings} is kept
     * in sync with the on-disk toggles. Called once from the mod constructor with the mod event bus.
     *
     * @param modBus the mod (FML) event bus to subscribe the config-load listeners on
     */
    public static void register(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, (IConfigSpec) SPEC,
                "jjkblueredpurple-combo-animations.toml");
        modBus.addListener(ComboAnimationConfig::onLoad);
        modBus.addListener(ComboAnimationConfig::onReload);
    }

    private static void onLoad(ModConfigEvent.Loading event) {
        apply(event);
    }

    private static void onReload(ModConfigEvent.Reloading event) {
        apply(event);
    }

    private static void apply(ModConfigEvent event) {
        // Only react to our own config; other mod configs share the same event type.
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        sync();
    }

    /** Pushes the current on-disk flag values into the live {@link ComboAnimationSettings}. */
    public static void sync() {
        ComboAnimationSettings.setHitPopEnabled(HIT_POP.get());
        ComboAnimationSettings.setMilestoneEnabled(MILESTONE.get());
        ComboAnimationSettings.setDecayEnabled(DECAY.get());
    }

    /** Persists and applies the Combo_Hit_Animation flag (for an in-game toggle/keybind/command). */
    public static void setHitPopEnabled(boolean enabled) {
        HIT_POP.set(enabled);
        ComboAnimationSettings.setHitPopEnabled(enabled);
    }

    /** Persists and applies the Milestone_Transition flag. */
    public static void setMilestoneEnabled(boolean enabled) {
        MILESTONE.set(enabled);
        ComboAnimationSettings.setMilestoneEnabled(enabled);
    }

    /** Persists and applies the Combo_Decay_Animation flag. */
    public static void setDecayEnabled(boolean enabled) {
        DECAY.set(enabled);
        ComboAnimationSettings.setDecayEnabled(enabled);
    }
}
