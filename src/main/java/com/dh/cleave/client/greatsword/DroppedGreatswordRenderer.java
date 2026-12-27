package com.dh.cleave.client.greatsword;

import com.dh.cleave.client.animation.DroppedWeaponMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

public final class DroppedGreatswordRenderer {
    private static final float SCALE = 2.0F;
    private static final float TIP_X = 0.484375F;
    private static final float TIP_Y = 0.484375F;

    private static final float EMBED_DEPTH = 0.5F;

    private static final Map<ItemEntity, DroppedWeaponMotion> MOTIONS = new WeakHashMap<>();

    public static void render(ItemEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        double now = entity.tickCount + (double) partialTick;
        double distance = getGroundDistance(entity, partialTick);

        DroppedWeaponMotion motion = MOTIONS.computeIfAbsent(entity, key -> new DroppedWeaponMotion(key, now));
        motion.update(entity, now, distance, GreatswordInteraction.isTargeted(entity));

        float yaw = motion.getYaw();
        float rotation = motion.getRotation(now);
        float anchor = DroppedWeaponMotion.getGroundBlend(distance);
        Vector3f tip = new Vector3f(TIP_X * SCALE, TIP_Y * SCALE, 0.0F).rotateZ(rotation * Mth.DEG_TO_RAD).rotateY(yaw * Mth.DEG_TO_RAD);

        float x = -tip.x * anchor;
        float y = 0.125F * (1.0F - anchor) - tip.y * anchor - EMBED_DEPTH * anchor;
        float z = -tip.z * anchor;
        if (Double.isFinite(distance))
            y = Math.max(y, (float) (-distance - tip.y - EMBED_DEPTH * anchor));

        poseStack.pushPose();
        try {
            poseStack.translate(x, y, z);
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rotation));
            poseStack.scale(SCALE, SCALE, 1.0F);

            ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
            BakedModel model = renderer.getModel(entity.getItem(), entity.level(), null, entity.getId());
            renderer.render(entity.getItem(), ItemDisplayContext.NONE, false, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, model);

            float opacity = motion.getOutlineOpacity();
            if (opacity > 0.0F) {
                SpriteContents sprite = model.getParticleIcon(ModelData.EMPTY).contents();
                GreatswordOutline.submit(sprite, poseStack.last(), opacity);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static double getGroundDistance(ItemEntity entity, float partialTick) {
        if (entity.isInLava())
            return Double.POSITIVE_INFINITY;

        Vec3 position = entity.getPosition(partialTick);
        BlockHitResult hit = entity.level().clip(new ClipContext(position.add(0.0, 0.05, 0.0), position.add(0.0, -1.5, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (hit.getType() == HitResult.Type.MISS)
            return entity.onGround() ? 0.0 : Double.POSITIVE_INFINITY;

        return Math.max(0.0, position.y - hit.getLocation().y);
    }
}