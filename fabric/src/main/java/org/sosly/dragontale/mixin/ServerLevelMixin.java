package org.sosly.dragontale.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.sosly.dragontale.entity.DragonPart;
import org.sosly.dragontale.entity.DragonParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "getEntityOrPart", at = @At("RETURN"), cancellable = true)
    private void findDragonPart(int id, CallbackInfoReturnable<Entity> result) {
        if (result.getReturnValue() == null) {
            DragonPart part = ((DragonParts) this).dragontaleParts().get(id);
            if (part != null) {
                result.setReturnValue(part);
            }
        }
    }
}
