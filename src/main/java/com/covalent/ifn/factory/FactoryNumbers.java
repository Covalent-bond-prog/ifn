package com.covalent.ifn.factory;

import com.covalent.ifn.net.DeviceAddress;

public final class FactoryNumbers {

    public static final int SUBNET = 0xC0A8_0000;
    public static final int PREFIX = 24;

    public static final int ADDRESS_CONTROLLER = SUBNET | 1;
    public static final int ADDRESS_DRIVE = SUBNET | 2;
    public static final int ADDRESS_MEMORY_SLOT = SUBNET | 3;
    public static final int ADDRESS_DHCP = SUBNET | 4;
    public static final int ADDRESS_ENERGY_IN = SUBNET | 5;
    public static final int ADDRESS_ENERGY_OUT = SUBNET | 6;

    public static final int POOL_START = SUBNET | 7;
    public static final int POOL_END = SUBNET | 254;

    public static final int MEMORY_KERNEL_BYTES = 384;
    public static final int MEMORY_SERVICES_BYTES = 256;
    public static final int MEMORY_BASE_USED = MEMORY_KERNEL_BYTES + MEMORY_SERVICES_BYTES;
    public static final int ONBOARD_BYTES = 1024;
    public static final int BOOT_BYTES = 2048;
    public static final int ONBOARD_CU = 2;
    public static final String BOARD_CPU = "Loom L100";

    public static String subnetText() {
        return DeviceAddress.text(SUBNET) + "/" + PREFIX;
    }

    public static String controllerAddressText() {
        return DeviceAddress.text(ADDRESS_CONTROLLER);
    }

    public static String driveAddressText() {
        return DeviceAddress.text(ADDRESS_DRIVE);
    }

    public static String memorySlotAddressText() {
        return DeviceAddress.text(ADDRESS_MEMORY_SLOT);
    }

    public static String dhcpAddressText() {
        return DeviceAddress.text(ADDRESS_DHCP);
    }

    public static String defaultPoolText() {
        return DeviceAddress.text(POOL_START) + " – " + DeviceAddress.text(POOL_END);
    }

    private FactoryNumbers() {
    }
}
