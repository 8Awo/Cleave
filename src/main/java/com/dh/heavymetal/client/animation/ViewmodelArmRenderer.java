package com.dh.heavymetal.client.animation;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;

public final class ViewmodelArmRenderer {
    private static final ModelPart CLASSIC = createModel(false);
    private static final ModelPart SLIM = createModel(true);

    private static ModelPart createModel(boolean slim) {
        ModelPart root = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot();
        for (String name : new String[]{"right_arm", "left_arm", "right_sleeve", "left_sleeve"}) {
            ModelPart part = root.getChild(name);

            part.setPos(0.0F, 0.0F, 0.0F);
            part.setRotation(0.0F, 0.0F, 0.0F);
        }

        return root;
    }

    public static void render(PoseStack poseStack, MultiBufferSource buffer, LocalPlayer player, HumanoidArm arm, ViewmodelAnimation.ArmPose pose, int light) {
        if (pose == null || player.isInvisible())
            return;

        PlayerSkin skin = player.getSkin();
        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        boolean right = arm == HumanoidArm.RIGHT;

        ModelPart root = slim ? SLIM : CLASSIC;
        ModelPart armPart = root.getChild(right ? "right_arm" : "left_arm");
        ModelPart sleevePart = root.getChild(right ? "right_sleeve" : "left_sleeve");

        float centerX = (right ? -1.0f : 1.0f) * (slim ? 0.5f : 1.0f);
        poseStack.pushPose();
        try {
            poseStack.translate(pose.position().x, pose.position().y, pose.position().z);
            poseStack.mulPose(pose.rotation());
            poseStack.translate(-centerX / 16.0f, -4.0f / 16.0f, 0.0f);
            armPart.render(poseStack, buffer.getBuffer(RenderType.entitySolid(skin.texture())), light, OverlayTexture.NO_OVERLAY);

            PlayerModelPart sleeve = right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE;
            if (player.isModelPartShown(sleeve))
                sleevePart.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(skin.texture())), light, OverlayTexture.NO_OVERLAY);
        } finally {
            poseStack.popPose();
        }
    }
}
