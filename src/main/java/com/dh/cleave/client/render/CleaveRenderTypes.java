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
    private static final BooleanSupplier SHADER_PACK_ACTIVE = findShaderPackCheck();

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

    private static BooleanSupplier findShaderPackCheck() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            Method active = api.getMethod("isShaderPackInUse");
            return () -> {
                try {
                    return (boolean) active.invoke(iris);
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    return true;
                }
            };
        } catch (ClassNotFoundException ignored) {
            return () -> false;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return () -> true;
        }
    }
}
