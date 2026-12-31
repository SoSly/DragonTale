package org.sosly.dragontale;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.sosly.dragontale.command.DragonCommands;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonParts;
import org.sosly.dragontale.entity.EntityTypes;

public final class FabricDragonTale implements ModInitializer {
    @Override
    public void onInitialize() {
        DragonTale.setup();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> DragonCommands.register(dispatcher));
        ServerEntityEvents.ENTITY_LOAD.register(DragonParts::track);
        ServerEntityEvents.ENTITY_UNLOAD.register(DragonParts::untrack);
        if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
            Registry.register(BuiltInRegistries.ENTITY_TYPE, EntityTypes.TEST_DRAGON_ID, EntityTypes.TEST_DRAGON);
            FabricDefaultAttributeRegistry.register(EntityTypes.TEST_DRAGON, BaseDragon.createAttributes());
        }
    }
}
