package com.dh.cleave.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class CleaveRenderTypes {
    public static final RenderType WEAPON_TRAIL = trail("cleave_weapon_trail", DefaultVertexFormat.POSITION_TEX_COLOR, CleaveShaders::getWeaponTrail);
    public static final RenderType COLOR_TRAIL = trail("cleave_color_trail", DefaultVertexFormat.POSITION_COLOR, GameRenderer::getPositionColorShader);
    public static final RenderType PICKUP_OUTLINE_DEPTH = RenderType.create("cleave_pickup_outline_depth", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                    .setCullState(RenderStateShard.CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));
    public static final RenderType PICKUP_OUTLINE = RenderType.create("cleave_pickup_outline", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.CULL)
                    .setDepthTestState(RenderStateShard.EQUAL_DEPTH_TEST)
                    .createCompositeState(false));
    public static final RenderType PICKUP_MASK = RenderType.create("cleave_pickup_mask", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));

    private static final BooleanSupplier SHADER_PACK_ACTIVE = findIrisCheck("isShaderPackInUse", true);
    private static final BooleanSupplier SHADOW_PASS = findIrisCheck("isRenderingShadowPass", false);

    private static RenderType trail(String name, VertexFormat format, Supplier<ShaderInstance> shader) {
        return RenderType.create(name, format, VertexFormat.Mode.QUADS, 4096, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(shader))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .createCompositeState(false));
    }

    public static boolean useColorTrail() {
        return CleaveShaders.getWeaponTrail() == null || SHADER_PACK_ACTIVE.getAsBoolean();
    }

    public static boolean isShadowPass() {
        return SHADOW_PASS.getAsBoolean();
    }

    private static BooleanSupplier findIrisCheck(String name, boolean fallback) {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            Method active = api.getMethod(name);

            return () -> {
                try {
                    return (boolean) active.invoke(iris);
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    return fallback;
                }
            };
        } catch (ClassNotFoundException ignored) {
            return () -> false;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return () -> fallback;
        }
    }
}
