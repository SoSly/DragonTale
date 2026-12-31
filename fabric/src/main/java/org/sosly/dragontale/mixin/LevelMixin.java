package org.sosly.dragontale.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.sosly.dragontale.entity.DragonPart;
import org.sosly.dragontale.entity.DragonParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class LevelMixin implements DragonParts {
    @Unique
    private final Int2ObjectMap<DragonPart> dragontaleParts = new Int2ObjectOpenHashMap<>();

    @Override
    public Int2ObjectMap<DragonPart> dragontaleParts() {
        return dragontaleParts;
    }

    @Inject(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"))
    private void includeParts(Entity except, AABB box, Predicate<? super Entity> filter, CallbackInfoReturnable<List<Entity>> result) {
        if (dragontaleParts.isEmpty()) {
            return;
        }
        for (DragonPart part : dragontaleParts.values()) {
            if (!part.is(except) && part.getBoundingBox().intersects(box) && filter.test(part)) {
                result.getReturnValue().add(part);
            }
        }
    }

    @Inject(method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;Ljava/util/List;I)V", at = @At("RETURN"))
    private <T extends Entity> void includeTypedParts(EntityTypeTest<Entity, T> type, AABB box, Predicate<? super T> filter,
                                                      List<? super T> result, int limit, CallbackInfo callback) {
        if (dragontaleParts.isEmpty() || result.size() >= limit) {
            return;
        }
        for (DragonPart part : dragontaleParts.values()) {
            if (!part.getBoundingBox().intersects(box)) {
                continue;
            }
            T match = type.tryCast(part);
            if (match != null && filter.test(match)) {
                result.add(match);
                if (result.size() >= limit) {
                    return;
                }
            }
        }
    }
}
