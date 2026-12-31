package org.sosly.dragontale;

import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.sosly.dragontale.command.DragonCommands;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.EntityTypes;

@Mod(DragonTale.MOD_ID)
public final class NeoForgeDragonTale {
    public NeoForgeDragonTale(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(DragonTale::setup));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> DragonCommands.register(event.getDispatcher()));
        if (!FMLEnvironment.production) {
            bus.addListener((RegisterEvent event) -> event.register(Registries.ENTITY_TYPE, registry ->
                registry.register(EntityTypes.TEST_DRAGON_ID, EntityTypes.TEST_DRAGON)));
            bus.addListener((EntityAttributeCreationEvent event) ->
                event.put(EntityTypes.TEST_DRAGON, BaseDragon.createAttributes().build()));
        }
    }
}
