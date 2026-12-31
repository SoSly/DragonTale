package org.sosly.dragontale;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricDragonTaleTest {
    @Test
    void registersMainEntrypoint() {
        var entries = FabricLoader.getInstance().getEntrypointContainers("main", ModInitializer.class);
        assertTrue(entries.stream().anyMatch(entry -> DragonTale.MOD_ID.equals(entry.getProvider().getMetadata().getId())
                && entry.getEntrypoint() instanceof FabricDragonTale));
    }
}
