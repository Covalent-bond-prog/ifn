import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

final class Machine {
    private static final int READY = 1, SYSCALL = 2, FAULTED = 3, WAIT_INPUT = 4, WAIT_TIMER = 5, WAIT_FILE = 6;
    private static final int SVC = 1, YIELD = 2, QUANTUM = 3, IRQ = 4, FAULT = 5, UNAVAILABLE = 6;
    private static final int TIMER = 1, COMPLETION = 2, HARDWARE = 4, TASK = 8;
    private static final int OK = 0, BAD_CALL = 1, INVALID = 2, STALE = 3, AGAIN = 4, TOO_SMALL = 5, NO_DEVICE = 7;
    private static final int SYSTEM = 640, CONTEXT = 128;
    private static final int INPUT = 16;
    static final int LINE_BYTES = 120;
    static final int DEVELOPMENT_RAM = 1_049_600;
    private final GuestDisk disk;
    private final boolean development;
    private boolean languageServices = true;
    private final GuestSfm.Stock stock;
    private long nextWake = Long.MAX_VALUE;
    private byte[] line;
    private byte[] mpmOutput = new byte[0];

    private static final class Task {
        final long handle;
        final Cpu cpu;
        final GuestInterpreter interpreter;
        final LoomSource source;
        GuestDisk volume;
        String failure;
        boolean paused;
        int state = READY;
        long reply = -1;

        Task(long handle, Cpu cpu, GuestInterpreter interpreter, LoomSource source) {
            this.handle = handle;
            this.cpu = cpu;
            this.interpreter = interpreter;
            this.source = source;
        }

        int run(int fuel, long now) {
            if (source != null) return source.run(fuel);
            return interpreter == null ? cpu.run(fuel) : interpreter.run(cpu, fuel, now);
        }

        void clear() {
            Arrays.fill(cpu.r, 0);
            Arrays.fill(cpu.ram, (byte) 0);
            cpu.pc = cpu.spent = cpu.detail = 0;
        }
    }

    interface Observer {
        void output(long handle, String text);
        void exit(long handle, long result, String failure, int pc);
    }
    Observer observer;
    final Cpu kernel;
    private long userCu;
    int quantum, spent, irq, fault;
    boolean sleep, frameEnded;
    private int ram, io;
    private final int reserved;
    private final byte[] board;
    private int free;
    private boolean deviceTurn, stopped;
    private long now, alarm = -1, nextTicket = 1, lastPaid, nextHandle = 1;
    private final LinkedHashMap<Long, Task> tasks = new LinkedHashMap<>();
    private Task active;
    private final LinkedHashMap<Long, Request> queue = new LinkedHashMap<>();
    final ArrayDeque<byte[]> log = new ArrayDeque<>();

    Machine(byte[] kernelCode, int ram, int io, int reserved) {
        this(kernelCode, ram, io, reserved, 0);
    }

    Machine(byte[] kernelCode, int ram, int io, int reserved, int entry) {
        this(kernelCode, ram, io, reserved, entry, null);
    }

    Machine(byte[] kernelCode, int ram, int io, int reserved, int entry, GuestDisk disk) {
        this.disk = disk == null ? null : disk.session();
        development = disk != null && disk.development();
        stock = disk == null ? null : new GuestSfm.Stock(io);
        if (ram < 2048 || ram > DEVELOPMENT_RAM) throw new IllegalArgumentException("IFN-1101: invalid physical RAM");
        if (reserved < 0 || reserved > ram - SYSTEM) throw new IllegalArgumentException("IFN-1102: invalid reservation");
        if (io < 0 || io > 1024) throw new IllegalArgumentException("Invalid card bandwidth");
        kernel = new Cpu(kernelCode, true, 512, entry, development);
        this.ram = ram;
        this.io = io;
        this.reserved = reserved;
        free = ram - SYSTEM - reserved;
        board = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(ram).putInt(io).putInt(2).putInt(0).array();
    }

    record Replay(int irq, int state, Cpu user, int pending) {}
    private boolean replay;
    private Replay faultView;

    Machine(byte[] k, byte[] u) {
        this(k, 2048, 1, 640);
        replay = true;
        admit(u);
        irq = 0;
    }

    Replay replayView() {
        return faultView != null ? faultView : new Replay(irq, userState(1), userCpu(1), pending());
    }

    void resize(int bytes, int bandwidth) {
        if (bytes < 2048 || bytes > DEVELOPMENT_RAM || bandwidth < 1 || bandwidth > 1024)
            throw new IllegalArgumentException("E_NO_MEMORY");
        free += bytes - ram;
        ram = bytes;
        io = bandwidth;
        ByteBuffer.wrap(board).order(ByteOrder.LITTLE_ENDIAN).putInt(ram).putInt(io);
        irq |= HARDWARE;
    }

    int taskCount() { return tasks.size(); }
    long userCu() { return userCu; }

    void disableLanguageServices() { languageServices = false; }

    String fileText(String path) {
        if (disk == null) throw new IllegalStateException("No disk");
        return disk.source(path);
    }

    static byte[] encodeLine(String text) {
        if (text.length() > LINE_BYTES || text.chars().anyMatch(Character::isISOControl)
                || !StandardCharsets.UTF_8.newEncoder().canEncode(text)) throw new IllegalArgumentException("E_INPUT");
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > LINE_BYTES) throw new IllegalArgumentException("E_INPUT");
        return bytes;
    }

    void input(String text) {
        if (disk == null || stopped || line != null) throw new IllegalStateException("Terminal unavailable");
        line = encodeLine(text);
        irq |= INPUT;
    }

    int pending() { return queue.size(); }
    int freeBytes() { return free; }
    long activeHandle() { return active == null ? 0 : active.handle; }

    int userState(long handle) {
        var task = tasks.get(handle);
        return task == null ? 0 : task.state;
    }

    Cpu userCpu(long handle) {
        var task = tasks.get(handle);
        return task == null ? null : task.cpu;
    }

    long admit(byte[] code) {
        return admit(code, 0);
    }

    long admit(byte[] code, int entry) {
        return install(new Cpu(code, false, partition() - CONTEXT, entry, development), null);
    }

    private int partition() {
        String error = admissionError();
        if (error != null) throw new IllegalStateException(error);
        if (development && free >= CONTEXT + Cpu.DEVELOPMENT_DATA) return CONTEXT + Cpu.DEVELOPMENT_DATA;
        return Math.clamp(free / 2, 384, development ? CONTEXT + Cpu.DEVELOPMENT_DATA : 65_536);
    }

    private long install(Cpu cpu, GuestInterpreter interpreter) {
        return install(cpu, interpreter, null);
    }

    private long install(Cpu cpu, GuestInterpreter interpreter, LoomSource source) {
        long handle = nextHandle++;
        Task task = new Task(handle, cpu, interpreter, source);
        task.volume = disk;
        tasks.put(handle, task);
        free -= CONTEXT + cpu.ram.length;
        irq |= TASK;
        return handle;
    }

    long launch(GuestDisk volume, String path, int bytes, GuestSfm.Inventory inventory) {
        String error = admissionError();
        if (error != null) throw new IllegalStateException(error);
        if (bytes < 384 || bytes > Math.min(free, 65_536)) throw new IllegalArgumentException("E_NO_MEMORY");
        int data = bytes - CONTEXT;
        long handle;
        if (path.endsWith(".ls")) {
            var source = new LoomSource(LoomCompiler.prepare(volume, path), data, false);
            handle = install(source.cpu, null, source);
        } else if (path.endsWith(".js") || path.endsWith(".sfm")) {
            String source = volume.source(path);
            GuestInterpreter worker = path.endsWith(".js") ? new GuestJs(source, data) : new GuestSfm(source, inventory, now);
            handle = install(new Cpu(data), worker);
        } else {
            var image = volume.program(path);
            handle = install(new Cpu(image.code(), false, data, image.entry(), false), null);
        }
        tasks.get(handle).volume = volume;
        return handle;
    }

    String state(long handle) {
        Task task = tasks.get(handle);
        if (task == null) return "STOP";
        if (task.paused) return "PAUSED";
        return switch (task.state) {
            case WAIT_INPUT -> "WAIT_INPUT";
            case WAIT_TIMER -> "WAIT_TIMER";
            case WAIT_FILE -> "WAIT_IO";
            default -> "RUN";
        };
    }

    void pause(long handle, boolean paused) {
        Task task = tasks.get(handle);
        if (task == null) throw new IllegalArgumentException("E_JOB_ID");
        task.paused = paused;
        irq |= TASK;
    }

    void send(long handle, String text) {
        Task task = tasks.get(handle);
        if (task == null || task.state != WAIT_INPUT) throw new IllegalArgumentException("E_NOT_WAITING");
        byte[] input = encodeLine(text);
        if (input.length > task.cpu.r[2]) throw new IllegalArgumentException("E_INPUT");
        System.arraycopy(input, 0, task.cpu.ram, (int) task.cpu.r[1] - task.cpu.base, input.length);
        task.reply = input.length;
        task.state = SYSCALL;
        irq |= TASK;
    }

    private String admissionError() {
        if (stopped) return "IFN-1203";
        if (tasks.size() >= 8 || nextHandle == 0 || (disk != null && nextHandle < 0)) return "IFN-1602";
        if (free < 384) return "IFN-1102";
        return null;
    }

    void revoke(long handle) {
        if (active != null && active.handle == handle) leaveUser(UNAVAILABLE, 1);
        if (dropUser(handle)) irq |= TASK;
    }

    private boolean dropUser(long handle) {
        Task task = tasks.remove(handle);
        if (task == null) return false;
        if (task.volume != null) task.volume.cancel(handle);
        if (task.state == WAIT_FILE) {
            for (Request request : queue.values()) {
                if (request.owner == handle) {
                    request.due = 0;
                    irq |= COMPLETION;
                }
            }
        }
        free += CONTEXT + task.cpu.ram.length;
        task.clear();
        return true;
    }

    void stop() {
        if (stopped) return;
        stopped = true;
        if (replay) faultView = replayView();
        for (Task task : tasks.values()) {
            if (task.volume != null) task.volume.cancel(task.handle);
            if (faultView == null || faultView.user() != task.cpu) task.clear();
        }
        tasks.clear();
        queue.clear();
        mpmOutput = new byte[0];
        line = null;
        frameEnded = false;
        active = null;
        quantum = irq = 0;
        alarm = -1;
        free = ram - SYSTEM;
    }

    void tick(int grant, int edges, int deviceGrant) {
        tick(grant, edges, deviceGrant, 0);
    }

    void tick(int grant, int edges, int deviceGrant, int revoke) {
        if (revoke == 1) revoke(1);
        advance(grant, edges, deviceGrant, false);
    }

    int tickBudget(int grant, int edges) {
        if (grant < 0 || grant > 256) throw new IllegalArgumentException("Invalid CU grant");
        return advance(grant, edges, 0, true);
    }

    private int advance(int grant, int edges, int deviceGrant, boolean shared) {
        spent = 0;
        frameEnded = false;
        if (stopped) return 0;
        irq |= edges & (TIMER | HARDWARE | TASK);
        if (now == alarm) {
            irq |= TIMER;
            alarm = -1;
        }
        if (now >= nextWake) {
            nextWake = Long.MAX_VALUE;
            for (Task task : tasks.values()) {
                if (task.state != WAIT_TIMER) continue;
                if (task.interpreter.wakeAt <= now) {
                    task.state = READY;
                    irq |= TASK;
                } else nextWake = Math.min(nextWake, task.interpreter.wakeAt);
            }
        }
        if (shared && !queue.isEmpty() && nextPayee() != null) {
            if (sleep && irq == 0) deviceGrant = grant;
            else {
                deviceGrant = grant / 2;
                if ((grant & 1) != 0) {
                    if (deviceTurn) deviceGrant++;
                    deviceTurn = !deviceTurn;
                }
            }
        }
        int paid = payDevices(deviceGrant);
        if (irq != 0) {
            sleep = false;
            if (active != null) leaveUser(IRQ, irq);
        }
        run(shared ? grant - paid : grant);
        now++;
        return spent + paid;
    }

    private void run(int grant) {
        while (!sleep && spent < grant) {
            int available = grant - spent;
            if (active != null) {
                Cpu user = active.cpu;
                int fuel = Math.min(available, quantum);
                int event;
                try { event = active.run(fuel, now); }
                catch (RuntimeException failure) {
                    if (observer == null) throw failure;
                    active.failure = java.util.Objects.toString(failure.getMessage(), "E_SCRIPT");
                    event = Cpu.ILLEGAL;
                }
                quantum -= user.spent;
                spent += user.spent;
                userCu += user.spent;
                switch (event) {
                    case Cpu.SVC -> {
                        active.state = SYSCALL;
                        active.reply = -1;
                        leaveUser(SVC, user.detail);
                    }
                    case Cpu.YIELD -> leaveUser(YIELD, 0);
                    case GuestInterpreter.TIMER -> {
                        active.state = WAIT_TIMER;
                        nextWake = Math.min(nextWake, active.interpreter.wakeAt);
                        leaveUser(YIELD, 0);
                    }
                    case Cpu.BUDGET -> {
                        if (quantum == 0) leaveUser(QUANTUM, 0);
                    }
                    default -> {
                        if (active.failure == null && active.interpreter instanceof GuestJs js) active.failure = js.failure();
                        if (active.failure == null) active.failure = "E_TRAP " + event;
                        active.state = FAULTED;
                        leaveUser(FAULT, event);
                    }
                }
            } else {
                int event = kernel.run(available);
                spent += kernel.spent;
                switch (event) {
                    case Cpu.RUN -> enterUser();
                    case Cpu.WAIT -> sleep = irq == 0;
                    case Cpu.HOST -> {
                        kernel.r[1] = host(kernel.detail);
                        if (frameEnded) return;
                    }
                    case Cpu.BUDGET -> {}
                    default -> {
                        fault = event;
                        stop();
                        return;
                    }
                }
            }
        }
    }

    private void enterUser() {
        long[] r = kernel.r;
        Task task = tasks.get(r[1]);
        if (task == null || task.paused || task.state != READY && task.state != SYSCALL) leaveUser(UNAVAILABLE, 1);
        else if (r[2] < 1 || r[2] > 256) leaveUser(UNAVAILABLE, 2);
        else {
            active = task;
            if (task.state == SYSCALL) task.cpu.r[1] = r[3];
            task.state = READY;
            quantum = (int) r[2];
            if (irq != 0) leaveUser(IRQ, irq);
        }
    }

    private void leaveUser(int reason, int detail) {
        long[] r = kernel.r;
        r[3] = active == null ? r[1] : active.handle;
        r[4] = reason == UNAVAILABLE ? 0 : active.cpu.pc;
        r[1] = reason;
        r[2] = detail;
        if (reason == SVC) System.arraycopy(active.cpu.r, 1, r, 5, 4);
        else Arrays.fill(r, 5, 9, 0);
        active = null;
        quantum = 0;
    }

    private int host(int call) {
        long[] r = kernel.r;
        if (disk == null && call > 6) return BAD_CALL;
        switch (call) {
            case 0 -> {
                r[2] = ram;
                r[3] = io;
                r[4] = now;
                r[5] = irq;
            }
            case 1 -> {
                r[2] = r[3] = 0;
                for (Task task : tasks.values()) {
                    if (Long.compareUnsigned(task.handle, r[1]) > 0) {
                        r[2] = task.handle;
                        r[3] = task.state;
                        break;
                    }
                }
            }
            case 2 -> {
                if (r[1] < 0 || r[1] > Integer.MAX_VALUE) return INVALID;
                alarm = r[1] == 0 ? -1 : now + r[1];
            }
            case 3 -> {
                r[2] = irq;
                irq &= COMPLETION | INPUT;
            }
            case 4 -> {
                var task = tasks.get(r[1]);
                if (task != null && observer != null) observer.exit(task.handle, task.cpu.r[1], task.failure, task.cpu.pc);
                if (!dropUser(r[1])) return STALE;
            }
            case 5 -> { return submit(r); }
            case 6 -> { return collect(r); }
            case 7 -> {
                if (line == null) return AGAIN;
                int start = 392 - kernel.base;
                Arrays.fill(kernel.ram, start, start + LINE_BYTES, (byte) 0);
                System.arraycopy(line, 0, kernel.ram, start, line.length);
                r[2] = line.length;
                line = null;
                irq &= ~INPUT;
            }
            case 8 -> { return processInfo(r); }
            case 9 -> { return prepareIO(r); }
            case 10 -> { return deliverLine(r); }
            case 11 -> {
                for (Task task : tasks.values()) {
                    if (task.state == READY || task.state == SYSCALL || task.state == WAIT_TIMER) {
                        frameEnded = true;
                        break;
                    }
                }
            }
            case 12 -> { return submitUserFile(r); }
            default -> { return BAD_CALL; }
        }
        return OK;
    }

    private int processInfo(long[] r) {
        if (r[2] != 0 && r[2] != 1) return INVALID;
        boolean runnableOnly = r[2] == 1;
        r[2] = r[3] = r[4] = r[5] = 0;
        r[6] = free;
        r[7] = reserved;
        r[8] = ram;
        for (Task task : tasks.values()) {
            if (Long.compareUnsigned(task.handle, r[1]) <= 0) continue;
            if (runnableOnly && (task.paused || task.state != READY && task.state != SYSCALL)) continue;
            r[2] = task.handle;
            r[3] = task.reply;
            r[4] = task.state;
            r[5] = CONTEXT + task.cpu.ram.length;
            break;
        }
        return OK;
    }

    private int prepareIO(long[] r) {
        Task task = tasks.get(r[1]);
        if (task == null || task.state != SYSCALL || task.reply != -1) return STALE;
        Cpu user = task.cpu;
        if (r[2] != user.detail || (r[2] != 1 && r[2] != 2)) return INVALID;
        long address = user.r[1], length = user.r[2];
        if (length < 1 || length > LINE_BYTES || address < user.base
                || address > user.base + user.ram.length - length) return INVALID;
        if (r[2] == 2) {
            task.state = WAIT_INPUT;
            return OK;
        }
        int from = (int) address - user.base;
        if (!validText(user.ram, from, (int) length, false)) return INVALID;
        System.arraycopy(user.ram, from, kernel.ram, 512 - kernel.base, (int) length);
        if (observer != null) observer.output(task.handle, new String(user.ram, from, (int) length, StandardCharsets.UTF_8));
        task.reply = length;
        r[2] = length;
        return OK;
    }

    private int deliverLine(long[] r) {
        Task task = tasks.get(r[1]);
        if (task == null || task.state != WAIT_INPUT) return STALE;
        if (!buffer(r[2], r[3])) return INVALID;
        Cpu user = task.cpu;
        if (r[3] > user.r[2]) return TOO_SMALL;
        if (r[3] > 0) {
            int from = (int) r[2] - kernel.base;
            if (!validText(kernel.ram, from, (int) r[3], true)) return INVALID;
            System.arraycopy(kernel.ram, from, user.ram, (int) user.r[1] - user.base, (int) r[3]);
        }
        task.reply = r[3];
        task.state = SYSCALL;
        return OK;
    }

    private static boolean validText(byte[] data, int start, int length, boolean line) {
        try {
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data, start, length));
            return !line || text.chars().noneMatch(Character::isISOControl);
        } catch (CharacterCodingException invalid) {
            return false;
        }
    }

    private static final class Request {
        final int device, operation;
        GuestMpm.Call mpm;
        byte[] payload;
        long version, owner;
        int due = 4;

        Request(int device, int operation, byte[] payload) {
            this.device = device;
            this.operation = operation;
            this.payload = payload;
        }
    }

    private static boolean buffer(long address, long length) {
        return length == 0 ? address == 0
                : length > 0 && length <= 256 && address >= 384 && address <= 640 - length;
    }

    private int submitUserFile(long[] r) {
        Task task = tasks.get(r[1]);
        if (task == null || task.state != SYSCALL || task.reply != -1) return STALE;
        if (r[2] < 3 || r[2] > 7 || r[2] != task.cpu.detail) return INVALID;
        if (queue.size() == 8 || nextTicket == 0) return AGAIN;
        var request = new Request(3, (int) r[2], new byte[0]);
        request.owner = task.handle;
        if (request.operation == 7) {
            request.mpm = task.interpreter instanceof GuestJs js ? js.request(task.volume.mpm)
                    : task.volume.mpm.user(task.cpu);
            request.due = request.mpm.cost();
        }
        if (request.operation == 5) request.due = task.volume.commitCost(task.handle);
        task.state = WAIT_FILE;
        queue.put(nextTicket, request);
        r[2] = nextTicket++;
        return OK;
    }

    private void completeUserFile(Request request) {
        Task task = tasks.get(request.owner);
        if (task == null || task.state != WAIT_FILE) return;
        try {
            if (request.mpm != null && task.interpreter instanceof GuestJs js) {
                js.complete(task.volume, request.mpm);
                task.reply = 0;
            } else task.reply = request.mpm == null ? transfer(task, request.operation)
                    : GuestMpm.complete(task.cpu, task.volume, request.mpm);
        } catch (IllegalArgumentException error) {
            if (request.operation == 4 || request.operation == 5) task.volume.cancel(task.handle);
            task.reply = switch (error.getMessage()) {
                case "E_ARGUMENTS", "E_PATH" -> -1;
                case "E_NOENT", "E_ISDIR" -> -2;
                case "E_READONLY" -> -3;
                case "E_OFFSET" -> -4;
                case "E_FILE_SIZE", "E_VOLUME_SIZE" -> -5;
                case "E_CHANGED" -> -7;
                default -> -6;
            };
        }
        task.state = SYSCALL;
    }

    private int transfer(Task task, int op) {
        var disk = task.volume;
        Cpu user = task.cpu;
        long[] r = user.r;
        int end = user.base + user.ram.length;
        if (r[1] < user.base || r[1] >= end) throw new IllegalArgumentException("E_ARGUMENTS");
        int start = (int) r[1] - user.base, stop = start;
        while (stop < user.ram.length && stop - start <= 254 && user.ram[stop] != 0) stop++;
        if (stop == user.ram.length || stop - start > 254) throw new IllegalArgumentException("E_PATH");
        String path = GuestDisk.path(Arrays.copyOfRange(user.ram, start, stop));
        if (op == 5 || op == 6) {
            disk.finish(task.handle, path, op == 5);
            return 0;
        }
        long length = r[4];
        if (length < 0 || length > LINE_BYTES || (length != 0 || r[3] != 0)
                && (r[3] < user.base || r[3] > end - length)) throw new IllegalArgumentException("E_ARGUMENTS");
        int pos = length == 0 ? 0 : (int) r[3] - user.base;
        return op == 3 ? disk.read(path, r[2], user.ram, pos, (int) length)
                : disk.write(task.handle, path, r[2], user.ram, pos, (int) length);
    }

    private int submit(long[] r) {
        boolean file = disk != null && r[1] == 3 && r[2] >= 1 && r[2] <= 10;
        boolean inventory = disk != null && r[1] == 4 && r[2] == 1;
        if (!file && !inventory && ((r[1] != 1 && r[1] != 2) || r[2] != 1)) return NO_DEVICE;
        if (!buffer(r[3], r[4]) || (r[1] == 2 || inventory) != (r[4] == 0) || (file && r[2] <= 2 && r[4] < 3))
            return INVALID;
        int from = (int) r[3] - kernel.base;
        byte[] text = r[4] == 0 ? board : Arrays.copyOfRange(kernel.ram, from, from + (int) r[4]);
        if (r[1] == 1 && !validText(text, 0, text.length, false)) return INVALID;
        if (queue.size() == 8 || nextTicket == 0) return AGAIN;
        var request = new Request((int) r[1], (int) r[2], text);
        if (file && r[2] == 10 && r[4] != 2) return INVALID;
        if (file && r[2] == 3) request.mpm = disk.mpm.shell(text);
        if (request.mpm != null) request.due = request.mpm.cost();
        else if (file && r[2] >= 3 && r[2] <= 9) {
            checkLanguageAccess(request);
            request.version = disk.version();
            request.due = disk.cost(request.operation, text);
        }
        queue.put(nextTicket, request);
        r[2] = nextTicket++;
        return OK;
    }

    private int payDevices(int grant) {
        int paid = 0;
        while (paid < grant) {
            var ticket = nextPayee();
            if (ticket == null) break;
            paid++;
            lastPaid = ticket.getKey();
            Request request = ticket.getValue();
            if (--request.due == 0) {
                if (request.device == 1) {
                    if (log.size() == 32) log.removeFirst();
                    log.addLast(request.payload);
                    request.payload = new byte[0];
                } else if (request.owner != 0) {
                    completeUserFile(request);
                } else if (request.mpm != null) {
                    try {
                        mpmOutput = request.mpm.execute(disk).getBytes(StandardCharsets.UTF_8);
                    } catch (java.io.IOException error) {
                        String code = error.getMessage();
                        mpmOutput = (code != null && code.length() <= 256 && (code.startsWith("E_")
                                || code.equals("ENOSPC") || code.equals("NO VOLUME B:") || code.startsWith("IFN-"))
                                ? code : "E_MPM_CALL").getBytes(StandardCharsets.UTF_8);
                    }
                    request.payload = new byte[]{3};
                } else if (request.device == 3 && request.operation == 10) {
                    request.payload = GuestDisk.page(mpmOutput, request.payload);
                    if (request.payload[0] != 1) mpmOutput = new byte[0];
                } else if (request.device == 3) {
                    request.payload = request.operation >= 3 ? fileTask(request)
                            : disk.page(request.operation, request.payload);
                } else if (request.device == 4) {
                    request.payload = stock.report().getBytes(StandardCharsets.UTF_8);
                }
                irq |= COMPLETION;
            }
        }
        return paid;
    }

    private void checkLanguageAccess(Request request) {
        if (languageServices) return;
        int op = request.operation;
        if (op == 4 || op == 5 || op == 6 || op == 9
                || op == 3 && GuestDisk.script(new String(request.payload, StandardCharsets.UTF_8)))
            throw new AssertionError("Host language services disabled, requested disk op " + op);
    }

    private byte[] fileTask(Request request) {
        checkLanguageAccess(request);
        try {
            if (request.version != disk.version()) throw new IllegalArgumentException("E_CHANGED");
            int op = request.operation;
            if (op == 4 || op == 7 || op == 8) {
                disk.edit(op, request.payload);
                return new byte[]{0};
            }
            String path = op == 3 ? disk.launchPath(request.payload) : GuestDisk.path(request.payload);
            if (op == 5 && !path.endsWith(".js") || op == 6 && !path.endsWith(".sfm")
                    || op == 9 && !GuestDisk.script(path))
                throw new IllegalArgumentException("E_SUFFIX");
            long id;
            if (GuestDisk.script(path)) {
                int data = op == 9 ? 256 : partition() - CONTEXT;
                if (path.endsWith(".ls")) {
                    if (op == 9) {
                        LoomCompiler.compile(disk, path);
                        return new byte[]{0};
                    }
                    var source = new LoomSource(LoomCompiler.prepare(disk, path), data, development);
                    id = install(source.cpu, null, source);
                } else {
                    String source = disk.source(path);
                    GuestInterpreter language = path.endsWith(".js") ? new GuestJs(source, data) : new GuestSfm(source, stock, now);
                    if (op == 9) return new byte[]{0};
                    id = install(new Cpu(data), language);
                }
            } else {
                L100Image image = disk.program(path);
                id = admit(image.code(), image.entry());
            }
            return ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putLong(0).putLong(id).array();
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            return ("\u0002" + invalid.getMessage()).getBytes(StandardCharsets.UTF_8);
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
        int size = request.payload.length;
        if (size > r[3]) {
            r[2] = size;
            return TOO_SMALL;
        }
        if (size != 0) System.arraycopy(request.payload, 0, kernel.ram, (int) r[2] - kernel.base, size);
        queue.remove(r[1]);
        r[2] = size;
        r[3] = OK;
        irq &= ~COMPLETION;
        for (Request other : queue.values()) if (other.due == 0) irq |= COMPLETION;
        return OK;
    }
}
