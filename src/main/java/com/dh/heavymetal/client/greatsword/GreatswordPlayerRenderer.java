package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.dh.heavymetal.client.greatsword.ThirdPersonClips.*;

public final class GreatswordPlayerRenderer {
    // The 32px texture runs from bottom left to top right. Its grip is 11.5px below and left of center.
    private static final float GRIP_TO_CENTER = 11.5F * Mth.SQRT_OF_TWO;
    private static final Quaternionf ALIGN_TEXTURE = new Quaternionf().rotationX(-Mth.HALF_PI).rotateZ(Mth.PI / 4);

    private final Quaternionf blade = new Quaternionf();
    private final Matrix3f torso = new Matrix3f();
    private final Vector3f shoulders = new Vector3f();
    private final Matrix3f armRotation = new Matrix3f();
    private final Vector3f grip = new Vector3f();
    private final Vector3f center = new Vector3f();
    private final Vector3f offset = new Vector3f();
    private final Vector3f scratch = new Vector3f();
    private boolean ready;

    public static boolean pose(AbstractClientPlayer player, PlayerModel<?> model, boolean slim, float limbSwing, float amount, float ageInTicks, float headYaw, float headPitch) {
        ThirdPersonAnimation animation = ThirdPersonAnimation.get(player);
        if (animation == null)
            return false;

        GreatswordPlayerRenderer renderer = animation.renderer;
        renderer.ready = false;
        // Vanilla also calls setupAnim with all zeros when drawing a first-person arm.
        if (ageInTicks == 0 || !ThirdPersonAnimation.canAnimate(player) || player.isVisuallySwimming() || player.isFallFlying() || player.isAutoSpinAttack())
            return false;

        float[] pose = animation.sample(ageInTicks, limbSwing);
        if (pose == null)
            return false;

        int hand = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        renderer.apply(model, slim, hand, pose, headYaw, headPitch, amount, player.onGround());
        renderer.ready = true;
        return true;
    }

    void apply(PlayerModel<?> model, boolean slim, int hand, float[] pose, float headYaw, float headPitch, float amount, boolean grounded) {
        float look = Mth.clamp(Mth.wrapDegrees(headYaw), -60, 60);
        float pitch = Mth.clamp(headPitch, -55, 55);
        float twist = Mth.clamp(pose[TWIST] * hand + look * 0.38F, -60, 60);
        float lean = pose[LEAN] * (model.crouching ? 0.25F : 1) * Mth.DEG_TO_RAD;
        float bank = pose[BANK] * hand * Mth.DEG_TO_RAD;
        poseTorso(model, twist * Mth.DEG_TO_RAD, lean, bank);
        poseHead(model, pose, hand, bank);
        if (!model.riding)
            poseLegs(model, pose[STRIDE] * hand, amount, grounded);

        // Follow the aim most closely when the blade crosses the target.
        float forward = Math.max(0, Mth.cos(pose[BLADE_YAW] * Mth.DEG_TO_RAD)) * Mth.cos(pose[BLADE_LIFT] * Mth.DEG_TO_RAD);
        float aim = 0.24F + 0.76F * forward * forward;
        // Leave room for the head when looking down over the raised arms.
        float windup = Math.clamp((pose[BLADE_YAW] - 76) / 50, 0.0F, 1.0F);
        float clearance = windup * Math.max(0, hand * Mth.sin(headYaw * Mth.DEG_TO_RAD) * Mth.sin(headPitch * Mth.DEG_TO_RAD));
        float guardDrop = pose[BRACE] * Math.max(0, headPitch - 45) * 0.28F;
        float lift = Math.clamp(pose[REACH_LIFT] - pitch * aim * 0.45F - guardDrop, -65.0F, 55.0F);
        float reachYaw = (pose[REACH_YAW] + 17 * clearance) * hand + look * 0.43F;
        center.set(0, 0, -pose[REACH]).rotateX(-lift * Mth.DEG_TO_RAD).rotateY(reachYaw * Mth.DEG_TO_RAD);
        float bladeYaw = (pose[BLADE_YAW] - 40 * clearance) * hand + look * (0.16F + 0.84F * aim);
        blade.rotationYXZ(bladeYaw * Mth.DEG_TO_RAD, (pitch * aim - pose[BLADE_LIFT]) * Mth.DEG_TO_RAD, pose[ROLL] * hand * Mth.DEG_TO_RAD);
        offset.set(0, 0, -1).rotate(blade);

        // Solve both hand targets in shoulder space, keeping the grip on the same blade axis.
        float slide = pose[BRACE] * 6;
        grip.set(center).fma(-slide, offset).add(shoulders);
        torso.transformTranspose(center);
        torso.transformTranspose(offset).mul(2 - slide);
        offset.x = -hand * Math.max(1.3F, -hand * offset.x);
        aimArm(model.rightArm, -1, hand, slim);
        aimArm(model.leftArm, 1, -hand, slim);
    }

    private void poseTorso(PlayerModel<?> model, float twist, float lean, float bank) {
        ModelPart body = model.body;
        ModelPart head = model.head;
        float base = body.xRot;
        torso.rotationX(base * 0.5F + lean).rotateZ(bank).rotateY(twist);

        // Keep the bottom of the torso at the vanilla hip pivot, including when crouching.
        scratch.set(0, 12, 0).rotateX(base).add(-12 * torso.m10, -12 * torso.m11, -12 * torso.m12);
        body.setPos(body.x + scratch.x, body.y + scratch.y, body.z + scratch.z);
        setRotation(body, torso);
        // Align the neck with the torso and move it halfway back toward the shoulders as it leans.
        head.setPos(head.x + scratch.x, body.y, head.z + scratch.z + torso.m12);
        torso.transform(0, 2, 0, shoulders).add(body.x, body.y, body.z);
    }

    private static void poseHead(PlayerModel<?> model, float[] pose, int hand, float bank) {
        ModelPart head = model.head;
        // Preserve the player's look direction near the limits of neck rotation.
        float yawWeight = Math.clamp((85 - Math.abs(Mth.wrapDegrees(head.yRot * Mth.RAD_TO_DEG))) / 35, 0.0F, 1.0F);
        float pitchWeight = Math.clamp((90 - Math.abs(head.xRot * Mth.RAD_TO_DEG)) / 35, 0.0F, 1.0F);
        head.yRot += pose[HEAD_YAW] * hand * yawWeight * Mth.DEG_TO_RAD;
        head.xRot += pose[HEAD_PITCH] * pitchWeight * Mth.DEG_TO_RAD;
        head.zRot += bank * 0.45F * pitchWeight;
        model.hat.copyFrom(head);
    }

    private static void poseLegs(PlayerModel<?> model, float stride, float amount, boolean grounded) {
        if (!grounded) {
            float weight = Math.clamp(Math.abs(stride) / 24, 0.0F, 1.0F);
            model.rightLeg.xRot = Mth.lerp(weight, model.rightLeg.xRot, (stride - 6) * Mth.DEG_TO_RAD);
            model.leftLeg.xRot = Mth.lerp(weight, model.leftLeg.xRot, (-stride - 6) * Mth.DEG_TO_RAD);
            return;
        }

        // Keep the feet planted while standing, and give vanilla walking priority once moving.
        float stance = 1 - Math.clamp(amount * 1.5F, 0.0F, 1.0F);
        float step = Math.clamp(stride / 15, -1.0F, 1.0F) * stance;
        model.rightLeg.z += step * 0.9F;
        model.leftLeg.z -= step * 0.9F;
        model.rightLeg.xRot += step * 0.065F;
        model.leftLeg.xRot -= step * 0.065F;
        float spread = stance * 0.045F + Math.abs(step) * 0.055F;
        model.rightLeg.zRot += spread;
        model.leftLeg.zRot -= spread;
        model.rightLeg.yRot += spread * 1.5F;
        model.leftLeg.yRot -= spread * 1.5F;
    }

    private void aimArm(ModelPart arm, int side, int gripSide, boolean slim) {
        float shoulder = side * (slim ? 5.25F : 5.5F);
        float x = center.x + gripSide * offset.x - shoulder;
        float y = center.y + gripSide * offset.y;
        float z = center.z + gripSide * offset.z;
        float pitch = (float) Mth.atan2(z, y);
        float roll = (float) Mth.atan2(-x, Mth.sqrt(y * y + z * z));
        armRotation.set(torso).rotateX(pitch).rotateZ(roll);

        // Player arm pivots are off-center by one pixel (half a pixel for slim skins).
        armRotation.transform(side * (slim ? 0.5F : 1.0F), 0, 0, scratch);
        arm.setPos(shoulders.x + shoulder * torso.m00 - scratch.x, shoulders.y + shoulder * torso.m01 - scratch.y, shoulders.z + shoulder * torso.m02 - scratch.z);
        setRotation(arm, armRotation);
    }

    private static void setRotation(ModelPart part, Matrix3f rotation) {
        float cosYaw = Mth.sqrt(rotation.m12 * rotation.m12 + rotation.m22 * rotation.m22);
        part.xRot = (float) Math.atan2(rotation.m12, rotation.m22);
        part.yRot = (float) Math.atan2(-rotation.m02, cosYaw);
        part.zRot = (float) Math.atan2(rotation.m01, rotation.m00);
    }

    public static boolean renderItem(AbstractClientPlayer player, ItemStack stack, HumanoidArm arm, PoseStack poses, MultiBufferSource buffers, int light) {
        if (arm != player.getMainArm() || !GreatswordTwoHanded.isGreatsword(stack))
            return false;

        ThirdPersonAnimation animation = ThirdPersonAnimation.get(player);
        if (animation == null || !animation.renderer.ready)
            return false;

        GreatswordPlayerRenderer renderer = animation.renderer;
        poses.pushPose();
        try {
            poses.translate(renderer.grip.x / 16, renderer.grip.y / 16, renderer.grip.z / 16);
            poses.mulPose(renderer.blade);
            poses.translate(0, 0, -GRIP_TO_CENTER / 16);
            poses.mulPose(ALIGN_TEXTURE);
            animation.captureBlade(poses.last().pose());
            poses.scale(2, 2, 1);
            Minecraft.getInstance().getItemRenderer().renderStatic(player, stack, ItemDisplayContext.NONE, false, poses, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
        } finally {
            poses.popPose();
        }
        return true;
    }
}
