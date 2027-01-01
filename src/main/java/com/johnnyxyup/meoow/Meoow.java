package com.johnnyxyup.meoow;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Meoow implements ModInitializer {
    public static final String MOD_ID = "meoow";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Meoow loaded.");
    }
}
