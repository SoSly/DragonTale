package org.sosly.dragontale.dev;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.sosly.dragontale.DragonTale;

@EventBusSubscriber(modid = DragonTale.MOD_ID)
public final class NeoForgeRouteDebug {
    private NeoForgeRouteDebug() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(RoutePayload.TYPE, RoutePayload.CODEC, (payload, context) -> RouteOverlay.update(payload));
    }
}
