package org.sosly.dragontale.mixin.dev;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.behavior.AvoidObstacles;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AvoidObstacles.class, remap = false)
abstract class WaypointLogMixin {
    @Unique private Vec3 lastWaypoint;
    @Unique private BlockPos localObstruction;
    @Unique private String lastDecision;
    @Shadow private Vec3 exit;
    @Shadow private long exitDeadline;

    @Inject(method = "reset", at = @At("HEAD"))
    private void clearWaypoint(CallbackInfo callback) {
        lastWaypoint = null;
        localObstruction = null;
        lastDecision = null;
    }

    @Inject(method = "steerLocally", at = @At(value = "INVOKE",
        target = "Lorg/sosly/dragontale/entity/ai/control/LocalAvoidance;correction(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
    private void rememberObstruction(BaseDragon dragon, FlightPath path, Vec3 target, CallbackInfo callback) {
        localObstruction = dragon.getBrain().getMemory(Obstacles.OBSTRUCTION).orElseThrow();
    }

    @Inject(method = "steerLocally", at = {
        @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/sosly/dragontale/entity/ai/control/FlightControl;avoid(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V"),
        @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/sosly/dragontale/entity/ai/control/FlightControl;continueDuringSearch()V"),
        @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/sosly/dragontale/entity/ai/control/FlightControl;brakeWhilePlanning()V")
    })
    private void logLocalDecision(BaseDragon dragon, FlightPath path, Vec3 target, CallbackInfo callback) {
        String waypoint = dragon.getBrain().getMemory(Obstacles.DETOUR).map(Vec3::toString).orElse("none");
        if (waypoint.equals(lastDecision)) {
            return;
        }
        lastDecision = waypoint;
        DragonTale.LOGGER.info("Local avoidance: dragon=#{} tick={} position={} waypoint={} destination={} obstruction={}",
            dragon.getId(), dragon.level().getGameTime(), dragon.position(), waypoint,
            target, localObstruction.toShortString());
    }

    @Inject(method = "findExit", at = @At("RETURN"))
    private void logExit(BaseDragon dragon, long time, FlightPath path, CallbackInfo callback) {
        if (time == exitDeadline - 100) {
            DragonTale.LOGGER.info("Stuck: dragon=#{} tick={} position={} yaw={} exit={}",
                dragon.getId(), time, dragon.position(), dragon.getYRot(), exit);
        }
    }

    @ModifyExpressionValue(method = "followRoute", at = @At(value = "INVOKE",
        target = "Lorg/sosly/dragontale/entity/ai/control/FlightRoute;next(Lorg/sosly/dragontale/entity/ai/control/FlightPath;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 logWaypoint(Vec3 waypoint, @Local(argsOnly = true) BaseDragon dragon, @Local(argsOnly = true) Vec3 target) {
        if (waypoint != null && !waypoint.equals(lastWaypoint)) {
            DragonTale.LOGGER.info("A* waypoint: dragon=#{} tick={} position={} waypoint={} destination={}",
                dragon.getId(), dragon.level().getGameTime(), dragon.position(), waypoint, target);
        }
        lastWaypoint = waypoint;
        return waypoint;
    }
}
