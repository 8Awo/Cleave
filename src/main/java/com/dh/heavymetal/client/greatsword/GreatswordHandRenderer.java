package com.dh.heavymetal.client.greatsword;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GreatswordHandRenderer {
    private static final float TEXTURE_SIZE = 32.0F;
    private static final float WEAPON_SCALE = 2.0F;

    private static final float GRIP_X = 6.5F / TEXTURE_SIZE - 0.5F;
    private static final float GRIP_Y = 0.5F - 25.5F / TEXTURE_SIZE;
    private static final float OFF_GRIP_X = 3.5F / TEXTURE_SIZE - 0.5F;
    private static final float OFF_GRIP_Y = 0.5F - 28.5F / TEXTURE_SIZE;

    public static void render(RenderHandEvent event, LocalPlayer player) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer))
            return;

        HumanoidArm mainArm = player.getMainArm();
        HumanoidArm offArm = mainArm.getOpposite();

        float side = mainArm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        Vector3f position = new Vector3f(side * 0.26f, -0.42f, -1.1f);
        Quaternionf rotation = new Quaternionf()
                .rotationX((float) Math.toRadians(-18.0))
                .rotateY((float) Math.toRadians(side * 25.0))
                .rotateZ((float) Math.toRadians(side * -28.0));

        float testAngle = (float) Math.sin((player.tickCount + event.getPartialTick()) * 0.08F) * 25.0F;
        rotation.rotateZ((float) Math.toRadians(testAngle));

        Vector3f offGripPosition = getOffGripPosition(position, rotation);
        renderWeapon(event, player, position, rotation);
        if (!player.isInvisible()) {
            renderArm(event, player, renderer, mainArm, position);
            renderArm(event, player, renderer, offArm, offGripPosition);
        }
    }

    private static void renderWeapon(RenderHandEvent event, LocalPlayer player, Vector3f position, Quaternionf rotation) {
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(position.x(), position.y(), position.z());
            poseStack.mulPose(rotation);
            poseStack.scale(WEAPON_SCALE, WEAPON_SCALE, WEAPON_SCALE);
            poseStack.mulPose(Axis.ZP.rotationDegrees(45.0f));
            poseStack.translate(-GRIP_X, -GRIP_Y, 0.0f);
            Minecraft.getInstance().getItemRenderer().renderStatic(player, event.getItemStack(), ItemDisplayContext.NONE, false,
                    poseStack, event.getMultiBufferSource(), player.level(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, player.getId());
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderArm(RenderHandEvent event, LocalPlayer player, PlayerRenderer renderer, HumanoidArm arm, Vector3f gripPosition) {
        boolean right = arm == HumanoidArm.RIGHT;
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        float side = right ? 1.0f : -1.0f;
        Vector3f shoulderPosition = new Vector3f(side * 0.5f, -0.68f, -0.55f);
        Vector3f direction = new Vector3f(gripPosition).sub(shoulderPosition);
        if (direction.lengthSquared() < 0.00001f)
            return;

        direction.normalize();
        Quaternionf rotation = new Quaternionf().rotateTo(new Vector3f(0.0f, 1.0f, 0.0f), direction);
        float handX = -side * (slim ? 5.5f : 6.0f) / 16.0f;
        float handY = (slim ? 11.0f : 10.5f) / 16.0f;

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(gripPosition.x(), gripPosition.y(), gripPosition.z());
            poseStack.mulPose(rotation);
            poseStack.translate(-handX, -handY, 0.0f);
            if (right)
                renderer.renderRightHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
            else
                renderer.renderLeftHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
        } finally {
            poseStack.popPose();
        }
    }

    private static Vector3f getOffGripPosition(Vector3f position, Quaternionf rotation) {
        Vector3f offset = new Vector3f(OFF_GRIP_X - GRIP_X, OFF_GRIP_Y - GRIP_Y, 0.0f);
        Axis.ZP.rotationDegrees(45.0f).transform(offset);
        offset.mul(WEAPON_SCALE);
        rotation.transform(offset);
        return offset.add(position);
    }
}
