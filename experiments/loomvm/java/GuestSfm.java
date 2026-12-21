import java.util.ArrayList;
import java.util.List;

final class GuestSfm extends GuestInterpreter {
    interface Inventory {
        int label(String name);
        default int port(String name, String side, int slot) {
            return label(name + "/" + side + (slot < 0 ? "" : "/" + slot));
        }
        int item(String id);
        int count(int label, int item);
        int transfer(Port from, Port to, int limit, long now);
    }
    static final class Stock implements Inventory {
        public int label(String name) { return name.length() == 1 ? "abc".indexOf(name) : -1; }
        public int port(String name, String side, int slot) { return slot > 0 ? -1 : label(name); }
        public int item(String id) {
            return switch (id) {
                case "minecraft:iron_ingot", "iron_ingot" -> 0;
                case "minecraft:coal", "coal" -> 1;
                default -> -1;
            };
        }
        private final int[][] items = {{64, 16}, {0, 0}, {0, 0}};
        private final int bandwidth;
        private long tick = -1;
        private int available;

        Stock(int bandwidth) { this.bandwidth = bandwidth; }
        String report() {
            var text = new StringBuilder("label iron_ingot coal");
            for (int i = 0; i < items.length; i++)
                text.append('\n').append((char) ('a' + i)).append(' ').append(items[i][0]).append(' ').append(items[i][1]);
            return text.toString();
        }
        public int count(int label, int item) {
            return item < 0 ? items[label][0] + items[label][1] : items[label][item];
        }
        public int transfer(Port from, Port to, int limit, long now) {
            if (from.label == to.label) return 0;
            if (tick != now) { tick = now; available = bandwidth; }
            int moved = 0;
            for (int item = 0; item < 2; item++) {
                if (from.item >= 0 && from.item != item || to.item >= 0 && to.item != item) continue;
                int supply = Math.min(items[from.label][item], count(from.label, from.item) - from.retain);
                int room = Math.min(64 - items[to.label][item], to.retain - count(to.label, to.item));
                int accepted = Math.min(Math.min(supply, room), Math.min(available, limit - moved));
                if (accepted <= 0) continue;
                items[from.label][item] -= accepted;
                items[to.label][item] += accepted;
                available -= accepted;
                moved += accepted;
            }
            return moved;
        }
    }

    record Port(int label, int item, int limit, int retain) {}
    private enum Op { INPUT, OUTPUT, FORGET, TEST, JUMP, END }
    private record Instruction(Op op, Port port, String comparison, int target) {}
    private record Trigger(int entry, int period) {}
    private final List<Instruction> code = new ArrayList<>();
    private final List<Trigger> triggers = new ArrayList<>();
    private final long[] deadlines = new long[8];
    private final Port[] sources = new Port[8];
    private final int[] remaining = new int[8];
    private final Inventory stock;
    private int sourceCount, cursor, received, paid, active = -1;

    GuestSfm(String source, Inventory stock, long now) {
        this.stock = stock;
        new Parser(source).parse();
        for (int i = 0; i < triggers.size(); i++) deadlines[i] = now + triggers.get(i).period;
    }

    private final class Parser {
        private final GuestSyntax in;
        private int inputs;
        Parser(String source) { in = new GuestSyntax(source, GuestSyntax.Language.SFM); }
        void parse() {
            if (in.take("name")) in.string();
            do {
                if (triggers.size() == deadlines.length) throw in.bad("trigger limit");
                in.need("every");
                int period = in.number() ? quantity() : 1;
                if (in.take("second") || in.take("seconds")) period *= 20;
                else if (!in.take("tick")) in.need("ticks");
                if (period == 0) throw in.bad("zero interval");
                in.need("do");
                triggers.add(new Trigger(code.size(), period));
                inputs = 0;
                block();
                in.need("end");
                add(Op.END, null, null, 0);
            } while (!in.ended());
        }
        private int quantity() {
            if (!in.number() || in.text().length() > 6) throw in.bad("quantity range");
            return Integer.parseInt(in.pop());
        }
        private int label(boolean input) {
            String name = in.quoted() ? in.string() : in.identifier();
            String side = switch (in.key()) {
                case "top", "up" -> "up";
                case "bottom", "down" -> "down";
                case "north", "south", "east", "west" -> in.key();
                default -> null;
            };
            if (side != null) { in.pop(); in.need("side"); }
            int slot = in.take("slots") || in.take("slot") ? quantity() : -1;
            if (slot > 65535) throw in.bad("slot range");
            int index;
            if (side != null || slot >= 0) {
                if (name.contains("/") || name.equalsIgnoreCase("me")) throw in.bad("invalid port");
                index = stock.port(name, side != null ? side : input ? "down" : "up", slot);
            } else index = stock.label(name);
            if (index < 0) throw in.bad("unknown label");
            return index;
        }
        private int item() {
            String id = in.quoted() ? in.string() : in.identifier();
            if (in.take(":")) id += ":" + in.identifier();
            int index = stock.item(id);
            if (index < 0) throw in.bad("unknown item");
            return index;
        }
        private void ports(boolean input) {
            int limit = in.number() ? quantity() : Integer.MAX_VALUE;
            int retain = in.take("retain") ? quantity() : input ? 0 : Integer.MAX_VALUE;
            String separator = input ? "from" : "to";
            int item = in.key().equals(separator) ? -1 : item();
            in.need(separator);
            boolean each = in.take("each");
            do {
                if (input && ++inputs > sources.length) throw in.bad("input limit");
                var endpoint = new Port(label(input), item, limit, retain);
                add(input ? Op.INPUT : Op.OUTPUT, endpoint, null, 0);
            } while (each && in.take(","));
        }
        private int add(Op op, Port port, String comparison, int target) {
            if (code.size() >= 256) throw in.bad("statement limit");
            code.add(new Instruction(op, port, comparison, target));
            return code.size() - 1;
        }
        private void patch(int index) {
            var ins = code.get(index);
            code.set(index, new Instruction(ins.op, ins.port, ins.comparison, code.size()));
        }
        private void block() {
            in.enter();
            while (!in.key().equals("end") && !in.key().equals("else")) {
                if (in.take("input")) ports(true);
                else if (in.take("output")) ports(false);
                else if (in.take("forget")) add(Op.FORGET, null, null, 0);
                else if (in.take("if")) {
                    int label = label(true);
                    in.need("has");
                    String comparison = switch (in.key()) {
                        case "gt", ">", "ge", ">=", "lt", "<", "le", "<=", "eq", "=" -> in.key();
                        default -> throw in.bad("expected comparison");
                    };
                    in.pop();
                    int n = quantity();
                    int item = in.key().equals("then") ? -1 : item();
                    in.need("then");
                    int no = add(Op.TEST, new Port(label, item, n, 0), comparison, 0);
                    block();
                    if (in.take("else")) {
                        int done = add(Op.JUMP, null, null, 0);
                        patch(no);
                        block();
                        patch(done);
                    } else patch(no);
                    in.need("end");
                } else throw in.bad("expected statement or end");
            }
            in.leave();
        }
    }

    private boolean test(Instruction ins) {
        Port port = ins.port;
        int value = stock.count(port.label, port.item);
        return switch (ins.comparison) {
            case "gt", ">" -> value > port.limit;
            case "ge", ">=" -> value >= port.limit;
            case "lt", "<" -> value < port.limit;
            case "le", "<=" -> value <= port.limit;
            case "eq", "=" -> value == port.limit;
            default -> throw new AssertionError(ins.comparison);
        };
    }

    @Override int step(Cpu cpu, long now) {
        if (active < 0) {
            int next = 0;
            for (int i = 1; i < triggers.size(); i++) if (deadlines[i] < deadlines[next]) next = i;
            if (deadlines[next] > now) {
                wakeAt = deadlines[next];
                return TIMER;
            }
            active = next;
            cpu.pc = triggers.get(active).entry * 4;
        }
        Instruction ins = code.get(cpu.pc / 4);
        int next = cpu.pc + 4;
        switch (ins.op) {
            case INPUT -> {
                sources[sourceCount] = ins.port;
                remaining[sourceCount++] = ins.port.limit;
            }
            case OUTPUT -> {
                if (cursor < sourceCount) {
                    if (++paid < 4) return Cpu.BUDGET;
                    paid = 0;
                    int count = stock.transfer(sources[cursor], ins.port,
                            Math.min(remaining[cursor], ins.port.limit - received), now);
                    remaining[cursor++] -= count;
                    received += count;
                    if (cursor < sourceCount && received < ins.port.limit) return Cpu.BUDGET;
                }
                cursor = received = 0;
            }
            case FORGET -> sourceCount = 0;
            case TEST -> { if (!test(ins)) next = ins.target * 4; }
            case JUMP -> next = ins.target * 4;
            case END -> {
                sourceCount = 0;
                int period = triggers.get(active).period;
                deadlines[active] += ((now - deadlines[active]) / period + 1) * period;
                active = -1;
                next = 0;
            }
        }
        cpu.pc = next;
        return Cpu.BUDGET;
    }
}
