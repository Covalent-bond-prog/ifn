package com.covalent.ifn.display;

import com.covalent.ifn.block.FactoryCableBlockEntity;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.loom.MpmRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class DisplayAdapter {
    @FunctionalInterface public interface Reader { String read(String file) throws IOException; }
    private static final String HELP = "display list | info | select <id> 1|2 | write <id> <text> | load <id> <file> | clear <id>";
    private byte[] vram = new byte[0];
    private UUID owner;

    public int used() { return vram.length; }

    private static boolean linked(LoomMachine host, DisplayHub hub) {
        var world = host.panel().getLevel();
        var port = hub.getBlockPos().relative(hub.facing().getOpposite());
        return world.isLoaded(port) && world.getBlockEntity(port) instanceof FactoryCableBlockEntity cable
                && host.panel().getBlockPos().equals(cable.controllerPos())
                && hub.getMainNode().getGrid() != null && hub.getMainNode().getGrid() == cable.getMainNode().getGrid()
                && host.panel().bus().stateOf(hub.getBlockPos()) == FactoryBus.DeviceState.ONLINE;
    }

    public String command(LoomMachine host, String args, boolean writable, Reader reader) throws IOException {
        if (host.router().display() != this || host.panel().machine() == null) throw new IOException("E_FACTORY_OFFLINE");
        if (!host.panel().machine().equals(owner)) {
            owner = host.panel().machine();
            vram = new byte[0];
        }
        var words = MpmRegistry.arguments(args);
        var op = words.isEmpty() ? "list" : words.getFirst();
        if (op.equals("help")) return HELP;
        String info = "IFN Integrated Display · VRAM " + used() + "/" + DisplayFrame.VRAM + " B · HDMI 1/2";
        if (op.equals("info")) return info;
        var level = host.panel().getLevel();
        var hubs = new ArrayList<DisplayHub>();
        for (var m : host.panel().bus().members()) {
            if (level.isLoaded(m.pos()) && level.getBlockEntity(m.pos()) instanceof DisplayHub hub) hubs.add(hub);
        }
        hubs.sort(Comparator.comparing(DisplayHub::getBlockPos));
        if (op.equals("list")) {
            var out = new StringBuilder(info);
            int id = 0;
            for (var h : hubs) out.append("\n").append(++id).append(" @ ").append(h.getBlockPos().toShortString())
                    .append("  ").append(h.width()).append("x").append(h.height()).append(" HDMI ").append(h.input())
                    .append("  CH ").append(h.granted()).append("/").append(h.factoryChannels())
                    .append(h.online() && linked(host,h) ? " online" : " offline");
            return out.append("\n").append(HELP).toString();
        }
        if (!writable) throw new IOException("E_PERM");
        if (words.size() < 2 || !words.get(1).matches("[1-9][0-9]{0,5}")) throw new IOException(HELP);
        int id = Integer.parseInt(words.get(1));
        if (id > hubs.size()) throw new IOException("E_DISPLAY_ID");
        var hub = hubs.get(id-1);
        if (!hub.online() || !linked(host,hub)) throw new IOException("E_DISPLAY_OFFLINE");
        switch (op) {
            case "select" -> {
                if (words.size()!=3 || !words.get(2).matches("[12]") || !hub.select(Integer.parseInt(words.get(2))))
                    throw new IOException(HELP);
            }
            case "write", "load", "clear" -> {
                String text;
                if (op.equals("clear") && words.size()==2) text="";
                else if (op.equals("load") && words.size()==3) text=reader.read(words.get(2));
                else if (op.equals("write") && words.size()>=3) text=String.join(" ",words.subList(2,words.size()));
                else throw new IOException(HELP);
                var next = text.getBytes(StandardCharsets.UTF_8);
                if (next.length > DisplayFrame.VRAM) throw new IOException("E_VRAM_FULL 36864 B");
                vram = next;
                hub.show(DisplayFrame.text(new String(vram,StandardCharsets.UTF_8)));
            }
            default -> throw new IOException(HELP);
        }
        return "HDMI " + hub.input() + " · VRAM " + used() + "/" + DisplayFrame.VRAM + " B";
    }
}
