package com.dh.heavymetal.client.render;

import com.dh.heavymetal.HeavyMetal;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class HeavyMetalShaders {
    private static ShaderInstance weaponTrail;

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        ShaderInstance shader = new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "weapon_trail"),
                DefaultVertexFormat.POSITION_TEX_COLOR
        );

        event.registerShader(shader, loadedShader -> weaponTrail = loadedShader);
    }

    public static ShaderInstance getWeaponTrail() {
        return weaponTrail;
    }
}