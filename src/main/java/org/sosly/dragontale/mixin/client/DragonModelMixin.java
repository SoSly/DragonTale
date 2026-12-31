package org.sosly.dragontale.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.sosly.dragontale.renderer.model.DragonModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonRenderer.DragonModel.class)
abstract class DragonModelMixin {
    @WrapOperation(method = "renderToBuffer", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;oFlapTime:F"))
    private float previousFlap(EnderDragon boss, Operation<Float> original) {
        return (Object) this instanceof DragonModel model ? model.animation().previousFlap() : original.call(boss);
    }

    @WrapOperation(method = "renderToBuffer", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;flapTime:F"))
    private float flap(EnderDragon boss, Operation<Float> original) {
        return (Object) this instanceof DragonModel model ? model.animation().flap() : original.call(boss);
    }

    @WrapOperation(method = "renderToBuffer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;getLatencyPos(IF)[D"))
    private double[] flightHistory(EnderDragon boss, int age, float partialTick, Operation<double[]> original) {
        if ((Object) this instanceof DragonModel model) {
            var animation = model.animation();
            return new double[] {animation.yaw(age, partialTick), animation.height(age, partialTick), 0};
        }
        return original.call(boss, age, partialTick);
    }

    @WrapOperation(method = "renderToBuffer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;getHeadPartYOffset(I[D[D)F"))
    private float neckOffset(EnderDragon boss, int index, double[] origin, double[] sample, Operation<Float> original) {
        if ((Object) this instanceof DragonModel model) {
            return model.animation().neckOffset(index, origin, sample);
        }
        return original.call(boss, index, origin, sample);
    }

    @Inject(method = "renderToBuffer", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void poseHead(CallbackInfo callback) {
        if ((Object) this instanceof DragonModel model) {
            model.applyHeadPose();
        }
    }
}
