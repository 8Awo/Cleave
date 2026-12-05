package com.dh.heavymetal;

import com.dh.heavymetal.network.ModNetworking;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(HeavyMetal.MOD_ID)
public class HeavyMetal {
    public static final String MOD_ID = "heavy_metal";

    public HeavyMetal(IEventBus modEventBus) {
        ModItems.ITEMS.register(modEventBus);
        modEventBus.addListener(this::buildCreativeTabs);
        modEventBus.addListener(ModNetworking::register);
    }

    private void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.COMBAT))
            event.accept(ModItems.GREATSWORD.get());
    }
}
