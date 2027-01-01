package org.sosly.dragontale.mixin.dev;

import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightEscape;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FlightEscape.class, remap = false)
abstract class EscapeLogMixin {
    @Shadow private Vec3 exit;
    @Shadow private long deadline;

    @Inject(method = "findExit", at = @At("RETURN"))
    private void logExit(BaseDragon dragon, FlightPath path, long time, CallbackInfo callback) {
        if (time == deadline - 100) {
            DragonTale.LOGGER.info("Stuck: dragon=#{} tick={} position={} yaw={} exit={}",
                dragon.getId(), time, dragon.position(), dragon.getYRot(), exit);
        }
    }
}
