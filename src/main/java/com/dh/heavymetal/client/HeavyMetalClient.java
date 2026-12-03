package com.dh.heavymetal.client;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.greatsword.GreatswordClientExtensions;
import com.dh.heavymetal.registry.ModItems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class HeavyMetalClient {
    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new GreatswordClientExtensions(), ModItems.GREATSWORD.get());
    }
}
