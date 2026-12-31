package org.sosly.dragontale;

import net.fabricmc.api.ModInitializer;

public final class FabricDragonTale implements ModInitializer {
    @Override
    public void onInitialize() {
        DragonTale.setup();
    }
}
