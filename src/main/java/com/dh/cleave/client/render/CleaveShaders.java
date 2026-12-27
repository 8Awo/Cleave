package com.dh.cleave.client.render;

import com.dh.cleave.Cleave;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

@EventBusSubscriber(modid = Cleave.MOD_ID, value = Dist.CLIENT)
public final class CleaveShaders {
    private static ShaderInstance weaponTrail;
    private static ShaderInstance pickupOutline;

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        ShaderInstance shader = new ShaderInstance(
                event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(Cleave.MOD_ID, "weapon_trail"),
                DefaultVertexFormat.POSITION_TEX_COLOR
        );
        ShaderInstance outline = new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(Cleave.MOD_ID, "pickup_outline"), DefaultVertexFormat.POSITION);

        event.registerShader(shader, loadedShader -> weaponTrail = loadedShader);
        event.registerShader(outline, loaded -> pickupOutline = loaded);
    }

    public static ShaderInstance getWeaponTrail() {
        return weaponTrail;
    }

    public static ShaderInstance getPickupOutline() {
        return pickupOutline;
    }
}