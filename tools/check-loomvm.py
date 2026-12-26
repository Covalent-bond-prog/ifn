import base64
import json
import re
import struct
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DOC = ROOT / "docs/loomvm"
PROFILE = json.loads((DOC / "l100.json").read_text("utf-8"))
OPS = {int(k, 16): v for k, v in PROFILE["opcodes"].items()}
MASK = (1 << 64) - 1
SIGN = 1 << 63
BOARD = PROFILE["board"]
SYSTEM = BOARD["kernelBytes"] + BOARD["serviceBytes"]
FRAME = PROFILE["cpu"]["contextBytes"]


def partition(free):
    return min(65536, max(384, free // 2)) if free >= 384 else 0


def check_board():
    root = ROOT / "src/main/java/com/covalent/ifn"
    constants = (root / "factory/FactoryNumbers.java").read_text("utf-8")
    for field, key in (("ONBOARD_CU", "onboardCuPerTick"), ("ONBOARD_BYTES", "onboardBytes"),
                       ("BOOT_BYTES", "bootBytes"), ("MEMORY_KERNEL_BYTES", "kernelBytes"),
                       ("MEMORY_SERVICES_BYTES", "serviceBytes")):
        match = re.search(rf"\b{field}\s*=\s*(\d+);", constants)
        assert match and int(match[1]) == BOARD[key], field
    items = (root / "registry/IfnItems.java").read_text("utf-8")
    tiers = re.findall(r'memoryCard\("[^"]+",\s*"\d+K",\s*(\d+)L,\s*(\d+)\)', items)
    assert [(int(size), int(io)) for size, io in tiers] == [(k * 1024, k) for k in BOARD["cardKiB"]]
    slots = (root / "block/MemorySlotBlockEntity.java").read_text("utf-8")
    assert int(re.search(r"SLOT_COUNT\s*=\s*(\d+);", slots)[1]) == BOARD["slots"]
    maximum = BOARD["onboardBytes"] + BOARD["slots"] * max(BOARD["cardKiB"]) * 1024
    assert 1 << 20 < maximum == 0x100400 <= 1 << PROFILE["cpu"]["addressBits"]
    free = BOARD["bootBytes"] - SYSTEM
    for expected in (704, 384, 0):
        assert partition(free) == expected
        free -= expected
    assert free == 320
    print("Board matches IFN constants, card tiers and 2 KiB admission passed")


def signed(n):
    return ((n + SIGN) & MASK) - SIGN


def decode_image(text, mode):
    fmt = PROFILE["image"]
    if len(text) > fmt["maxTextBytes"]:
        raise ValueError("image too large")
    raw = base64.b64decode(text, validate=True)
    if base64.b64encode(raw).decode() != text or len(raw) < 16:
        raise ValueError("invalid envelope")
    magic, rev, role, flags, size, entry = struct.unpack_from("<4sBBHII", raw)
    if (magic, rev, role, flags) != (b"LVM1", 1, int(mode == "K"), 0):
        raise ValueError("wrong header")
    if size != len(raw) - 16 or size % 4 or entry % 4 or entry >= size:
        raise ValueError("invalid code range")
    return raw[16:], entry


class Fault(Exception):
    pass


def alu(op, a, b):
    if op == "ADD":
        return a + b
    if op == "SUB":
        return a - b
    if op == "MUL":
        return a * b
    if op in ("DIV", "REM"):
        if not b:
            raise Fault("DIV_ZERO")
        q = abs(a) // abs(b)
        if (a < 0) != (b < 0):
            q = -q
        return q if op == "DIV" else a - q * b
    if op == "SLT":
        return int(a < b)
    if op == "SLTU":
        return int((a & MASK) < (b & MASK))
    if op == "AND":
        return a & b
    if op == "OR":
        return a | b
    if op == "XOR":
        return a ^ b
    if op == "SHL":
        return a << (b & 63)
    if op == "SHR":
        return (a & MASK) >> (b & 63)
    if op == "SAR":
        return a >> (b & 63)
    raise AssertionError(op)


class Context:
    def __init__(self, code, mode="U", pc=0, size=384):
        self.code, self.mode, self.pc = code, mode, pc
        self.base, top = (FRAME, SYSTEM) if mode == "K" else (SYSTEM, SYSTEM + size - FRAME)
        sp = BOARD["kernelBytes"] if mode == "K" else top
        self.r = [0] * 15 + [sp & ~7]
        self.ram = bytearray(top - self.base)

    def check_pc(self, target):
        if target % 4 or not 0 <= target <= len(self.code) - 4:
            raise Fault("FETCH")
        return target

    def memory(self, addr, size):
        start = addr - self.base
        if start < 0 or start + size > len(self.ram):
            raise Fault("BOUNDS")
        if addr % size:
            raise Fault("ALIGN")
        return memoryview(self.ram)[start:start + size]

    def step(self):
        pc = self.check_pc(self.pc)
        byte, ad, lo, hi = self.code[pc:pc + 4]
        op, form = OPS.get(byte, (None, None))
        if (not op or (form == "Z" and (ad or lo or hi))
                or (form == "R" and (lo >= 16 or hi))
                or (form == "T" and ad) or (form == "J" and ad >= 16)):
            raise Fault("ILLEGAL")
        if ((self.mode == "U" and op in ("RUN", "WAIT", "HOST"))
                or (self.mode == "K" and op in ("YIELD", "SVC"))):
            raise Fault("PRIV")

        d, a = ad & 15, self.r[ad >> 4]
        n = lo + 256 * hi
        s = n if n < 32768 else n - 65536
        addr = (a & MASK) + s
        after = pc + 4
        result = event = None
        if form == "R":
            result = alu(op, a, self.r[lo])
        elif op == "ADDI":
            result = a + s
        elif 0x10 <= byte <= 0x17:
            width = 1 << (byte & 3)
            block = self.memory(addr, width)
            if byte < 0x14:
                result = int.from_bytes(block, "little")
            else:
                block[:] = (self.r[d] & MASK).to_bytes(8, "little")[:width]
        elif op in ("BEQ", "BNE"):
            if (self.r[d] == a) == (op == "BEQ"):
                after = self.check_pc(after + s * 4)
        elif op in ("JAL", "JALR"):
            result = after
            after = self.check_pc(addr if op == "JALR" else after + s * 4)
        elif op != "NOP":
            event = (op, n)
        if result is not None and d:
            self.r[d] = signed(result)
        self.pc = after
        return event


def check_vectors():
    vectors = json.loads((DOC / "vectors.json").read_text("utf-8"))
    seen, names = set(), set()
    for v in vectors:
        name = v["name"]
        assert name not in names, name
        names.add(name)
        cpu = Context(bytes.fromhex(v["code"]))
        for reg, value in v.get("init", {}).items():
            assert 0 < int(reg) < 16 and signed(value) == value, name
            cpu.r[int(reg)] = value
        stop = "budget"
        for spent in range(1, v["fuel"] + 1):
            if cpu.pc < len(cpu.code):
                seen.add(cpu.code[cpu.pc])
            try:
                event = cpu.step()
            except Fault as fault:
                stop = str(fault)
                break
            if event:
                stop = event[0].lower()
                break
        actual = (stop, cpu.pc, spent)
        assert actual == (v["stop"], v["pc"], v["fuel"]), (name, actual)
        for reg, value in v.get("regs", {}).items():
            assert cpu.r[int(reg)] == value, (name, reg, cpu.r[int(reg)], value)
        for addr, data in v.get("memory", {}).items():
            start = int(addr) - cpu.base
            expected = bytes.fromhex(data)
            assert start >= 0 and cpu.ram[start:start + len(expected)] == expected, name
    assert len(OPS) == 32 and set(OPS) <= seen, set(OPS) - seen
    print(f"{len(names)} user vectors passed, {len(OPS)} opcodes reached")


class BootProbe:
    def __init__(self, image):
        k, entry = decode_image(image["kernel"], "K")
        u, start = decode_image(image["user"], "U")
        self.kernel = self.cpu = Context(k, "K", entry)
        init = image["initial"]
        size = partition(init["ramBytes"] - init["terminalBytes"] - SYSTEM)
        assert size == init["userPartitionBytes"]
        self.user = Context(u, "U", start, size)
        assert self.user.r[15] == init["userSp"]
        self.quantum = self.irq = 0
        self.sleep = False
        self.pending = {}
        self.next_ticket = 1

    def submit_query(self):
        r = self.kernel.r
        device = PROFILE["device"]["board"]
        assert r[1:5] == [device["id"], device["query"], 0, 0]
        if len(self.pending) == PROFILE["device"]["maxTickets"]:
            r[1] = PROFILE["status"]["AGAIN"]
            return
        self.pending[self.next_ticket] = device["cu"]
        r[1:3] = [0, self.next_ticket]
        self.next_ticket += 1

    def pay_query(self, ticket, grant):
        assert 0 < grant <= self.pending[ticket]
        self.pending[ticket] -= grant
        if not self.pending[ticket]:
            self.irq |= PROFILE["irq"]["COMPLETION"]

    def collect_query(self):
        r = self.kernel.r
        ticket, address, size = r[1:4]
        status = PROFILE["status"]
        if ticket not in self.pending:
            r[1] = status["STALE"]
        elif self.pending[ticket]:
            r[1] = status["AGAIN"]
        elif not (address == size == 0 or (size > 0 and BOARD["kernelBytes"] <= address <= SYSTEM - size)):
            r[1] = status["INVALID"]
        elif size < 16:
            r[1:3] = [status["TOO_SMALL"], 16]
        else:
            struct.pack_into("<IIII", self.kernel.ram, address - self.kernel.base,
                             BOARD["bootBytes"], 1, BOARD["onboardCuPerTick"], 0)
            r[1:4] = [0, 16, 0]
            del self.pending[ticket]
            if 0 not in self.pending.values():
                self.irq &= ~PROFILE["irq"]["COMPLETION"]

    def snapshot(self):
        c = self.cpu
        state = {"mode": c.mode, "pc": c.pc, "sleep": self.sleep, "tasks": int(self.user is not None),
                 "quantum": self.quantum, "irq": self.irq, "ram": c.ram.hex(),
                 "ram640": c.ram[:8].hex() if c is self.user else None}
        state.update({f"r{i}": value for i, value in enumerate(c.r)})
        return state

    def leave_user(self, reason, detail=0):
        args = self.user.r[1:5] if reason == "SVC" else [0] * 4
        self.kernel.r[1:9] = [PROFILE["returns"][reason], detail, 1, self.user.pc] + args
        self.cpu = self.kernel
        self.quantum = 0

    def run(self, fuel):
        if self.irq:
            self.sleep = False
        if self.cpu is self.user and self.irq:
            self.leave_user("IRQ", self.irq)
        spent = 0
        while spent < fuel and not self.sleep:
            spent += 1
            if self.cpu is self.user:
                self.quantum -= 1
                try:
                    event = self.user.step()
                except Fault as fault:
                    self.leave_user("FAULT", PROFILE["faults"][str(fault)])
                    continue
                if event:
                    self.leave_user(*event)
                elif self.quantum == 0:
                    self.leave_user("QUANTUM")
                continue

            event = self.kernel.step()
            r = self.kernel.r
            if event is None:
                continue
            if event == ("RUN", 0):
                assert self.user and r[1] == 1 and 1 <= r[2] <= 256
                self.cpu, self.quantum = self.user, r[2]
                if self.irq:
                    self.leave_user("IRQ", self.irq)
            elif event == ("WAIT", 0):
                self.sleep = not self.irq
            elif event == ("HOST", PROFILE["host"]["NEXT"]):
                assert self.user and r[1] == 0
                r[1:4] = [0, 1, 1]
            elif event == ("HOST", PROFILE["host"]["DROP"]):
                assert self.user and r[1] == 1
                self.user = None
                r[1] = 0
            elif event == ("HOST", PROFILE["host"]["ACK"]):
                r[1:3] = [0, self.irq]
                self.irq &= PROFILE["irq"]["COMPLETION"]
            elif event == ("HOST", PROFILE["host"]["SUBMIT"]):
                self.submit_query()
            elif event == ("HOST", PROFILE["host"]["COLLECT"]):
                self.collect_query()
            else:
                raise AssertionError(event)
        return spent


def check_boot():
    example = json.loads((DOC / "boot.json").read_text("utf-8"))
    board = BootProbe(example)
    tables = (DOC / "isa.md").read_text("utf-8").split("| K.PC |")[1].split("| U.PC |")
    for ctx, table in zip((board.kernel, board.user), tables):
        rows = re.findall(r"^\| (\d+) \| `([0-9a-f ]{11})` \|", table, re.M)
        assert [int(pc) for pc, _ in rows] == list(range(0, len(ctx.code), 4))
        assert bytes.fromhex("".join(word for _, word in rows)) == ctx.code
    for tick, row in enumerate(example["ticks"], 1):
        actual = {"cu": board.run(row["cu"]), **board.snapshot()}
        assert all(actual[k] == v for k, v in row.items()), (tick, actual, row)
    assert board.run(256) == 0
    one = BootProbe(example)
    assert one.run(12) == 12 and one.snapshot() == board.snapshot()
    board.irq = PROFILE["irq"]["TIMER"]
    assert board.run(16) == 3 and board.sleep and not board.irq and board.kernel.pc == 28
    for why, quota, program, budget, detail, pc in (
        ("QUANTUM", 1, "00000000", 1, 0, 4),
        ("FAULT", 1, "05010000", 1, 4, 0),
        ("SVC", 1, "30003412", 1, 0x1234, 4),
        ("YIELD", 1, "31000000", 1, 0, 4),
        ("IRQ", 8, "00000000", 0, 1, 0),
    ):
        case = BootProbe(example)
        case.user.code = bytes.fromhex(program)
        case.run(3)
        case.kernel.r[2] = quota
        case.run(1)
        if why == "IRQ":
            case.irq = 1
        assert case.run(budget) == budget
        assert case.cpu is case.kernel and case.kernel.pc == 16
        assert case.cpu.r[1:5] == [PROFILE["returns"][why], detail, 1, pc], why
    print("Boot passed: 6 x 2 CU = 1 x 12 CU, result 42, sleep / wake and user exits passed")


def check_device():
    probe = BootProbe(json.loads((DOC / "boot.json").read_text("utf-8")))
    probe.kernel.code = bytes.fromhex(
        "01010200 01020100 34000500 33000000 01210000 "
        "01028001 01031000 34000600 12058001 33000000"
    )
    grant = BOARD["onboardCuPerTick"]
    assert [probe.run(grant) for _ in range(2)] == [2, 2]
    assert probe.sleep and probe.pending == {1: 4}
    for _ in range(2):
        assert probe.run(grant) == 0
        probe.pay_query(1, grant)
    assert probe.irq == 2
    assert [probe.run(grant) for _ in range(3)] == [2, 2, 2]
    r = probe.kernel.r
    assert r[5] == 2048 and probe.sleep and not probe.irq and not probe.pending
    for ticket in range(2, 11):
        r[1:5] = [2, 1, 0, 0]
        probe.submit_query()
        assert r[1:3] == ([0, ticket] if ticket < 10 else [4, 1])
    assert probe.next_ticket == 10
    probe.pay_query(3, 4)
    for ticket, size, expected in ((2, 16, 4), (3, 8, 5), (3, 16, 0), (3, 16, 3)):
        r[1:4] = [ticket, 384, size]
        probe.collect_query()
        assert r[1] == expected
        assert probe.irq == (2 if expected in (4, 5) else 0)
    print("Mock board: sleep during payment, wake, queue limit and out-of-order collection passed")


def check_images():
    def pack(size=4, entry=0, flags=0, role=1, rev=1, data=4):
        raw = struct.pack("<4sBBHII", b"LVM1", rev, role, flags, size, entry) + bytes(data)
        return base64.b64encode(raw).decode()

    limit = PROFILE["image"]["maxCodeBytes"]
    maximum = pack(size=limit, data=limit, entry=limit - 4)
    assert len(maximum) == 16384 and decode_image(maximum, "K")[1] == limit - 4
    for invalid in ("", pack() + "\n", pack(flags=1), pack(rev=2), pack(role=0), pack(size=8),
                    pack(entry=4), pack(entry=2), pack(size=3, data=3), pack(size=0, data=0),
                    pack(size=limit + 4, data=limit + 4)):
        try:
            decode_image(invalid, "K")
        except ValueError:
            continue
        raise AssertionError("accepted malformed or incompatible image")
    first, second = Context(b""), Context(b"")
    first.memory(640, 1)[0] = 42
    assert second.memory(640, 1)[0] == 0
    print("Image limits, malformed inputs and separate memory windows passed")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable checks")
    check_board()
    check_images()
    check_vectors()
    check_boot()
    check_device()
