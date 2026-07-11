/**
 *
 * <p>Houses the presentation-only logic classes that decide <em>what</em> to show
 * ({@code ReferenceStyle} constants, {@code UiLayout}, {@code HudVisibility},
 * {@code ComboDisplay}, {@code SkillView}, {@code RuleView}, {@code QuestView},
 * {@code DodgeView}). These classes only read already-synced client data and compute
 * display decisions (visibility, layout clamping, milestone colors, search filtering,
 * description fallbacks, empty states, lock indicators, progress ratios).
 *
 * <p>Classes in this package MUST contain pure presentation logic only and MUST NOT
 * pull in {@code Minecraft}/{@code GuiGraphics} world or rendering dependencies, so the
 * harness configured in {@code build.gradle}.
 */
package net.mcreator.jujutsucraft.addon.ui;
