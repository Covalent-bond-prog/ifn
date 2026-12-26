import json
import random
import runpy
import struct
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REF = runpy.run_path(str(ROOT / "tools/check-loomvm.py"))
DOC = REF["DOC"]
Context = REF["Context"]
OPS = {name: op for op, (name, _) in REF["OPS"].items()}


def ins(name, d=0, a=0, value=0):
    return struct.pack("<BBH", OPS[name], a * 16 + d, value & 65535)


def li(d, value):
    return ins("ADDI", d, 0, value)


def host(number):
    return ins("HOST", value=number)


def matrix():
    init, body = bytearray(), bytearray()
    for i in range(16):
        init += li(1, i + 1) + ins("SW", 1, 0, 640 + i * 4)
        init += li(1, 16 - i) + ins("SW", 1, 0, 704 + i * 4)
    for row in range(4):
        for col in range(4):
            body += li(3, 0)
            for j in range(4):
                body += ins("LWU", 1, 0, 640 + 4 * (4 * row + j))
                body += ins("LWU", 2, 0, 704 + 4 * (4 * j + col))
                body += ins("MUL", 1, 1, 2) + ins("ADD", 3, 3, 1)
            body += ins("SD", 3, 0, 768 + 8 * (4 * row + col))
    return bytes(init + body + ins("JAL", value=-(len(body) // 4 + 1)))


def programs():
    scale = li(1, 1000) + ins("MUL", 1, 1, 1) + ins("MUL", 1, 1, 1) + li(2, 1)
    pair = (ins("DIV", 3, 1, 2) + ins("ADDI", 2, 2, 2) + ins("DIV", 4, 1, 2)
            + ins("ADDI", 2, 2, 2) + ins("SUB", 3, 3, 4) + ins("ADD", 5, 5, 3)
            + ins("JAL", value=-7))
    arithmetic = (ins("ADDI", 1, 1, 1) + ins("MUL", 2, 1, 1) + ins("ADD", 3, 3, 2)
                  + ins("XOR", 4, 3, 1) + ins("JAL", value=-5))
    memory = (li(1, 640) + li(2, 888) + ins("LD", 3, 1) + ins("ADDI", 3, 3, 1)
              + ins("SD", 3, 1) + ins("BEQ", 1, 2, -6) + ins("ADDI", 1, 1, 8)
              + ins("JAL", value=-6))
    calls = (ins("JAL", 14, 0, 2) + ins("ADD", 2, 2, 1) + ins("JAL", value=-3)
             + ins("ADDI", 1, 1, 1) + ins("JALR", 0, 14))
    return {"integer": arithmetic, "pi": scale + pair, "memory": memory, "calls": calls,
            "matrix": matrix()}


def csv(values):
    return ",".join(map(str, values))


def cpu_trace(mode, code, regs, grants):
    cpu = Context(code, mode)
    cpu.r[:] = regs
    trace = []
    for grant in grants:
        spent, stop, detail = 0, "budget", 0
        try:
            for _ in range(grant):
                spent += 1
                event = cpu.step()
                if event:
                    stop, detail = event[0].lower(), event[1]
                    break
        except REF["Fault"] as error:
            stop = str(error)
        trace.append(f"{stop}:{detail}:{spent}:{cpu.pc}:{csv(cpu.r)}:{cpu.ram.hex()}")
        if stop != "budget":
            break
    return " ".join(trace)


def cpu_inputs():
    for vector in json.loads((DOC / "vectors.json").read_text("utf-8")):
        regs = Context(b"").r
        for i, v in vector.get("init", {}).items():
            regs[int(i)] = v
        yield vector["name"], "U", bytes.fromhex(vector["code"]), regs, [1] * vector["fuel"]

    for mode in ("K", "U"):
        for op in range(256):
            yield f"{mode}-op-{op:02x}", mode, bytes((op, 0, 0, 0)), Context(b"", mode).r, [0, 1]
        for base in (0, 1, 127, 128, 383, 639, 640, 641, 888, 895, 896, 2**32, -1, -(2**63)):
            for op in ("SD", "JALR"):
                regs = Context(b"", mode).r
                regs[1:3] = [base, -17]
                offset = 1 if base == -1 else -1 if base == 1 else 0
                yield f"{mode}-{op}-{base}", mode, ins(op, 2, 1, offset), regs, [1]
    rng = random.Random(1001)
    for i in range(256):
        regs = [0] + [REF["signed"](rng.getrandbits(64)) for _ in range(15)]
        code = bytearray()
        for _ in range(40):
            op = rng.choice([*range(1, 15), *range(16, 24)])
            d = rng.randrange(16)
            if op < 16:
                arg = rng.randrange(65536 if op == 1 else 16)
                code += struct.pack("<BBH", op, rng.randrange(16) * 16 + d, arg)
            else:
                width = 1 << (op & 3)
                code += struct.pack("<BBH", op, d, 640 + rng.randrange(256 // width) * width)
        yield f"mixed-{i}", "U", bytes(code), regs, [1, 0, 2, 4, 8, 16, 9]
    for name, code in programs().items():
        yield name, "U", code, Context(b"").r, [0, 1, 2, 7, 31, 128, 255, 256]
    yield "matrix-result", "U", matrix(), Context(b"").r, [256, 96]


def cpu_cases():
    for name, mode, code, regs, grants in cpu_inputs():
        command = f"cpu {mode} {code.hex()} {csv(regs)} {csv(grants)}"
        yield name, command, cpu_trace(mode, code, regs, grants)


def vm_cases():
    boot = json.loads((DOC / "boot.json").read_text("utf-8"))
    k, u = (REF["decode_image"](boot[key], mode)[0] for key, mode in (("kernel", "K"), ("user", "U")))
    yield "boot", k, u, ["2/0/0"] * 6 + ["32/0/0", "8/1/0"], {
        0: {"kpc": 8, "k1": 1}, 1: {"mode": "U", "upc": 0, "quantum": 8},
        2: {"u1": 6, "u2": 7}, 3: {"u1": 42, "ram640": "2a00000000000000"},
        4: {"k5": 42, "state": 2}, 5: {"k5": 42, "state": 0, "sleep": 1},
        6: {"spent": 0}, 7: {"spent": 3, "sleep": 1, "irq": 0, "kpc": 28}}
    yield "boot-one", k, u, ["12/0/0"], {0: {"k5": 42, "state": 0, "sleep": 1, "kpc": 28}}
    run = li(1, 1) + li(2, 1) + ins("RUN")
    for why, program, reason, detail, state, pc in (
        ("slice", ins("NOP"), 3, 0, 1, 4),
        ("yield", ins("YIELD"), 2, 0, 1, 4),
        ("svc", ins("SVC", value=65535), 1, 65535, 2, 4),
        ("fault", ins("DIV"), 5, 4, 3, 0),
    ):
        yield why, run, program, ["3/0/0", "1/0/0"], {
            0: {"mode": "U", "quantum": 1},
            1: {"mode": "K", "kpc": 12, "k1": reason, "k2": detail, "k3": 1,
                "k4": pc, "state": state, "upc": pc, "quantum": 0}}
    yield "irq", run + host(3) + ins("WAIT"), u, ["3/0/0", "0/4/0", "2/0/0"], {
        1: {"k1": 4, "k2": 4, "irq": 4, "spent": 0, "upc": 0},
        2: {"k2": 4, "irq": 0, "sleep": 1}}
    yield "resume", run + li(3, -7) + run, ins("SVC") + ins("YIELD"), ["4/0/0", "4/0/0", "1/0/0"], {
        0: {"state": 2}, 1: {"mode": "U", "state": 1, "u1": -7}, 2: {"k1": 2, "upc": 8}}
    yield "resume-irq", run + li(3, -7) + run + host(3) + run, ins("SVC") + ins("YIELD"), [
        "4/0/0", "4/4/0", "5/0/0"], {
        0: {"state": 2}, 1: {"mode": "K", "state": 1, "u1": -7, "upc": 4, "k1": 4, "k2": 4},
        2: {"u1": -7, "upc": 8, "k1": 2, "irq": 0}}
    yield "revoke", run + host(3) + host(1), u, ["3/0/0", "0/4/0/1", "2/0/0"], {
        0: {"mode": "U"}, 1: {"mode": "K", "spent": 0, "state": 0, "kpc": 12, "k1": 6,
                            "k2": 1, "k3": 1, "k4": 0, "irq": 12, "uram": "-"},
        2: {"k1": 0, "k2": 0, "k3": 0, "irq": 0}}
    yield "repeated-edge", host(3) + ins("WAIT") + host(3) + ins("WAIT"), u, ["2/8/0"] * 2, {
        0: {"sleep": 1, "irq": 0, "k2": 8, "kpc": 8},
        1: {"sleep": 1, "irq": 0, "k2": 8, "kpc": 16}}
    yield "invalid-run", ins("RUN") + li(1, 1) + li(2, 257) + ins("RUN"), u, ["1/0/0", "3/0/0"], {
        0: {"k1": 6, "k2": 1}, 1: {"k1": 6, "k2": 2, "k3": 1}}
    yield "alarm", li(1, 2) + host(2) + ins("WAIT") + host(3) + host(0), u, ["3/0/0", "16/0/0", "2/8/0"], {
        0: {"sleep": 1}, 1: {"sleep": 1, "spent": 0},
        2: {"irq": 0, "sleep": 0, "k2": 2048, "k3": 1, "k4": 2}}
    yield "privileged", ins("YIELD"), u, ["2/0/0"], {0: {"mode": "PRIV", "kpc": 0, "spent": 1}}
    yield "unknown-host", host(65535), u, ["1/0/0"], {0: {"k1": 1}}
    submit = li(1, 2) + li(2, 1) + host(5)
    collect = li(1, 1) + li(2, 384) + li(3, 16) + host(6)
    query = submit + ins("WAIT") + collect + ins("LWU", 5, 0, 384) + ins("WAIT")
    yield "payment", query, u, ["2/0/0"] * 2 + ["0/0/2"] * 2 + ["2/0/0"] * 3, {
        1: {"sleep": 1, "pending": 1}, 2: {"spent": 0, "irq": 0},
        3: {"irq": 2, "sleep": 0, "spent": 0, "kpc": 16}, 4: {"kpc": 24},
        5: {"pending": 0, "k2": 16, "k3": 0},
        6: {"spent": 2, "kpc": 40, "k5": 2048, "sleep": 1, "irq": 0}}
    second = li(1, 2) + li(2, 624) + li(3, 16) + host(6)
    yield "round-robin", submit * 2 + second * 2 + collect, u, [
        "6/0/0", "0/0/3", "0/0/3", "4/0/1", "4/0/1", "4/0/0"], {
        1: {"irq": 0, "pending": 2}, 2: {"irq": 0, "pending": 2},
        3: {"irq": 2, "k1": 4}, 4: {"irq": 2, "k1": 0, "pending": 1, "k2": 16},
        5: {"irq": 0, "pending": 0, "k1": 0}}
    invalid = li(1, 1) + li(2, 625) + li(3, 16) + host(6)
    yield "window", submit + invalid * 2 + collect, u, ["3/0/0", "4/0/3", "4/0/1", "4/0/0"], {
        1: {"k1": 4, "pending": 1}, 2: {"k1": 2, "irq": 2, "pending": 1},
        3: {"k1": 0, "irq": 0, "pending": 0}}
    yield "cancel-alarm", li(1, 1) + host(2) + host(2) + host(3), u, ["2/0/0", "1/0/0", "1/0/0"], {
        1: {"irq": 1, "k1": 0}, 2: {"k2": 1, "irq": 0}}
    small = li(1, 1) + li(2, 384) + li(3, 8) + host(6)
    yield "receipt", submit + small + host(3) + collect * 2, u, ["3/0/0", "5/0/4", "4/0/0", "4/0/0"], {
        1: {"irq": 2, "k2": 2, "pending": 1}, 2: {"irq": 0, "k1": 0, "k2": 16}, 3: {"k1": 3}}
    yield "queue", submit * 9, u, ["27/0/0"], {0: {"k1": 4, "pending": 8}}
    for value, valid in ((0x4b4f, True), (0x80, False)):
        console = (li(5, value) + ins("SH", 5, 0, 384) + li(1, 1) + li(2, 1) + li(3, 384)
                   + li(4, 2) + host(5) + ins("SH", 0, 0, 384) + ins("WAIT"))
        yield f"utf8-{value}", console, u, ["9/0/0", "0/0/4"], {
            0: {"k1": 0 if valid else 2, "pending": int(valid)}, 1: {"log": "4f4b" if valid else "-"}}


def parse_snapshot(raw):
    keys = "mode spent irq sleep quantum state kpc kregs kram upc uregs uram pending log".split()
    result = dict(zip(keys, raw.split(":"), strict=True))
    for key in "spent irq sleep quantum state kpc upc pending".split():
        result[key] = int(result[key])
    for mode in ("k", "u"):
        values = result[mode + "regs"]
        if values != "-":
            regs = list(map(int, values.split(",")))
            assert len(regs) == 16 and regs[0] == 0
            result.update({f"{mode}{i}": value for i, value in enumerate(regs)})
    result["ram640"] = result["uram"][:16]
    return result
