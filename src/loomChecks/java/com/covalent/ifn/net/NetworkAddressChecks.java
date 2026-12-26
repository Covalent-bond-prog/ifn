package com.covalent.ifn.net;

import java.util.List;

public final class NetworkAddressChecks {
    public static void run() throws java.io.IOException {
        try (var stream=NetworkAddressChecks.class.getResourceAsStream("/assets/ifn/screens/dns.json");
             var reader=new java.io.InputStreamReader(java.util.Objects.requireNonNull(stream),java.nio.charset.StandardCharsets.UTF_8)) {
            var style=appeng.client.gui.style.ScreenStyle.GSON.fromJson(reader,appeng.client.gui.style.ScreenStyle.class);
            style.validate();
            for (var widget:List.of("verticalToolbar","add","save","previous","next","reload")) expect(style.getWidget(widget)!=null);
        }
        checkConflictingClaims();
        checkDhcpPolicy();
        checkSubnetPools();
        var main=Ipv4Subnet.parse("10.0.0.0/16",16);
        expect(main.assignable(ip("10.0.1.0")) && main.assignable(ip("10.0.1.255")));
        expect(!main.assignable(ip("10.0.0.0")) && !main.assignable(ip("10.0.255.255")) && !main.assignable(ip("10.0.0.1")));
        var small=Ipv4Subnet.parse("203.0.113.16/255.255.255.240",16);
        expect(small.equals(Ipv4Subnet.parse("203.0.113.16/28",16)));
        expect(small.broadcast()==ip("203.0.113.31"));
        expect(small.assignable(ip("203.0.113.18")) && !small.assignable(ip("203.0.113.32")));
        var leases=new LeaseTable();
        for(int i=18;i<=30;i++) {
            int free=leases.nextFree(small.base(),small.prefix());
            expect(free==ip("203.0.113."+i));leases.lease(i,free,0);
        }
        expect(leases.nextFree(small.base(),small.prefix())==0);
        reject(()->Ipv4Subnet.parse("203.0.113.18/28",16));
        reject(()->Ipv4Subnet.parse("10.0.0.0/255.0.255.0",16));
        var parent=DnsZone.parse("zone Factory.Test\nA @ 10.0.0.1\nA press 10.0.1.255\nA press.west 10.0.1.8");
        var child=DnsZone.parse("zone west.factory.test\nA press 10.0.1.9");
        var empty=DnsZone.parse("zone west.factory.test");
        expect(empty.equals(DnsZone.parse(empty.serialize())) && empty.addresses().isEmpty());
        reject(()->DnsZone.lookup(List.of(parent,empty),"press.west.factory.test"));
        expect(parent.equals(DnsZone.parse(parent.serialize())));
        expect(DnsZone.recordName("PRESS.Factory.Test.",parent.domain()).equals("press.factory.test"));
        expect(DnsZone.lookup(List.of(parent),"PRESS.Factory.Test.")==ip("10.0.1.255"));
        expect(DnsZone.lookup(List.of(parent),"factory.test")==ip("10.0.0.1"));
        expect(DnsZone.lookup(List.of(child,parent),"press.west.factory.test")==ip("10.0.1.9"));
        reject(()->DnsZone.lookup(List.of(parent,parent),"press.factory.test"));
        reject(()->DnsZone.lookup(List.of(parent),"missing.factory.test"));
        reject(()->DnsZone.parse("zone factory.test\nA press 10.0.0.3\nA PRESS 10.0.0.4"));
        reject(()->DnsZone.parse("zone factory.test\nA other.test. 10.0.0.3"));
        reject(()->DnsZone.parse("zone factory.test\nA press 300.0.0.1"));
        for (var name : List.of("abc.localhost", "-factory.test", "factory..test"))
            reject(()->DnsZone.parse("zone " + name));
        var point=Ipv4Subnet.parse("192.168.1.252/30",16);
        expect(point.assignable(ip("192.168.1.254")) && !point.assignable(ip("192.168.1.253")));
        expect(!main.overlaps(small) && small.overlaps(Ipv4Subnet.parse("203.0.113.0/24",16)));
        var stored = new net.minecraft.nbt.CompoundTag();
        leases.save(stored);
        var restored = new LeaseTable();
        restored.load(stored);
        expect(restored.nextFree(small.base(),small.prefix())==0 && restored.snapshot().equals(leases.snapshot()));
    }
    private static void checkConflictingClaims() {
        int a = ip("10.0.0.8");
        int b = ip("10.0.0.9");
        var leases = new LeaseTable();
        expect(leases.lease(1, a, 3) && leases.lease(1, a, 3));
        expect(!leases.occupiedByOther(1, a) && leases.occupiedByOther(2, a));
        expect(leases.lease(2, a, 3) && leases.lease(3, a, 3));
        expect(leases.isConflicted(a) && leases.occupiedByOther(1, a));
        expect(!leases.lease(4, b, 3) && !leases.isConflicted(b));
        var saved = new net.minecraft.nbt.CompoundTag();
        leases.save(saved);
        var restored = new LeaseTable();
        restored.load(saved);
        expect(restored.isConflicted(a) && restored.lease(2, b, 3));
        expect(restored.isConflicted(a) && !restored.isConflicted(b));
        restored.retain(java.util.Set.of(1L, 2L));
        expect(!restored.isConflicted(a) && restored.ipOf(1) == a);
        restored.release(1);
        expect(!restored.occupiedByOther(3, a) && restored.size() == 1);
    }

    private static void checkSubnetPools() {
        for (int bits = 1; bits <= 30; bits++) {
            int expected = (int) (0xffff_ffffL - ((1L << (32 - bits)) - 1));
            expect(Ipv4Subnet.mask(bits) == expected);
            int base = ip("128.16.42.253") & expected;
            var subnet = Ipv4Subnet.parse(DeviceAddress.text(base) + "/" + DeviceAddress.text(expected), 16);
            expect(subnet.prefix() == bits);
            var pool = DhcpPool.suggested(subnet);
            expect(pool.size() > 0 && subnet.assignable(pool.start()) && subnet.assignable(pool.end()));
        }
        expect(DhcpPool.suggested(Ipv4Subnet.parse("10.0.0.0/16", 16))
                .equals(new DhcpPool(ip("10.0.0.100"), ip("10.0.0.254"))));
        expect(DhcpPool.suggested(Ipv4Subnet.parse("203.0.113.16/28", 16))
                .equals(new DhcpPool(ip("203.0.113.18"), ip("203.0.113.30"))));
        expect(DhcpPool.suggested(Ipv4Subnet.parse("192.168.1.252/30", 16))
                .equals(new DhcpPool(ip("192.168.1.254"), ip("192.168.1.254"))));
    }

    private static void checkDhcpPolicy() {
        int a = ip("10.0.0.100");
        var pool = new DhcpPool(a, a + 5);
        long mac = DeviceAddress.parseMac("02:00:00:00:00:fe");
        var config = new DhcpConfig(List.of(pool), List.of(new DhcpReservation(a + 7, mac)), List.of(a));
        expect(!DhcpConfig.EMPTY.blocksManual(a, mac));
        expect(!config.blocksManual(a, 1) && config.blocksManual(a + 1, 1) && config.blocksManual(a + 5, 1));
        expect(!config.blocksManual(a + 6, 1) && config.blocksManual(a + 7, 1));
        expect(config.blocksManual(a, mac) && config.reservedByMac().get(mac) == a + 7);
        expect(DhcpConfig.addedExclusions(List.of(a), List.of(a, a + 1)).equals(java.util.Set.of(a + 1)));
        expect(DhcpConfig.addedExclusions(List.of(a), List.of(a)).isEmpty());
        expect(DeviceAddress.parseMac(DeviceAddress.macText(mac)) == mac);
        reject(() -> DeviceAddress.parseMac("02:0:00:00:00:01"));
        reject(() -> DeviceAddress.parseMac("02:00:00:00:00:"));
        reject(() -> DeviceAddress.parseMac("00:00:00:00:00:00"));
    }

    private static int ip(String ip) { return DeviceAddress.parse(ip); }
    private static void expect(boolean ok) { if(!ok) throw new AssertionError(); }
    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError("Expected invalid network configuration"); }
        catch(IllegalArgumentException expected) {}
    }
}
