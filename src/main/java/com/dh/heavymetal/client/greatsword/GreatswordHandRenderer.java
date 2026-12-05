package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.ViewmodelAnimation;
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
    private static LocalPlayer attackPlayer;
    private static int attackStartTick;

    public static void startAttack(LocalPlayer player) {
        ViewmodelAnimation.Clips clips = ViewmodelAnimation.INSTANCE.getClips();
        if (clips == null)
            return;
        if (attackPlayer == player && (player.tickCount - attackStartTick / 20.0f < clips.attack().duration()))
            return;

        attackPlayer = player;
        attackStartTick = player.tickCount;
    }

    public static void reset() {
        attackPlayer = null;
    }

    private static ViewmodelAnimation.Pose getPose(LocalPlayer player, float partialTick, ViewmodelAnimation.Clips clips) {
        if (attackPlayer == player) {
            float time = (player.tickCount - attackStartTick + partialTick) / 20.0f;
            if (time < clips.attack().duration())
                return clips.attack().sample(time);

            reset();
        }

        float duration = clips.idle().duration();
        float time = duration > 0.0f ? ((player.tickCount + partialTick) / 20.0f) % duration : 0.0f;

        return clips.idle().sample(time);
    }

    public static void render(RenderHandEvent event, LocalPlayer player) {
        ViewmodelAnimation.Clips clips = ViewmodelAnimation.INSTANCE.getClips();
        if (clips == null)
            return;

        ViewmodelAnimation.Pose pose = getPose(player, event.getPartialTick(), clips);
        Vector3f position = pose.position();
        event.setCanceled(true);

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(position.x, position.y, position.z);
            poseStack.mulPose(pose.rotation());
            poseStack.scale(2.0f, 2.0f, 2.0f);
            Minecraft.getInstance().getItemRenderer().renderStatic(player, event.getItemStack(), ItemDisplayContext.NONE, false, poseStack, event.getMultiBufferSource(), player.level(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, player.getId());
        } finally {
            poseStack.popPose();
        }
    }
}
