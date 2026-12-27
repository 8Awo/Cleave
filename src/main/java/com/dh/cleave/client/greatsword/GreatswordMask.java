package com.dh.cleave.client.greatsword;

import com.dh.cleave.Cleave;
import com.dh.cleave.client.render.CleaveRenderTypes;
import com.dh.cleave.client.render.CleaveShaders;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = Cleave.MOD_ID, value = Dist.CLIENT)
public final class GreatswordMask {
    private static final boolean DEBUG_MASK = false;
    private static final List<Entry> pending = new ArrayList<>();
    private static final int OUTLINE_RADIUS = 8;

    private static TextureTarget mask;
    private static TextureTarget horizontalMask;

    private record Entry(PoseStack.Pose pose, Vector3f[] vertices, int color) {}

    static void submit(PoseStack.Pose pose, Vector3f[] vertices, int color) {
        if (CleaveRenderTypes.isShadowPass())
            return;

        if (vertices.length > 0 && (color >>> 24) > 0)
            pending.add(new Entry(pose.copy(), vertices, color));
    }

    @SubscribeEvent
    public static void beginFrame(RenderFrameEvent.Pre event) {
        pending.clear();
    }

    @SubscribeEvent
    public static void renderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || pending.isEmpty())
            return;

        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        Vector4f bounds = getScreenBounds(event, main);
        Matrix4fStack view = RenderSystem.getModelViewStack();

        boolean previousDepthMask = GL30.glGetBoolean(GL30.GL_DEPTH_WRITEMASK);
        view.pushMatrix();
        RenderSystem.backupProjectionMatrix();

        try {
            RenderSystem.depthMask(true);
            mask = prepare(mask, main);

            view.set(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), RenderSystem.getVertexSorting());

            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Entry entry : pending) {
                for (Vector3f vertex : entry.vertices())
                    builder.addVertex(entry.pose(), vertex).setColor(entry.color());
            }

            if (DEBUG_MASK) {
                Matrix4f inverseView = new Matrix4f(event.getModelViewMatrix()).invert();

                builder.addVertex(inverseView, -0.05F, 0.03F, -0.2F).setColor(0xFF00FF00);
                builder.addVertex(inverseView, -0.04F, 0.03F, -0.2F).setColor(0xFF00FF00);
                builder.addVertex(inverseView, -0.04F, 0.04F, -0.2F).setColor(0xFF00FF00);
                builder.addVertex(inverseView, -0.05F, 0.04F, -0.2F).setColor(0xFF00FF00);
            }
            CleaveRenderTypes.PICKUP_MASK.draw(builder.buildOrThrow());
        } finally {
            RenderSystem.depthMask(previousDepthMask);

            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();

            main.bindWrite(true);
            pending.clear();
        }

        if (DEBUG_MASK) {
            try {
                GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mask.frameBufferId);
                GlStateManager._glBlitFrameBuffer(0, 0, mask.width, mask.height, 0, 0, main.viewWidth / 3, main.viewHeight / 3, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
            } finally {
                main.bindWrite(true);
            }
        } else
            composite(main, previousDepthMask, bounds);
    }

    @SubscribeEvent
    public static void shutdown(GameShuttingDownEvent event) {
        if (mask != null) {
            mask.destroyBuffers();
            mask = null;
        }

        if (horizontalMask != null) {
            horizontalMask.destroyBuffers();
            horizontalMask = null;
        }
    }

    private static void prepare(RenderTarget main) {
        int width = main.viewWidth;
        int height = main.viewHeight;
        if (mask == null) {
            mask = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            mask.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        } else if (mask.width != width || mask.height != height)
            mask.resize(width, height, Minecraft.ON_OSX);

        mask.clear(Minecraft.ON_OSX);
        mask.bindWrite(true);
    }

    private static TextureTarget prepare(TextureTarget target, RenderTarget main) {
        int width = main.viewWidth;
        int height = main.viewHeight;
        if (target == null) {
            target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        } else if (target.width != width || target.height != height)
            target.resize(width, height, Minecraft.ON_OSX);

        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);

        return target;
    }

    private static void composite(RenderTarget main, boolean previousDepthMask, Vector4f bounds) {
        ShaderInstance shader = CleaveShaders.getPickupOutline();
        if (shader == null)
            return;

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL30.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();

        try {
            try {
                horizontalMask = prepare(horizontalMask, main);
                drawPass(shader, mask, bounds, true);
            } finally {
                main.bindWrite(true);
            }

            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            drawPass(shader, horizontalMask, bounds, false);
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(previousDepthMask);
        }
    }

    private static void drawPass(ShaderInstance shader, TextureTarget input, Vector4f bounds, boolean horizontal) {
        shader.setSampler("MaskColor", input.getColorTextureId());
        shader.setSampler("MaskDepth", input.getDepthTextureId());
        shader.setSampler("OriginalDepth", mask.getDepthTextureId());

        shader.safeGetUniform("RADIUS").set(OUTLINE_RADIUS);
        shader.safeGetUniform("Horizontal").set(horizontal ? 1 : 0);

        try {
            shader.apply();

            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            builder.addVertex(bounds.x, bounds.y, 0.0F);
            builder.addVertex(bounds.z, bounds.y, 0.0F);
            builder.addVertex(bounds.z, bounds.w, 0.0F);
            builder.addVertex(bounds.x, bounds.w, 0.0F);

            BufferUploader.draw(builder.buildOrThrow());
        } finally {
            shader.clear();
        }
    }

    private static Vector4f getScreenBounds(RenderLevelStageEvent event, RenderTarget main) {
        Matrix4f vp = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        Matrix4f mvp = new Matrix4f();

        Vector4f p = new Vector4f();
        Vector4f bounds = new Vector4f(1, 1, -1, -1);
        for (Entry entry : pending) {
            vp.mul(entry.pose().pose(), mvp);

            for (Vector3f vertex : entry.vertices()) {
                mvp.transform(p.set(vertex, 1.0F));
                if (p.w <= 0.0F)
                    return bounds.set(-1, -1, 1, 1);

                float x = p.x / p.w;
                float y = p.y / p.w;

                bounds.x = Math.min(bounds.x, x);
                bounds.y = Math.min(bounds.y, y);
                bounds.z = Math.max(bounds.z, x);
                bounds.w = Math.max(bounds.w, y);
            }
        }

        float padding = 2.0F * (OUTLINE_RADIUS + 1);
        float dx = padding / main.viewWidth;
        float dy = padding / main.viewHeight;

        return bounds.add(-dx, -dy, dx, dy);
    }
}