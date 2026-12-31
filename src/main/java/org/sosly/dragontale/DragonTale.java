package org.sosly.dragontale;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

public final class DragonTale {
    public static final String MOD_ID = "dragontale";
    public static final Logger LOGGER = LogUtils.getLogger();

    private DragonTale() {}

    static void setup() {
        LOGGER.info("DragonTale loaded");
    }
}
