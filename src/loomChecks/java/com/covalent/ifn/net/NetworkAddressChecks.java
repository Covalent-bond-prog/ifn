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
    private static int ip(String ip) { return DeviceAddress.parse(ip); }
    private static void expect(boolean ok) { if(!ok) throw new AssertionError(); }
    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError("Expected invalid network configuration"); }
        catch(IllegalArgumentException expected) {}
    }
}
