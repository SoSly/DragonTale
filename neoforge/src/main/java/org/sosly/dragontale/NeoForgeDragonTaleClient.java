package org.sosly.dragontale;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.sosly.dragontale.entity.EntityTypes;
import org.sosly.dragontale.renderer.entity.DragonRenderer;

@EventBusSubscriber(modid = DragonTale.MOD_ID, value = Dist.CLIENT)
public final class NeoForgeDragonTaleClient {
    private NeoForgeDragonTaleClient() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (!FMLEnvironment.production) {
            event.registerEntityRenderer(EntityTypes.TEST_DRAGON, DragonRenderer::new);
        }
    }
}
