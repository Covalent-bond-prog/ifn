package com.covalent.ifn.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PoolUiLog {

    private static final Logger LOGGER = LoggerFactory.getLogger("ifn-pool-ui");

    public static void log(String format, Object... args) {
        LOGGER.info("[IFN-POOL] " + format, args);
    }

    private PoolUiLog() {
    }
}
