package org.sosly.dragontale;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DragonTaleTest {
    @Test
    void cherryBlossomFitsTheDragonLayer() throws IOException {
        try (var stream = DragonTale.class.getResourceAsStream("/assets/dragontale/textures/entity/dragon/cherry_blossom.png")) {
            assertNotNull(stream);
            var skin = ImageIO.read(stream);
            assertEquals(256, skin.getWidth());
            assertEquals(256, skin.getHeight());
        }
    }

    @Test
    void includesSeriesBanner() throws IOException {
        try (var stream = DragonTale.class.getResourceAsStream("/" + DragonTale.MOD_ID + ".png")) {
            assertNotNull(stream);
            var banner = ImageIO.read(stream);
            assertNotNull(banner);
            assertEquals(400, banner.getWidth());
            assertEquals(101, banner.getHeight());
        }
    }
}
