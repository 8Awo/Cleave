package com.dh.cleave.client.greatsword;

import com.dh.cleave.client.render.CleaveRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.util.FastColor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

public final class GreatswordOutline {
    private static final int COLOR = 0xA6E8E5E0;
    private static final float BODY_DEPTH = 1.0F / 32.0F;
    private static final float OUTLINE_DEPTH = 3.0F / 32.0F;

    private static SpriteContents cachedSprite;
    private static Vector3f[] vertices;
    private static Vector3f[] bodyVertices;

    private static BitSet generate(SpriteContents sprite, int radius) {
        int width = sprite.width();
        int height = sprite.height();
        int stride = width + 2;

        BitSet expanded = new BitSet(stride * (height + 2));
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (sprite.isTransparent(0, x, y))
                    continue;

                int index = (y + 1) * stride + (x + 1);
                for (int dy = -radius; dy <= radius; dy++) {
                    int center = index + dy * stride;
                    expanded.set(center - radius, center + radius + 1);
                }
            }
        }

        return expanded;
    }

    private static void addSide(List<Vector3f> result, float x0, float y0, float x1, float y1, float d) {
        result.add(new Vector3f(x0, y0, -d));
        result.add(new Vector3f(x1, y1, -d));
        result.add(new Vector3f(x1, y1, d));
        result.add(new Vector3f(x0, y0, d));
    }

    private static Vector3f[] buildVertices(SpriteContents sprite, int radius, float d) {
        BitSet mask = generate(sprite, radius);
        int width = sprite.width();
        int height = sprite.height();
        int stride = width + 2;

        List<Vector3f> result = new ArrayList<>();
        for (int start = mask.nextSetBit(0); start >= 0; ) {
            int row = start / stride;
            int rowStart = row * stride;
            int end = Math.min(mask.nextClearBit(start), rowStart + stride);

            float left = (start - rowStart - 1) / (float) width - 0.5F;
            float right = (end - rowStart - 1) / (float) width - 0.5F;
            float top = 0.5F - (row - 1) / (float) height;
            float bottom = 0.5F - row / (float) height;

            //forward, backward
            result.add(new Vector3f(left, top, d));
            result.add(new Vector3f(right, top, d));
            result.add(new Vector3f(right, bottom, d));
            result.add(new Vector3f(left, bottom, d));
            result.add(new Vector3f(left, bottom, -d));
            result.add(new Vector3f(right, bottom, -d));
            result.add(new Vector3f(right, top, -d));
            result.add(new Vector3f(left, top, -d));
            //left, right
            addSide(result, left, bottom, left, top, d);
            addSide(result, right, top, right, bottom, d);
            //top, bottom
            for (int i = start; i < end; i++) {
                float x0 = (i - rowStart - 1) / (float) width - 0.5F;
                float x1 = (i - rowStart) / (float) width - 0.5F;
                if (row == 0 || !mask.get(i - stride))
                    addSide(result, x0, top, x1, top, d);
                if (!mask.get(i + stride))
                    addSide(result, x1, bottom, x0, bottom, d);
            }

            start = mask.nextSetBit(end);
        }

        return result.toArray(Vector3f[]::new);
    }

    static void render(SpriteContents sprite, PoseStack.Pose pose, MultiBufferSource buffer, float opacity) {
        if (cachedSprite != sprite) {
            vertices = buildVertices(sprite, 1, OUTLINE_DEPTH);
            bodyVertices = buildVertices(sprite, 0, BODY_DEPTH);
            cachedSprite = sprite;
        }

        int alpha = Math.round(FastColor.ARGB32.alpha(COLOR) * opacity);
        if (alpha == 0)
            return;

        int color = FastColor.ARGB32.color(alpha, COLOR);
        draw(buffer.getBuffer(CleaveRenderTypes.PICKUP_OUTLINE_DEPTH), pose, color);
        draw(buffer.getBuffer(CleaveRenderTypes.PICKUP_OUTLINE), pose, color);
    }

    private static void draw(VertexConsumer consumer, PoseStack.Pose pose, int color) {
        for (Vector3f vertex : vertices)
            consumer.addVertex(pose, vertex).setColor(color);
    }

    static void submit(SpriteContents sprite, PoseStack.Pose pose, float opacity) {
        if (cachedSprite != sprite) {
            bodyVertices = buildVertices(sprite, 0, BODY_DEPTH);
            cachedSprite = sprite;
        }

        int alpha = Math.round(FastColor.ARGB32.alpha(COLOR) * opacity);
        GreatswordMask.submit(pose, bodyVertices, FastColor.ARGB32.color(alpha, COLOR));
    }
}