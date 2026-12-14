package com.dh.cleave;

import com.dh.cleave.network.ModNetworking;
import com.dh.cleave.registry.ModItems;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(Cleave.MOD_ID)
public class Cleave {
    public static final String MOD_ID = "cleave";

    public Cleave(IEventBus modEventBus) {
        ModItems.ITEMS.register(modEventBus);
        modEventBus.addListener(this::buildCreativeTabs);
        modEventBus.addListener(ModNetworking::register);
    }

    private void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.COMBAT))
            event.accept(ModItems.GREATSWORD.get());
    }
}
