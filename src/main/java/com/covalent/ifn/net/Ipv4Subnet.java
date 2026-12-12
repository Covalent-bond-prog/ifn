package com.covalent.ifn.net;

public record Ipv4Subnet(int base, int prefix) {
    public Ipv4Subnet {
        if (prefix < 1 || prefix > 30) throw new IllegalArgumentException("LAN prefix: /1 .. /30");
        if ((base & mask(prefix)) != base) throw new IllegalArgumentException("Network address: " + DeviceAddress.text(base & mask(prefix)));
    }

    public static Ipv4Subnet parse(String text, int defaultPrefix) {
        String[] parts = text.strip().split("/", -1);
        if (parts.length > 2) throw new IllegalArgumentException("IPv4/prefix");
        int prefix = defaultPrefix;
        if (parts.length == 2) {
            if (parts[1].contains(".")) {
                int bits = DeviceAddress.parse(parts[1]);
                prefix = Integer.bitCount(bits);
                if (prefix == 0 || bits != mask(prefix)) throw new IllegalArgumentException("Non-contiguous subnet mask");
            } else prefix = Integer.parseInt(parts[1]);
        }
        return new Ipv4Subnet(DeviceAddress.parse(parts[0]), prefix);
    }

    public static int mask(int prefix) { return -1 << (32 - prefix); }
    public int broadcast() { return base | ~mask(prefix); }
    public boolean host(int ip) {
        return (ip & mask(prefix)) == base && ip != base && ip != broadcast()
                && (ip >>> 24) != 0 && (ip >>> 24) != 127 && (ip >>> 28) < 14;
    }
    public boolean assignable(int ip) { return host(ip) && ip != (base | 1); }
    public boolean overlaps(Ipv4Subnet other) {
        return DeviceAddress.sameSubnet(base, other.base, Math.min(prefix, other.prefix));
    }
}
