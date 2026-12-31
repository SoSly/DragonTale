package org.sosly.dragontale.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.sosly.dragontale.network.DragonStatusPayload;

public final class DragonStatusHud {
    private static DragonStatusPayload status = DragonStatusPayload.CLOSED;

    private DragonStatusHud() {}

    public static void update(DragonStatusPayload payload) {
        status = payload;
    }

    public static void render(GuiGraphics graphics) {
        if (status.lines().isEmpty() || Minecraft.getInstance().options.hideGui) {
            return;
        }
        var font = Minecraft.getInstance().font;
        int right = graphics.guiWidth() - 4;
        int maxWidth = Math.min(260, right - 4);
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (var line : status.lines()) {
            lines.addAll(font.split(line, maxWidth));
        }
        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        int left = right - width;
        int y = 4;
        graphics.fill(left - 2, y - 2, right + 2, y + lines.size() * font.lineHeight + 1, 0x90000000);
        for (var line : lines) {
            graphics.drawString(font, line, left, y, 0xE0E0E0, false);
            y += font.lineHeight;
        }
    }
}
