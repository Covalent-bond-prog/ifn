package com.covalent.ifn.factory;

public interface IFactoryDevice {

    String factoryDeviceName();

    default int factoryChannels() {
        return 1;
    }

    default boolean needsFactoryAddress() {
        return false;
    }
}
