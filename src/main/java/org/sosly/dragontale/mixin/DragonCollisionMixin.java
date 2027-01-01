package org.sosly.dragontale.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class DragonCollisionMixin {
    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private void collideDragonParts(Vec3 movement, CallbackInfoReturnable<Vec3> callback) {
        if ((Object) this instanceof BaseDragon dragon && dragon.flight().isFlying()) {
            callback.setReturnValue(new FlightPath(dragon).collide(movement));
        }
    }
}
