package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.util.OrientedBoundingBox;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class GreatswordDebugRenderer {
    private static final int DISPLAY_TICKS = 15;

    private static OrientedBoundingBox box;
    private static ClientLevel level;
    private static int remainingTicks;

    public static void show(OrientedBoundingBox hitbox) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
            return;

        box = hitbox;
        level = minecraft.level;
        remainingTicks = DISPLAY_TICKS;
    }

    public static void clear() {
        box = null;
        level = null;
        remainingTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (box == null)
            return;

        if (Minecraft.getInstance().level != level || --remainingTicks <= 0)
            clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES)
            return;

        Minecraft minecraft = Minecraft.getInstance();
        if (box == null || minecraft.level != level)
            return;
        if (!minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes())
            return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lines());

        poseStack.pushPose();
        try {
            Vec3 center = box.center();
            poseStack.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-box.yaw()));

            AABB localBox = new AABB(-box.halfWidth(), -box.halfHeight(), -box.halfLength(), box.halfWidth(), box.halfHeight(), box.halfLength());
            LevelRenderer.renderLineBox(poseStack, consumer, localBox, 1.0F, 0.2F, 0.2F, 1.0F);
            bufferSource.endBatch(RenderType.lines());
        } finally {
            poseStack.popPose();
        }
    }
}