package net.mcreator.jujutsucraft.addon.combat;

import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class NpcHostilityCommands {
    private static final int DEFAULT_DURATION_TICKS = 20 * 60;
    private static final int DEFAULT_DUMMY_DURATION_TICKS = 20 * 300;

    private NpcHostilityCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jjkbrp_npc")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("hostile")
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0D, 256.0D))
                                .executes(ctx -> forceHostile(ctx, DEFAULT_DURATION_TICKS))
                                .then(Commands.argument("durationTicks", IntegerArgumentType.integer(20, 72000))
                                        .executes(ctx -> forceHostile(ctx,
                                                IntegerArgumentType.getInteger(ctx, "durationTicks"))))))
                .then(Commands.literal("clearhostile")
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0D, 256.0D))
                                .executes(NpcHostilityCommands::clearHostile)))
                .then(Commands.literal("spawnsukuna")
                        .executes(ctx -> spawnPassiveSukuna(ctx, "normal", DEFAULT_DUMMY_DURATION_TICKS))
                        .then(Commands.literal("normal")
                                .executes(ctx -> spawnPassiveSukuna(ctx, "normal", DEFAULT_DUMMY_DURATION_TICKS))
                                .then(Commands.argument("durationTicks", IntegerArgumentType.integer(20, 72000))
                                        .executes(ctx -> spawnPassiveSukuna(ctx, "normal",
                                                IntegerArgumentType.getInteger(ctx, "durationTicks")))))
                        .then(Commands.literal("fushiguro")
                                .executes(ctx -> spawnPassiveSukuna(ctx, "fushiguro", DEFAULT_DUMMY_DURATION_TICKS))
                                .then(Commands.argument("durationTicks", IntegerArgumentType.integer(20, 72000))
                                        .executes(ctx -> spawnPassiveSukuna(ctx, "fushiguro",
                                                IntegerArgumentType.getInteger(ctx, "durationTicks")))))
                        .then(Commands.literal("perfect")
                                .executes(ctx -> spawnPassiveSukuna(ctx, "perfect", DEFAULT_DUMMY_DURATION_TICKS))
                                .then(Commands.argument("durationTicks", IntegerArgumentType.integer(20, 72000))
                                        .executes(ctx -> spawnPassiveSukuna(ctx, "perfect",
                                                IntegerArgumentType.getInteger(ctx, "durationTicks"))))))
                .then(Commands.literal("summonsukuna")
                        .executes(ctx -> spawnPassiveSukuna(ctx, "normal", DEFAULT_DUMMY_DURATION_TICKS)))
                .then(Commands.literal("inspect")
                        .executes(ctx -> inspectNpc(ctx, 12.0D))
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0D, 256.0D))
                                .executes(ctx -> inspectNpc(ctx, DoubleArgumentType.getDouble(ctx, "radius")))))
                .then(Commands.literal("cleardummy")
                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0D, 256.0D))
                                .executes(NpcHostilityCommands::clearDefenseDummies))));
    }

    private static int forceHostile(CommandContext<CommandSourceStack> ctx, int durationTicks) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Vec3 center = source.getPosition();
        double radius = DoubleArgumentType.getDouble(ctx, "radius");
        int count = NpcCombatBrain.forceHostility(level, center, radius, durationTicks);
        source.sendSuccess(() -> Component.literal("Forced " + count + " JJC NPCs within "
                + trim(radius) + " blocks to target each other for " + durationTicks + " ticks."), true);
        return count;
    }

    private static int clearHostile(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        double radius = DoubleArgumentType.getDouble(ctx, "radius");
        int count = NpcCombatBrain.clearForcedHostility(level, source.getPosition(), radius);
        source.sendSuccess(() -> Component.literal("Cleared forced hostility on " + count
                + " JJC NPCs within " + trim(radius) + " blocks."), true);
        return count;
    }

    private static int spawnPassiveSukuna(CommandContext<CommandSourceStack> ctx, String variant, int durationTicks) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Entity created = switch (variant) {
            case "fushiguro" -> JujutsucraftModEntities.SUKUNA_FUSHIGURO.get().create(level);
            case "perfect" -> JujutsucraftModEntities.SUKUNA_PERFECT.get().create(level);
            default -> JujutsucraftModEntities.SUKUNA.get().create(level);
        };
        if (!(created instanceof LivingEntity living)) {
            if (created != null) {
                created.discard();
            }
            source.sendFailure(Component.literal("Could not create passive Sukuna."));
            return 0;
        }

        Entity executor = source.getEntity();
        Vec3 look = executor instanceof LivingEntity actor ? actor.getLookAngle() : new Vec3(0.0D, 0.0D, 1.0D);
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        if (flat.lengthSqr() < 1.0E-4D) {
            flat = new Vec3(0.0D, 0.0D, 1.0D);
        }
        Vec3 pos = source.getPosition().add(flat.normalize().scale(4.0D));
        float yaw = executor instanceof LivingEntity actor ? actor.getYRot() + 180.0F : 0.0F;
        living.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
        living.setYBodyRot(yaw);
        living.setYHeadRot(yaw);
        living.setCustomName(Component.literal("Passive " + switch (variant) {
            case "fushiguro" -> "Sukuna Fushiguro";
            case "perfect" -> "Perfect Sukuna";
            default -> "Sukuna";
        }));
        living.setCustomNameVisible(true);
        if (living instanceof Mob mob) {
            mob.setPersistenceRequired();
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        NpcCombatBrain.markDefenseDummy(living, durationTicks);
        level.addFreshEntity(living);
        source.sendSuccess(() -> Component.literal("Spawned passive " + variant
                + " Sukuna defense dummy for " + durationTicks + " ticks."), true);
        return 1;
    }

    private static int clearDefenseDummies(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        double radius = DoubleArgumentType.getDouble(ctx, "radius");
        int count = NpcCombatBrain.clearDefenseDummies(level, source.getPosition(), radius);
        source.sendSuccess(() -> Component.literal("Cleared defense dummy mode on " + count
                + " JJC NPCs within " + trim(radius) + " blocks."), true);
        return count;
    }

    private static int inspectNpc(CommandContext<CommandSourceStack> ctx, double radius) {
        CommandSourceStack source = ctx.getSource();
        List<String> lines = NpcCombatBrain.inspectNearby(source.getLevel(), source.getPosition(), radius);
        for (String line : lines) {
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return Math.max(0, lines.size());
    }

    private static String trim(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.001D) {
            return Integer.toString((int)Math.rint(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
