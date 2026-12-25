package com.covalent.ifn.builder;

import com.covalent.ifn.loom.LoomLogin;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.loom.LoomPing;
import com.covalent.ifn.loom.MpmRegistry;
import com.covalent.ifn.net.DeviceAddress;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import com.covalent.ifn.registry.IfnBlocks;

public record BuilderCommand(UUID factory, WorkshopBuilder unit, int address, boolean enabled) {
    public static final String HELP = "io/auto -u root -p [password] <ip> true|false";

    @FunctionalInterface public interface Prompt { void request(BuilderCommand command); }

    public static boolean sensitive(String line) {
        String verb=line.stripLeading().replace("\uFEFF","").split("\\s+",2)[0].toLowerCase(Locale.ROOT);
        if (verb.equals("ifn") || verb.equals("industrial") || verb.equals("col")) return true;
        return line.replace("\uFEFF","").stripLeading().regionMatches(true,0,"io/auto",0,7);
    }

    public static String begin(LoomMachine host, ServerPlayer player, boolean writable, String arg, Prompt prompt)
            throws IOException {
        if (arg.isBlank() || arg.equals("help") || arg.equals("--help")) return HELP;
        if (!writable) throw new IOException("E_PERM");
        var words = MpmRegistry.arguments(arg);
        int n = words.size();
        if (n<4 || n>6 || !words.getFirst().equals("-u") || (n>=5 && !words.get(2).equals("-p")))
            throw new IOException(HELP);
        var user = words.get(1);
        if (!user.equals("root") && !(user.equals(player.getGameProfile().getName()) && host.canWrite(player.getUUID())))
            throw new IOException("E_LOGIN");
        int address = LoomPing.ipv4(words.get(n-2));
        boolean enabled = switch (words.getLast().toLowerCase(Locale.ROOT)) {
            case "true", "ture", "t" -> true;
            case "false", "f" -> false;
            default -> throw new IOException(HELP);
        };
        var request = new BuilderCommand(host.panel().machine(), resolve(host,address), address, enabled);
        if (n==6 && !words.get(3).isEmpty()) return request.apply(host,player,writable,words.get(3));
        prompt.request(request);
        return null;
    }

    public static String materials(LoomMachine host, String address) throws IOException {
        if (address.isBlank() || address.equals("help")) return "io/materials <ip>";
        var unit = resolve(host, LoomPing.ipv4(address));
        var bill = WorkshopPlan.materials(unit.blueprint());
        var types = new java.util.LinkedHashSet<>(bill.keySet());
        for (var name : WorkshopPlan.names()) types.addAll(WorkshopPlan.materials(name).keySet());
        types.add(IfnBlocks.FACTORY_FLOOR.get().asItem());
        var lines = new StringBuilder(unit.blueprint()).append(unit.automatic() ? " · ME" : " · α")
                .append(" · ").append(unit.status()).append("\nα / blueprint  ·  item");
        for (var item : types) {
            int stored = unit.stock(item), required = bill.getOrDefault(item, 0);
            if (required > 0 || stored > 0) lines.append("\n").append(stored).append(" / ").append(required)
                    .append("  ").append(BuiltInRegistries.ITEM.getKey(item));
        }
        return lines.toString();
    }

    private static WorkshopBuilder resolve(LoomMachine host, int ip) throws IOException {
        var world = host.panel().getLevel();
        var bus = host.panel().bus();
        WorkshopBuilder found = null;
        for (var member : bus.members()) {
            if (member.address() != ip) continue;
            if (!bus.locallyAddressable(member) || found != null) throw new IOException("E_IP_CONFLICT");
            if (!world.isLoaded(member.pos()) || !(world.getBlockEntity(member.pos()) instanceof WorkshopBuilder unit))
                throw new IOException("E_NO_BUILDER");
            if (!unit.online(host)) throw new IOException("E_BUILDER_OFFLINE");
            found = unit;
        }
        if (found == null) throw new IOException("E_NO_BUILDER");
        return found;
    }

    public String apply(LoomMachine host, ServerPlayer player, boolean writable, String secret) throws IOException {
        if (!writable || !factory.equals(host.panel().machine()) || unit.isRemoved() || resolve(host,address)!=unit)
            throw new IOException("E_FACTORY_CHANGED");
        LoomLogin.verifyPassword(host, player, secret);
        unit.setAutomatic(enabled);
        return "io/auto " + DeviceAddress.text(address) + " " + unit.automatic();
    }
}
