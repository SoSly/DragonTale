package org.sosly.dragontale.entity;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public interface DragonParts {
    Int2ObjectMap<DragonPart> dragontaleParts();

    static void track(Entity entity, Level level) {
        if (entity instanceof BaseDragon dragon) {
            var parts = ((DragonParts) level).dragontaleParts();
            for (DragonPart part : dragon.getParts()) {
                parts.put(part.getId(), part);
            }
        }
    }

    static void untrack(Entity entity, Level level) {
        if (entity instanceof BaseDragon dragon) {
            var parts = ((DragonParts) level).dragontaleParts();
            for (DragonPart part : dragon.getParts()) {
                parts.remove(part.getId(), part);
            }
        }
    }
}
