package org.sosly.dragontale;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod(DragonTale.MOD_ID)
public final class NeoForgeDragonTale {
    public NeoForgeDragonTale(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(DragonTale::setup));
    }
}
