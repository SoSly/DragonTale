package org.sosly.dragontale.dev;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

public final class FabricRouteDebug implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(RoutePayload.TYPE, RoutePayload.CODEC);
    }
}
