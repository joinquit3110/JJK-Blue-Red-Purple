package net.mcreator.jujutsucraft.addon.yuta;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public class RikaStorageChainLayer<T extends Entity & GeoAnimatable> extends GeoRenderLayer<T> {
    private static final BlockState CHAIN_STATE = Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y);
    private static final String RIFT_RENDER_BONE = "storage_chain_center_01";
    private static final double CHEST_PULL_X = 0.0D;
    private static final double CHEST_PULL_Y = 16.75D / 16.0D;
    private static final double CHEST_PULL_Z = -0.90D / 16.0D;
    private static final float RIFT_CHEST_TILT_DEGREES = 28.0F;
    private static final RiftPoint RIFT_CENTER = point(0.0F, 17.38F, -0.62F);
    private static final RiftPoint[] RIFT_POINTS = new RiftPoint[] {
            point(0.0F, 20.55F, -0.62F),
            point(1.58F, 20.14F, -0.61F),
            point(2.73F, 18.98F, -0.60F),
            point(3.15F, 17.38F, -0.60F),
            point(2.73F, 15.80F, -0.61F),
            point(1.58F, 14.63F, -0.62F),
            point(0.0F, 14.22F, -0.63F),
            point(-1.58F, 14.63F, -0.62F),
            point(-2.73F, 15.80F, -0.61F),
            point(-3.15F, 17.38F, -0.60F),
            point(-2.73F, 18.98F, -0.60F),
            point(-1.58F, 20.14F, -0.61F)
    };

    public RikaStorageChainLayer(GeoRenderer<T> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, T animatable, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        if (animatable == null || bone == null) {
            return;
        }
        if (!RikaStorageVisualClient.active(animatable.getId(), partialTick)) {
            return;
        }
        if (!isChainLinkBone(bone.getName())) {
            return;
        }
        if (RIFT_RENDER_BONE.equals(bone.getName())) {
            renderStorageRift(poseStack, bufferSource, animatable.getId(), partialTick);
        }
        int chainSlot = chainSlotForBone(bone.getName());
        float sway = RikaStorageVisualClient.chainSwayDegrees(animatable.getId(), bone.getName(), partialTick);
        float drop = RikaStorageVisualClient.chainDropProgress(animatable.getId(), partialTick);
        if (RikaStorageVisualClient.pageTransition(animatable.getId(), partialTick)) {
            float outgoing = RikaStorageVisualClient.pageOutgoingProgress(animatable.getId(), partialTick);
            float incoming = RikaStorageVisualClient.pageIncomingProgress(animatable.getId(), partialTick);
            renderChainBlock(poseStack, bufferSource, packedLight, animatable.getId(), bone, chainSlot, sway, drop, outgoing, 1.0F - outgoing);
            renderChainBlock(poseStack, bufferSource, packedLight, animatable.getId(), bone, chainSlot, sway, drop, 1.0F - incoming, incoming);
            renderPageItems(poseStack, animatable, bone, partialTick, packedLight, bufferSource, sway);
            return;
        }
        renderChainBlock(poseStack, bufferSource, packedLight, animatable.getId(), bone, chainSlot, sway, drop, 0.0F, 1.0F);

        int slot = slotForBone(bone.getName());
        if (slot >= 0) {
            ItemStack stack = RikaStorageVisualClient.tool(animatable.getId(), slot);
            if (!stack.isEmpty()) {
                renderItem(poseStack, animatable, bone, slot, stack, partialTick, packedLight, bufferSource, sway, 0.0F, RikaStorageVisualClient.itemScale(animatable.getId(), partialTick), false);
            }
            ItemStack retrieving = RikaStorageVisualClient.retrievingTool(animatable.getId(), slot, partialTick);
            if (!retrieving.isEmpty()) {
                renderItem(poseStack, animatable, bone, slot, retrieving, partialTick, packedLight, bufferSource, sway, 0.0F,
                        RikaStorageVisualClient.itemScale(animatable.getId(), partialTick), false, true);
            }
        }
    }

    private void renderChainBlock(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int entityId, GeoBone bone, int chainSlot, float sway, float drop, float chestProgress, float scaleMultiplier) {
        float visibleScale = Math.max(0.0F, Math.min(1.0F, drop)) * scaleMultiplier;
        if (visibleScale <= 0.02F) {
            return;
        }
        poseStack.pushPose();
        double x = bone.getPivotX() / 16.0F + slotXOffset(chainSlot);
        double y = bone.getPivotY() / 16.0F + slotYOffset(chainSlot) + (1.0F - drop) * 0.42F;
        double z = bone.getPivotZ() / 16.0F + slotZOffset(chainSlot);
        poseStack.translate(lerp(x, CHEST_PULL_X, chestProgress), lerp(y, CHEST_PULL_Y, chestProgress), lerp(z, CHEST_PULL_Z, chestProgress));
        poseStack.mulPose(Axis.ZP.rotationDegrees(sway));
        poseStack.mulPose(Axis.YP.rotationDegrees(((bone.getName().hashCode() & 1) == 0 ? 90.0F : 0.0F)
                + RikaStorageVisualClient.pageSpinDegrees(entityId, chestProgress)));
        float chainScale = (0.08F + drop * 0.10F) * visibleScale;
        poseStack.scale(chainScale, chainScale, chainScale);
        poseStack.translate(-0.5D, -0.5D, -0.5D);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(CHAIN_STATE, poseStack, bufferSource, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    private void renderStorageRift(PoseStack poseStack, MultiBufferSource bufferSource, int entityId, float partialTick) {
        float progress = RikaStorageVisualClient.chainDropProgress(entityId, partialTick);
        if (progress <= 0.02F) {
            return;
        }
        float visible = smooth(progress);
        float scale = 0.18F + visible * 0.82F;
        RiftPoint center = orientedRiftPoint(RIFT_CENTER, scale, visible);
        RiftPoint[] points = new RiftPoint[RIFT_POINTS.length];
        for (int i = 0; i < RIFT_POINTS.length; i++) {
            points[i] = orientedRiftPoint(RIFT_POINTS[i], scale, visible);
        }

        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer portal = bufferSource.getBuffer(RenderType.endPortal());
        for (int i = 0; i < points.length; i++) {
            RiftPoint a = points[i];
            RiftPoint b = points[(i + 1) % points.length];
            portal.vertex(matrix, center.x, center.y, center.z).endVertex();
            portal.vertex(matrix, a.x, a.y, a.z).endVertex();
            portal.vertex(matrix, b.x, b.y, b.z).endVertex();
            portal.vertex(matrix, center.x, center.y, center.z).endVertex();
            portal.vertex(matrix, center.x, center.y, center.z).endVertex();
            portal.vertex(matrix, b.x, b.y, b.z).endVertex();
            portal.vertex(matrix, a.x, a.y, a.z).endVertex();
            portal.vertex(matrix, center.x, center.y, center.z).endVertex();
        }

        int alpha = Math.max(32, Math.min(132, (int)(visible * 132.0F)));
        VertexConsumer glow = bufferSource.getBuffer(RenderType.lightning());
        for (int i = 0; i < points.length; i++) {
            emitRiftEdge(glow, matrix, points[i], points[(i + 1) % points.length], alpha);
        }
    }

    private static void emitRiftEdge(VertexConsumer consumer, Matrix4f matrix, RiftPoint a, RiftPoint b, int alpha) {
        float width = 0.026F;
        float dx = b.x - a.x;
        float dy = b.y - a.y;
        float length = (float)Math.sqrt(dx * dx + dy * dy);
        if (length <= 0.0001F) {
            return;
        }
        float nx = -dy / length * width;
        float ny = dx / length * width;
        vertexColor(consumer, matrix, a.x + nx, a.y + ny, a.z, alpha);
        vertexColor(consumer, matrix, a.x - nx, a.y - ny, a.z, alpha);
        vertexColor(consumer, matrix, b.x - nx, b.y - ny, b.z, alpha);
        vertexColor(consumer, matrix, b.x + nx, b.y + ny, b.z, alpha);
        vertexColor(consumer, matrix, a.x + nx, a.y + ny, a.z, alpha);
        vertexColor(consumer, matrix, b.x + nx, b.y + ny, b.z, alpha);
        vertexColor(consumer, matrix, b.x - nx, b.y - ny, b.z, alpha);
        vertexColor(consumer, matrix, a.x - nx, a.y - ny, a.z, alpha);
    }

    private static void vertexColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int alpha) {
        consumer.vertex(matrix, x, y, z).color(114, 58, 184, alpha).endVertex();
    }

    private static RiftPoint orientedRiftPoint(RiftPoint point, float scale, float tiltProgress) {
        float centerX = 0.0F / 16.0F;
        float centerY = 17.38F / 16.0F;
        float centerZ = -0.62F / 16.0F;
        float x = lerp(centerX, point.x, scale);
        float y = lerp(centerY, point.y, scale);
        float z = lerp(centerZ, point.z, scale);
        float radians = (float)Math.toRadians(RIFT_CHEST_TILT_DEGREES * Math.max(0.0F, Math.min(1.0F, tiltProgress)));
        float dy = y - centerY;
        float dz = z - centerZ;
        float cos = (float)Math.cos(radians);
        float sin = (float)Math.sin(radians);
        return new RiftPoint(
                x,
                centerY + dy * cos + dz * sin,
                centerZ - dy * sin + dz * cos);
    }

    private static RiftPoint point(float x, float y, float z) {
        return new RiftPoint(x / 16.0F, y / 16.0F, z / 16.0F);
    }

    private void renderPageItems(PoseStack poseStack, T animatable, GeoBone bone, float partialTick, int packedLight, MultiBufferSource bufferSource, float sway) {
        int slot = slotForBone(bone.getName());
        if (slot >= 0) {
            float outgoing = RikaStorageVisualClient.pageOutgoingProgress(animatable.getId(), partialTick);
            float incoming = RikaStorageVisualClient.pageIncomingProgress(animatable.getId(), partialTick);
            ItemStack previous = RikaStorageVisualClient.previousTool(animatable.getId(), slot);
            if (!previous.isEmpty()) {
                renderItem(poseStack, animatable, bone, slot, previous, partialTick, packedLight, bufferSource, sway, outgoing, 1.0F - outgoing, true);
            }
            ItemStack current = RikaStorageVisualClient.tool(animatable.getId(), slot);
            if (!current.isEmpty()) {
                renderItem(poseStack, animatable, bone, slot, current, partialTick, packedLight, bufferSource, sway, 1.0F - incoming, incoming, true);
            }
        }
    }

    private void renderItem(PoseStack poseStack, T animatable, GeoBone bone, int slot, ItemStack stack, float partialTick, int packedLight, MultiBufferSource bufferSource, float sway, float chestProgress, float scaleMultiplier, boolean pageSpin) {
        renderItem(poseStack, animatable, bone, slot, stack, partialTick, packedLight, bufferSource, sway, chestProgress, scaleMultiplier, pageSpin, false);
    }

    private void renderItem(PoseStack poseStack, T animatable, GeoBone bone, int slot, ItemStack stack, float partialTick, int packedLight, MultiBufferSource bufferSource, float sway, float chestProgress, float scaleMultiplier, boolean pageSpin, boolean retrieving) {
        if (scaleMultiplier <= 0.02F) {
            return;
        }
        float itemScale = RikaStorageVisualClient.itemScale(animatable.getId(), partialTick) * scaleMultiplier;
        if (itemScale <= 0.02F) {
            return;
        }
        int entityId = animatable.getId();
        float selectionBoost = retrieving ? 1.0F : RikaStorageVisualClient.selectionScaleBoost(entityId, slot, partialTick);
        float forward = retrieving
                ? RikaStorageVisualClient.retrieveForwardOffset(entityId, slot, partialTick)
                : RikaStorageVisualClient.selectionForwardOffset(entityId, slot, partialTick);
        float retrieveScale = RikaStorageVisualClient.retrieveScaleMultiplier(entityId, slot, partialTick);
        int light = RikaStorageVisualClient.itemPackedLight(entityId, slot, packedLight);
        double x = bone.getPivotX() / 16.0F + slotXOffset(slot);
        double y = bone.getPivotY() / 16.0F + slotYOffset(slot) - 0.22D
                + RikaStorageVisualClient.itemLiftOffset(entityId, partialTick)
                + RikaStorageVisualClient.retrieveVerticalOffset(entityId, slot, partialTick);
        double z = bone.getPivotZ() / 16.0F + slotZOffset(slot) - 0.03D - forward;
        poseStack.pushPose();
        poseStack.translate(lerp(x, CHEST_PULL_X, chestProgress), lerp(y, CHEST_PULL_Y, chestProgress), lerp(z, CHEST_PULL_Z, chestProgress));
        poseStack.mulPose(Axis.ZP.rotationDegrees(sway * 0.35F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F + (pageSpin ? RikaStorageVisualClient.pageSpinDegrees(entityId, chestProgress) : 0.0F)));
        float renderScale = 0.46F * itemScale * selectionBoost * retrieveScale;
        if (renderScale <= 0.02F) {
            poseStack.popPose();
            return;
        }
        poseStack.scale(renderScale, renderScale, renderScale);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, poseStack, bufferSource, animatable.level(), entityId * 31 + slot);
        poseStack.popPose();
    }

    private static boolean isChainLinkBone(String name) {
        return name != null
                && name.startsWith("storage_chain_")
                && !name.contains("anchor")
                && (name.contains("_left_") || name.contains("_center_") || name.contains("_right_"));
    }

    private static int slotForBone(String name) {
        if ("storage_chain_left_03".equals(name)) {
            return 0;
        }
        if ("storage_chain_center_05".equals(name)) {
            return 1;
        }
        if ("storage_chain_right_03".equals(name)) {
            return 2;
        }
        return -1;
    }

    private static int chainSlotForBone(String name) {
        if (name == null) {
            return 1;
        }
        if (name.contains("_left_")) {
            return 0;
        }
        if (name.contains("_right_")) {
            return 2;
        }
        return 1;
    }

    private static double slotXOffset(int slot) {
        return 0.0D;
    }

    private static double slotYOffset(int slot) {
        return 0.0D;
    }

    private static double slotZOffset(int slot) {
        return 0.0D;
    }

    private static double lerp(double start, double end, float progress) {
        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        return start + (end - start) * clamped;
    }

    private static float lerp(float start, float end, float progress) {
        float clamped = Math.max(0.0F, Math.min(1.0F, progress));
        return start + (end - start) * clamped;
    }

    private static float smooth(float value) {
        float clamped = Math.max(0.0F, Math.min(1.0F, value));
        return clamped * clamped * (3.0F - 2.0F * clamped);
    }

    private record RiftPoint(float x, float y, float z) {
    }
}
