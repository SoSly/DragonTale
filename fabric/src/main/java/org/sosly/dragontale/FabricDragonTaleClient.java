package org.sosly.dragontale;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.loader.api.FabricLoader;
import org.sosly.dragontale.entity.DragonParts;
import org.sosly.dragontale.entity.EntityTypes;
import org.sosly.dragontale.renderer.entity.DragonRenderer;

public final class FabricDragonTaleClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientEntityEvents.ENTITY_LOAD.register(DragonParts::track);
        ClientEntityEvents.ENTITY_UNLOAD.register(DragonParts::untrack);
        if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
            EntityRendererRegistry.register(EntityTypes.TEST_DRAGON, DragonRenderer::new);
        }
    }
}
