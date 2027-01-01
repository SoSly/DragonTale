package org.sosly.dragontale.mixin.dev;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.sosly.dragontale.dev.RouteOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DebugRenderer.class, remap = false)
abstract class DebugRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void drawRoute(PoseStack pose, MultiBufferSource.BufferSource buffers, double x, double y, double z, CallbackInfo callback) {
        RouteOverlay.render(pose, buffers, x, y, z);
    }
}
