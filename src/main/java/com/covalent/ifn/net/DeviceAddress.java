package com.covalent.ifn.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.concurrent.ThreadLocalRandom;

public record DeviceAddress(int address, int prefix, int gateway, long mac) {
    public static final DeviceAddress NONE = new DeviceAddress(0, 0, 0, 0L);
    public static final int DEFAULT_PREFIX = 16;

    public static final Codec<DeviceAddress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("address").forGetter(DeviceAddress::address),
            Codec.INT.fieldOf("prefix").forGetter(DeviceAddress::prefix),
            Codec.INT.fieldOf("gateway").forGetter(DeviceAddress::gateway),
            Codec.LONG.fieldOf("mac").forGetter(DeviceAddress::mac)
    ).apply(instance, DeviceAddress::new));

    public boolean present() {
        return mac != 0L;
    }

    public String ipText() {
        return text(address);
    }

    public static String text(int ip) {
        return ((ip >>> 24) & 0xFF) + "." + ((ip >>> 16) & 0xFF) + "." + ((ip >>> 8) & 0xFF) + "." + (ip & 0xFF);
    }

    public String macText() {
        return macText(mac);
    }

    public static String macText(long mac) {
        StringBuilder sb = new StringBuilder();
        for (int i = 5; i >= 0; i--) {
            if (!sb.isEmpty()) {
                sb.append(':');
            }
            sb.append(String.format("%02X", (mac >>> (i * 8)) & 0xFF));
        }
        return sb.toString();
    }

    public static int parse(String text) {
        String[] parts = text.trim().split("\\.", -1);
        if (parts.length != 4) {
            throw new IllegalArgumentException("validation.ifn.enter_four_decimal_octets_e_g_10_0_0_5");
        }
        int value = 0;
        for (String part : parts) {
            if (part.isEmpty() || part.length()>3 || !part.chars().allMatch(c -> c>='0' && c<='9')) throw new IllegalArgumentException("validation.ifn.ip_octet");
            int octet = Integer.parseInt(part);
            if (octet > 255) throw new IllegalArgumentException("validation.ifn.ip_octet");
            value = (value << 8) | octet;
        }
        return value;
    }

    public static long parseMac(String text) {
        if (text == null) {
            throw new IllegalArgumentException("validation.ifn.enter_a_mac_address");
        }
        String normalized = text.trim().replace('-', ':').replace('.', ':');
        String[] parts = normalized.split(":", -1);
        if (parts.length != 6) {
            throw new IllegalArgumentException("validation.ifn.enter_six_pairs_e_g_02_00_00_00_00_01");
        }
        long mac = 0L;
        for (String part : parts) {
            if (!part.matches("[0-9A-Fa-f]{2}")) throw new IllegalArgumentException("validation.ifn.mac_pair_length");
            int octet = Integer.parseInt(part, 16);
            mac = (mac << 8) | octet;
        }
        if (mac == 0L) {
            throw new IllegalArgumentException("validation.ifn.the_mac_address_cannot_be_all_zeros");
        }
        return mac;
    }

    public static long randomMac() {
        long random = ThreadLocalRandom.current().nextLong() & 0xFFFF_FFFF_FFFFL;
        return 0x0200_0000_0000L | (random & 0x00FF_FFFF_FFFFL);
    }

    public static boolean sameSubnet(int a, int b, int prefix) {
        if (prefix <= 0) {
            return true;
        }
        if (prefix >= 32) {
            return a == b;
        }
        int mask = 0xFFFF_FFFF << (32 - prefix);
        return (a & mask) == (b & mask);
    }
}
