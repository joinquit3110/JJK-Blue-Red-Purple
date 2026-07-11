package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared no-drop, barrier-safe terrain policy for every Ten Shadows construct. */
public final class TenShadowsBlockPolicy {
    private static final TagKey<Block> DOMAIN_BARRIER = BlockTags.create(
            new ResourceLocation("jujutsucraft", "barrier"));

    private TenShadowsBlockPolicy() {
    }

    public static boolean isProtected(ServerLevel level, BlockPos pos, BlockState state) {
        if (level == null || pos == null || state == null || state.isAir()) {
            return true;
        }
        Block block = state.getBlock();
        return state.is(DOMAIN_BARRIER)
                || isProtectedId(BuiltInRegistries.BLOCK.getKey(block))
                || state.is(BlockTags.WITHER_IMMUNE)
                || state.is(BlockTags.DRAGON_IMMUNE)
                || level.getBlockEntity(pos) != null
                || block == Blocks.BARRIER
                || block == Blocks.STRUCTURE_BLOCK
                || block == Blocks.JIGSAW
                || block == Blocks.COMMAND_BLOCK
                || block == Blocks.CHAIN_COMMAND_BLOCK
                || block == Blocks.REPEATING_COMMAND_BLOCK
                || block == Blocks.END_PORTAL
                || block == Blocks.END_PORTAL_FRAME
                || block == Blocks.NETHER_PORTAL;
    }

    static boolean isProtectedId(ResourceLocation id) {
        if (id == null || !"jujutsucraft".equals(id.getNamespace())) {
            return false;
        }
        String path = id.getPath();
        return path.startsWith("domain_")
                || path.equals("jujutsu_barrier")
                || path.equals("in_barrier")
                || path.equals("block_red")
                || path.equals("block_gravel")
                || path.equals("block_universe")
                || path.equals("coffinofthe_ironmountain_1")
                || path.equals("coffinofthe_ironmountain_2");
    }

    public static boolean breakBlock(ServerLevel level, BlockPos pos, Entity source, float maxHardness) {
        if (level == null || pos == null
                || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        float hardness = state.getDestroySpeed(level, pos);
        if (isProtected(level, pos, state) || hardness < 0.0F || hardness > maxHardness) {
            return false;
        }
        // Ten Shadows terrain damage is cosmetic/destructive force, never a resource farm.
        return level.destroyBlock(pos, false, source);
    }

    public static int breakBox(ServerLevel level, Entity source, AABB box, int budget,
                               float maxHardness) {
        if (level == null || box == null || budget <= 0) {
            return 0;
        }
        int broken = 0;
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (broken >= budget) {
                break;
            }
            if (breakBlock(level, pos, source, maxHardness)) {
                broken++;
            }
        }
        return broken;
    }

    public static int breakSphere(ServerLevel level, Entity source, Vec3 center, double radius,
                                  int budget, float maxHardness) {
        if (level == null || center == null || radius <= 0.0D || budget <= 0) {
            return 0;
        }
        int broken = 0;
        int extent = Math.max(1, (int)Math.ceil(radius));
        BlockPos origin = BlockPos.containing(center);
        double radiusSquared = radius * radius;
        for (int y = -extent; y <= extent && broken < budget; y++) {
            for (int x = -extent; x <= extent && broken < budget; x++) {
                for (int z = -extent; z <= extent && broken < budget; z++) {
                    if (x * x + y * y + z * z > radiusSquared) {
                        continue;
                    }
                    if (breakBlock(level, origin.offset(x, y, z), source, maxHardness)) {
                        broken++;
                    }
                }
            }
        }
        return broken;
    }
}
