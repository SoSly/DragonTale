package org.sosly.dragontale.mixin.dev;

import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.sosly.dragontale.command.DragonStatusMonitor;
import org.sosly.dragontale.dev.RoutePayload;
import org.sosly.dragontale.entity.BaseDragon;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DragonStatusMonitor.class, remap = false)
abstract class RouteMonitorMixin {
    @Shadow @Final private BaseDragon dragon;
    @Unique private RoutePayload lastRoute;

    @Inject(method = "update", at = @At("RETURN"))
    private void sendRoute(ServerGamePacketListenerImpl connection, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValueZ()) {
            return;
        }
        RoutePayload route = RoutePayload.capture(dragon);
        if (!route.equals(lastRoute)) {
            connection.send(new ClientboundCustomPayloadPacket(route));
            lastRoute = route;
        }
    }
}
