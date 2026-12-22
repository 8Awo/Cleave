package com.dh.cleave.client.render;

import com.dh.cleave.client.animation.BladeRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class WeaponTrailTexture {
    private static final float CUTOFF = 0.01F;
    private final Vector3f left = new Vector3f();
    private final Vector3f right = new Vector3f();

    public void emit(VertexConsumer consumer, PoseStack.Pose matrix, BladeRig.Segment start, BladeRig.Segment end, float u0, float u1, float life0, float life1) {
        life0 = (int) (life0 * 255.0F) / 255.0F;
        life1 = (int) (life1 * 255.0F) / 255.0F;
        if (life1 <= CUTOFF)
            return;

        float first = life0 < CUTOFF ? (CUTOFF - life0) / (life1 - life0) : 0.0F;
        float du = u1 - u0;
        float dl = life1 - life0;
        float phase = Math.max(Math.abs(80.0F * du + 7.0F * dl), Math.abs(173.0F * du - 12.0F * dl));
        int steps = Math.clamp((int) Math.ceil(2.0F * phase * (1.0F - first)), life0 < 0.2F ? 16 : 6, 48);
        sample(start, end, first, Mth.lerp(first, u0, u1), Mth.lerp(first, life0, life1));

        for (int i = 1; i <= steps; i++) {
            vertex(consumer, matrix, left);
            vertex(consumer, matrix, right);
            float t = Mth.lerp((float) i / steps, first, 1.0F);
            sample(start, end, t, Mth.lerp(t, u0, u1), Mth.lerp(t, life0, life1));
            vertex(consumer, matrix, right);
            vertex(consumer, matrix, left);
        }
    }

    private void sample(BladeRig.Segment start, BladeRig.Segment end, float t, float u, float life) {
        float age = 1.0F - life;
        float wave = (float) (Math.sin(u * 80.0F - age * 7.0F) * 0.025 + Math.sin(u * 173.0F + age * 12.0F) * 0.012);
        float center = 0.5F + wave * life;
        float halfWidth = 0.4F * (float) Math.sqrt(life);
        position(left, start, end, t, center - halfWidth);
        position(right, start, end, t, center + halfWidth);
    }

    private static void position(Vector3f out, BladeRig.Segment start, BladeRig.Segment end, float t, float v) {
        if (v < t)
            out.set(start.base()).mul(1.0F - t).fma(t - v, end.base()).fma(v, end.tip());
        else
            out.set(start.base()).mul(1.0F - v).fma(v - t, start.tip()).fma(t, end.tip());
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose matrix, Vector3f position) {
        consumer.addVertex(matrix, position).setColor(0.94F, 0.96F, 1.0F, 0.4F);
    }
}
