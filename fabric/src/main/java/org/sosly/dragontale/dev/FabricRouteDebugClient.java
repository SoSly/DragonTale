package org.sosly.dragontale.dev;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class FabricRouteDebugClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(RoutePayload.TYPE, (payload, context) -> RouteOverlay.update(payload));
    }
}
