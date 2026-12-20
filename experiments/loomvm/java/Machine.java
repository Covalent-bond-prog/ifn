import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

final class Machine {
    private static final int READY = 1, SYSCALL = 2, FAULTED = 3;
    private static final int SVC = 1, YIELD = 2, QUANTUM = 3, IRQ = 4, FAULT = 5, UNAVAILABLE = 6;
    private static final int TIMER = 1, COMPLETION = 2, HARDWARE = 4, TASK = 8;
    private static final int OK = 0, BAD_CALL = 1, INVALID = 2, STALE = 3, AGAIN = 4, TOO_SMALL = 5, NO_DEVICE = 7;
    private static final int RAM = 2048, IO = 1;
    private static final byte[] BOARD = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(RAM).putInt(IO).putInt(2).putInt(0).array();

    final Cpu kernel;
    Cpu user;
    int state = READY, quantum, spent, irq, fault;
    boolean sleep;
    private long now, alarm = -1, nextTicket = 1, lastPaid;
    private final LinkedHashMap<Long, Request> queue = new LinkedHashMap<>();
    final ArrayDeque<byte[]> log = new ArrayDeque<>();

    Machine(byte[] k, byte[] u) {
        kernel = new Cpu(k, true);
        user = new Cpu(u, false);
    }

    int pending() {
        return queue.size();
    }

    void tick(int grant, int edges, int deviceGrant) {
        tick(grant, edges, deviceGrant, 0);
    }

    void tick(int grant, int edges, int deviceGrant, int revoke) {
        if (revoke == 1 && user != null) {
            if (quantum > 0) leaveUser(UNAVAILABLE, 1);
            dropUser();
            irq |= TASK;
        }
        irq |= edges & (TIMER | HARDWARE | TASK);
        if (now == alarm) {
            irq |= TIMER;
            alarm = -1;
        }
        payDevices(deviceGrant);
        if (irq != 0) {
            sleep = false;
            if (quantum > 0) leaveUser(IRQ, irq);
        }
        spent = 0;
        while (!sleep && spent < grant) {
            int available = grant - spent;
            if (quantum > 0) {
                int event = user.run(Math.min(available, quantum));
                quantum -= user.spent;
                spent += user.spent;
                switch (event) {
                    case Cpu.SVC -> {
                        state = SYSCALL;
                        leaveUser(SVC, user.detail);
                    }
                    case Cpu.YIELD -> leaveUser(YIELD, 0);
                    case Cpu.BUDGET -> {
                        if (quantum == 0) leaveUser(QUANTUM, 0);
                    }
                    default -> {
                        state = FAULTED;
                        leaveUser(FAULT, event);
                    }
                }
            } else {
                int event = kernel.run(available);
                spent += kernel.spent;
                switch (event) {
                    case Cpu.RUN -> enterUser();
                    case Cpu.WAIT -> sleep = irq == 0;
                    case Cpu.HOST -> kernel.r[1] = host(kernel.detail);
                    case Cpu.BUDGET -> {}
                    default -> {
                        fault = event;
                        return;
                    }
                }
            }
        }
        now++;
    }

    private void enterUser() {
        long[] r = kernel.r;
        if (r[1] != 1 || user == null || state == FAULTED) leaveUser(UNAVAILABLE, 1);
        else if (r[2] < 1 || r[2] > 256) leaveUser(UNAVAILABLE, 2);
        else {
            if (state == SYSCALL) user.r[1] = r[3];
            state = READY;
            quantum = (int) r[2];
            if (irq != 0) leaveUser(IRQ, irq);
        }
    }

    private void leaveUser(int reason, int detail) {
        long[] r = kernel.r;
        r[3] = reason == UNAVAILABLE ? r[1] : 1;
        r[4] = reason == UNAVAILABLE ? 0 : user.pc;
        r[1] = reason;
        r[2] = detail;
        if (reason == SVC) System.arraycopy(user.r, 1, r, 5, 4);
        else Arrays.fill(r, 5, 9, 0);
        quantum = 0;
    }

    private void dropUser() {
        Arrays.fill(user.r, 0);
        Arrays.fill(user.ram, (byte) 0);
        user = null;
        state = 0;
    }

    private int host(int call) {
        long[] r = kernel.r;
        switch (call) {
            case 0 -> {
                r[2] = RAM;
                r[3] = IO;
                r[4] = now;
                r[5] = irq;
            }
            case 1 -> {
                r[2] = r[1] == 0 && user != null ? 1 : 0;
                r[3] = r[2] == 1 ? state : 0;
            }
            case 2 -> {
                if (r[1] < 0 || r[1] > Integer.MAX_VALUE) return INVALID;
                alarm = r[1] == 0 ? -1 : now + r[1];
            }
            case 3 -> {
                r[2] = irq;
                irq &= COMPLETION;
            }
            case 4 -> {
                if (r[1] != 1 || user == null) return STALE;
                dropUser();
            }
            case 5 -> { return submit(r); }
            case 6 -> { return collect(r); }
            default -> { return BAD_CALL; }
        }
        return OK;
    }

    private static final class Request {
        final byte[] text;
        int due = 4;

        Request(byte[] text) {
            this.text = text;
        }
    }

    private static boolean buffer(long address, long length) {
        return length == 0 ? address == 0
                : length > 0 && length <= 256 && address >= 384 && address <= 640 - length;
    }

    private int submit(long[] r) {
        if ((r[1] != 1 && r[1] != 2) || r[2] != 1) return NO_DEVICE;
        if (!buffer(r[3], r[4]) || (r[1] == 1) != (r[4] != 0)) return INVALID;
        byte[] text = null;
        if (r[1] == 1) {
            int from = (int) r[3] - kernel.base;
            text = Arrays.copyOfRange(kernel.ram, from, from + (int) r[4]);
            try {
                StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(text));
            } catch (CharacterCodingException e) {
                return INVALID;
            }
        }
        if (queue.size() == 8 || nextTicket == 0) return AGAIN;
        queue.put(nextTicket, new Request(text));
        r[2] = nextTicket++;
        return OK;
    }

    private void payDevices(int grant) {
        while (grant-- > 0) {
            var ticket = nextPayee();
            if (ticket == null) return;
            lastPaid = ticket.getKey();
            Request request = ticket.getValue();
            if (--request.due == 0) {
                if (request.text != null) {
                    if (log.size() == 32) log.removeFirst();
                    log.addLast(request.text);
                }
                irq |= COMPLETION;
            }
        }
    }

    private Map.Entry<Long, Request> nextPayee() {
        Map.Entry<Long, Request> first = null;
        for (var ticket : queue.entrySet()) {
            if (ticket.getValue().due == 0) continue;
            if (first == null) first = ticket;
            if (Long.compareUnsigned(ticket.getKey(), lastPaid) > 0) return ticket;
        }
        return first;
    }

    private int collect(long[] r) {
        Request request = queue.get(r[1]);
        if (request == null) return STALE;
        if (request.due != 0) return AGAIN;
        if (!buffer(r[2], r[3])) return INVALID;
        int size = request.text == null ? BOARD.length : 0;
        if (size > r[3]) {
            r[2] = size;
            return TOO_SMALL;
        }
        if (size != 0) System.arraycopy(BOARD, 0, kernel.ram, (int) r[2] - kernel.base, size);
        queue.remove(r[1]);
        r[2] = size;
        r[3] = OK;
        irq &= ~COMPLETION;
        for (Request other : queue.values()) if (other.due == 0) irq |= COMPLETION;
        return OK;
    }
}
