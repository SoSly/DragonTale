package org.sosly.dragontale.dev;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RouteOverlay {
    private static RoutePayload route;
    private static boolean visible;

    private RouteOverlay() {}

    public static boolean toggle() {
        visible = !visible;
        return visible;
    }

    public static void update(RoutePayload payload) {
        route = payload;
    }

    public static void clear() {
        route = null;
    }

    public static void render(PoseStack pose, MultiBufferSource buffers, double x, double y, double z) {
        var level = Minecraft.getInstance().level;
        if (!visible || route == null || level == null || !route.dimension().equals(level.dimension().location())) {
            return;
        }
        Vec3 camera = new Vec3(x, y, z);
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        route.destination().ifPresent(target -> LevelRenderer.renderLineBox(pose, lines,
            AABB.ofSize(target.subtract(camera), 1, 1, 1), 1F, 0.84F, 0F, 1F));
        var points = route.points();
        for (int i = 1; i < points.size(); i++) {
            Vec3 start = points.get(i - 1).subtract(camera);
            Vec3 end = points.get(i).subtract(camera);
            Vec3 direction = end.subtract(start).normalize();
            if (direction.lengthSqr() > 0) {
                vertex(lines, pose.last(), start, direction);
                vertex(lines, pose.last(), end, direction);
            }
        }
    }

    private static void vertex(VertexConsumer lines, PoseStack.Pose pose, Vec3 point, Vec3 direction) {
        lines.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
            .setColor(0.1F, 0.4F, 1F, 1F)
            .setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z);
    }
}
