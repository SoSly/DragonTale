package org.sosly.dragontale.mixin.dev;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.KeyboardHandler;
import org.lwjgl.glfw.GLFW;
import org.sosly.dragontale.dev.RouteOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = KeyboardHandler.class, remap = false)
abstract class KeyboardHandlerMixin {
    @Invoker("debugFeedback")
    protected abstract void showRouteFeedback(String message, Object... args);

    @WrapOperation(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyboardHandler;handleDebugKeys(I)Z"))
    private boolean toggleRoute(KeyboardHandler keyboard, int key, Operation<Boolean> original,
                                @Local(argsOnly = true, ordinal = 2) int action) {
        if (key != GLFW.GLFW_KEY_R) {
            return original.call(keyboard, key);
        }
        if (action == GLFW.GLFW_PRESS) {
            showRouteFeedback(RouteOverlay.toggle() ? "Dragon pathfinding shown" : "Dragon pathfinding hidden");
        }
        return true;
    }
}
