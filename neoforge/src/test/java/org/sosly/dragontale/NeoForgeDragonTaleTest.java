package org.sosly.dragontale;

import net.neoforged.fml.ModList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NeoForgeDragonTaleTest {
    @Test
    void loadsDragonTale() {
        var container = ModList.get().getModContainerById(DragonTale.MOD_ID).orElseThrow();
        assertEquals("DragonTale", container.getModInfo().getDisplayName());
    }
}
