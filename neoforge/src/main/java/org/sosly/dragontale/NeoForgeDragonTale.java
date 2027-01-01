package org.sosly.dragontale;

import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.sosly.dragontale.client.DragonStatusHud;
import org.sosly.dragontale.command.DragonCommands;
import org.sosly.dragontale.command.DragonStatusMonitor;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.EntityTypes;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.sosly.dragontale.network.DragonStatusPayload;

@Mod(DragonTale.MOD_ID)
public final class NeoForgeDragonTale {
    public NeoForgeDragonTale(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(DragonTale::setup));
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToClient(
            DragonStatusPayload.TYPE, DragonStatusPayload.CODEC, (payload, context) -> DragonStatusHud.update(payload)));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> DragonStatusMonitor.tick());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> DragonStatusMonitor.clear());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> DragonCommands.register(event.getDispatcher()));
        bus.addListener((RegisterEvent event) -> {
            event.register(Registries.SENSOR_TYPE, registry -> registry.register(Obstacles.ID, Obstacles.TYPE));
            event.register(Registries.MEMORY_MODULE_TYPE, registry -> {
                registry.register(Obstacles.OBSTRUCTION_ID, Obstacles.OBSTRUCTION);
                registry.register(Obstacles.DETOUR_ID, Obstacles.DETOUR);
            });
        });
        if (!FMLEnvironment.production) {
            bus.addListener((RegisterEvent event) -> event.register(Registries.ENTITY_TYPE, registry ->
                registry.register(EntityTypes.TEST_DRAGON_ID, EntityTypes.TEST_DRAGON)));
            bus.addListener((EntityAttributeCreationEvent event) ->
                event.put(EntityTypes.TEST_DRAGON, BaseDragon.createAttributes().build()));
        }
    }
}
