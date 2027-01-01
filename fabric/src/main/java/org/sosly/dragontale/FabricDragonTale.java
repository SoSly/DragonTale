package org.sosly.dragontale;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.sosly.dragontale.command.DragonCommands;
import org.sosly.dragontale.command.DragonStatusMonitor;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonParts;
import org.sosly.dragontale.entity.EntityTypes;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.sosly.dragontale.network.DragonStatusPayload;

public final class FabricDragonTale implements ModInitializer {
    @Override
    public void onInitialize() {
        DragonTale.setup();
        Registry.register(BuiltInRegistries.SENSOR_TYPE, Obstacles.ID, Obstacles.TYPE);
        Registry.register(BuiltInRegistries.MEMORY_MODULE_TYPE, Obstacles.OBSTRUCTION_ID, Obstacles.OBSTRUCTION);
        Registry.register(BuiltInRegistries.MEMORY_MODULE_TYPE, Obstacles.DETOUR_ID, Obstacles.DETOUR);
        PayloadTypeRegistry.playS2C().register(DragonStatusPayload.TYPE, DragonStatusPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> DragonStatusMonitor.tick());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> DragonStatusMonitor.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> DragonCommands.register(dispatcher));
        ServerEntityEvents.ENTITY_LOAD.register(DragonParts::track);
        ServerEntityEvents.ENTITY_UNLOAD.register(DragonParts::untrack);
        if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
            Registry.register(BuiltInRegistries.ENTITY_TYPE, EntityTypes.TEST_DRAGON_ID, EntityTypes.TEST_DRAGON);
            FabricDefaultAttributeRegistry.register(EntityTypes.TEST_DRAGON, BaseDragon.createAttributes());
        }
    }
}
