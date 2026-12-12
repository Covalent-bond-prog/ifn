package com.covalent.ifn.net;

import java.util.*;
import java.util.regex.Pattern;

public record DnsZone(String domain, Map<String,Integer> addresses) {
    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");
    public DnsZone { addresses = Map.copyOf(addresses); }

    public static String name(String raw) {
        String name = raw.toLowerCase(Locale.ROOT);
        if (name.endsWith(".")) name = name.substring(0,name.length()-1);
        if (name.isEmpty() || name.length()>253 || name.matches("[0-9.]+"))
            throw new IllegalArgumentException("E_DNS_NAME: " + raw);
        for (String label : name.split("\\.",-1))
            if (!LABEL.matcher(label).matches()) throw new IllegalArgumentException("E_DNS_NAME: " + raw);
        if (name.equals("localhost") || name.endsWith(".localhost")) throw new IllegalArgumentException("E_DNS_LOCALHOST");
        return name;
    }

    public String serialize() {
        var text = new StringBuilder("zone ").append(domain);
        for (var record:new TreeMap<>(addresses).entrySet()) {
            String host = record.getKey();
            String relative = host.equals(domain) ? "@" : host.substring(0,host.length()-domain.length()-1);
            text.append("\nA ").append(relative).append(' ').append(DeviceAddress.text(record.getValue()));
        }
        return text.toString();
    }

    public boolean covers(String host) { return host.equals(domain) || host.endsWith("." + domain); }

    public static String recordName(String label, String zone) {
        if (label.equals("@")) return zone;
        String host = name(label.endsWith(".") ? label : label + "." + zone);
        if (!host.equals(zone) && !host.endsWith("." + zone)) throw new IllegalArgumentException("E_DNS_ZONE: " + host);
        return host;
    }

    public static DnsZone parse(String text) {
        String zone = null;
        Map<String,Integer> records = new TreeMap<>();
        for (String line : text.lines().toList()) {
            String clean = line.strip();
            if (clean.isEmpty()) continue;
            String[] words = clean.split("\\s+");
            if (zone == null) {
                if (words.length!=2 || !words[0].equalsIgnoreCase("zone")) throw new IllegalArgumentException("zone factory.test");
                zone = name(words[1]);
            } else {
                if (words.length!=3 || !words[0].equalsIgnoreCase("A")) throw new IllegalArgumentException("A press 192.168.0.20");
                String host = recordName(words[1], zone);
                int ip = DeviceAddress.parse(words[2]);
                if ((ip>>>24)==0 || (ip>>>24)==127 || (ip>>>28)>=14) throw new IllegalArgumentException("E_DNS_ADDRESS");
                if (records.putIfAbsent(host,ip)!=null) throw new IllegalArgumentException("E_DNS_DUPLICATE: "+host);
            }
        }
        if (zone==null) throw new IllegalArgumentException("zone factory.test");
        return new DnsZone(zone,records);
    }

    public static int lookup(Collection<DnsZone> zones,String raw) {
        String host=name(raw);
        DnsZone best=null;
        boolean conflict=false;
        for (var zone:zones) {
            if (!zone.covers(host)) continue;
            if (best==null || zone.domain.length()>best.domain.length()) {
                best=zone;
                conflict=false;
            } else if (best.domain.equals(zone.domain)) conflict=true;
        }
        if (conflict) throw new IllegalArgumentException("E_DNS_ZONE_CONFLICT: "+best.domain);
        if (best==null || !best.addresses.containsKey(host)) throw new IllegalArgumentException("E_DNS_NOT_FOUND: "+host);
        return best.addresses.get(host);
    }
}
