package org.sosly.dragontale.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "renderHitbox", at = @At("TAIL"))
    private static void renderDragonParts(PoseStack pose, VertexConsumer lines, Entity entity, float partialTick,
                                          float red, float green, float blue, CallbackInfo callback) {
        if (!(entity instanceof BaseDragon dragon)) {
            return;
        }
        Vec3 origin = renderPosition(dragon, partialTick);
        for (DragonPart part : dragon.getParts()) {
            Vec3 offset = renderPosition(part, partialTick).subtract(origin).subtract(part.position());
            LevelRenderer.renderLineBox(pose, lines, part.getBoundingBox().move(offset), 0.25F, 1F, 0F, 1F);
        }
    }

    @Unique
    private static Vec3 renderPosition(Entity entity, float partialTick) {
        return new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()),
            Mth.lerp(partialTick, entity.yOld, entity.getY()), Mth.lerp(partialTick, entity.zOld, entity.getZ()));
    }
}
