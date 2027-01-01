package org.sosly.dragontale.mixin.dev;

import org.sosly.dragontale.client.DragonStatusHud;
import org.sosly.dragontale.dev.RouteOverlay;
import org.sosly.dragontale.network.DragonStatusPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DragonStatusHud.class, remap = false)
abstract class RouteHudMixin {
    @Inject(method = "update", at = @At("TAIL"))
    private static void clearRoute(DragonStatusPayload payload, CallbackInfo callback) {
        if (payload.lines().isEmpty()) {
            RouteOverlay.clear();
        }
    }
}
