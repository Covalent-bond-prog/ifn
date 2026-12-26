import argparse
import csv
import statistics
import struct
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

sys.dont_write_bytecode = True
import cases

HERE = Path(__file__).resolve().parent
OUT = cases.ROOT / "build/loomvm"
JAVA = ["java", "-Xms128m", "-Xmx128m", "-cp", str(OUT)]
RUST = OUT / ("loom.exe" if sys.platform == "win32" else "loom")
LIB = OUT / {"win32": "bridge.dll", "darwin": "libbridge.dylib"}.get(sys.platform, "libbridge.so")
BACKENDS = {"java": JAVA + ["Main"], "rust": [RUST]}


def build(bridge):
    OUT.mkdir(parents=True, exist_ok=True)
    sources = sorted((HERE / "java").glob("*.java"))
    sources.extend(sorted((cases.ROOT / "src/loomMpm/java").rglob("*.java")))
    if bridge:
        sources.append(HERE / "bridge/Bridge.java")
    subprocess.run(["javac", "--release", "21", "-encoding", "UTF-8", "-d", OUT, *sources], check=True)
    rustc = ["rustc", "--edition=2021", "-O"]
    subprocess.run([*rustc, HERE / "rust/main.rs", "-o", RUST], check=True)
    if bridge:
        subprocess.run([*rustc, "--crate-type=cdylib", HERE / "bridge/bridge.rs", "-o", LIB], check=True)


def invoke(command, lines):
    result = subprocess.run(command, input="\n".join(lines) + "\n", text=True,
                            stdout=subprocess.PIPE, check=True, timeout=120)
    output = result.stdout.splitlines()
    assert len(output) == len(lines), (command, len(output), len(lines))
    return output


def equal(label, actual, expected):
    if actual != expected:
        at = next((i for i, pair in enumerate(zip(actual, expected)) if pair[0] != pair[1]),
                  min(len(actual), len(expected)))
        raise AssertionError(f"{label} at byte {at}: {actual[max(at-15,0):at+50]!r} "
                             f"!= {expected[max(at-15,0):at+50]!r}")


def check():
    subprocess.run([sys.executable, cases.ROOT / "tools/check-loomvm.py"], check=True)
    cpu = list(cases.cpu_cases())
    boards = list(cases.vm_cases())
    pi_code = cases.programs()["pi"]
    grants = [256] * 896 + [4]
    assert sum(grants) == 4 + 7 * 32768
    regs = cases.Context(b"").r
    expected_pi = cases.cpu_trace("U", pi_code, regs, grants)
    lines = [cmd for _, cmd, _ in cpu]
    lines.append(f"cpu U {pi_code.hex()} {cases.csv(regs)} {cases.csv(grants)}")
    lines.extend(f"vm {k.hex()} {u.hex()} {cases.csv(ticks)}" for _, k, u, ticks, _ in boards)
    lines.extend(f"bench {code.hex()} {count} {threads} {rounds} {grant}"
                 for code in cases.programs().values()
                 for count, threads, rounds, grant in [(1, 1, 128, 256), (64, 4, 256, 2)])
    outputs = {name: invoke(cmd, lines) for name, cmd in BACKENDS.items()}
    for backend, result in outputs.items():
        for (name, _, expected), received in zip(cpu, result):
            equal(f"{backend} cpu {name}", received, expected)
            if name == "matrix-result":
                memory = bytes.fromhex(received.rsplit(":", 1)[1])
                product = tuple(sum((4 * row + j + 1) * (16 - 4 * j - col) for j in range(4))
                                for row in range(4) for col in range(4))
                assert struct.unpack_from("<16Q", memory, 128) == product
        pi = result[len(cpu)]
        equal(backend + " pi", pi, expected_pi)
        digits = int(pi.split()[-1].split(":")[4].split(",")[5]) * 4
        assert digits == 3141577394780
        print(f"{backend}: {len(cpu)} CPU cases, {sum(len(e.split()) for _, _, e in cpu)} stops, "
              f"pi={digits / 1e12:.12f} ({sum(grants)} CU)")
    start = len(cpu) + 1
    for i, (name, _, _, ticks, checks) in enumerate(boards, start):
        line = outputs["java"][i]
        equal("java vs rust vm " + name, line, outputs["rust"][i])
        snapshots = [cases.parse_snapshot(s) for s in line.split()]
        assert len(snapshots) == len(ticks), name
        for step, check_fields in checks.items():
            for key, value in check_fields.items():
                actual = snapshots[step][key]
                assert actual == value, (name, step, key, actual, value)
    assert outputs["java"][start].split()[5].split(":")[2:] == outputs["java"][start + 1].split(":")[2:]
    print(f"{len(boards)} machine traces, {sum(len(c[3]) for c in boards)} ticks matched")
    for i in range(start + len(boards), len(lines)):
        expected = reference_bench(lines[i])
        for name in BACKENDS:
            ns, spent, digest = map(int, outputs[name][i].split())
            assert ns > 0 and (spent, digest) == expected, (name, lines[i], expected, spent, digest)
    print("Benchmark loop accounting and final-state digests matched the reference")


def reference_bench(command):
    _, code, machines, _, rounds, grant = command.split()
    count = int(rounds) * int(grant)
    cpu = cases.Context(bytes.fromhex(code))
    for _ in range(count):
        assert cpu.step() is None
    h = cpu.pc
    for value in (*cpu.r, *cpu.ram):
        h = cases.REF["signed"](31 * h + value)
    return count * int(machines), cases.REF["signed"](h * int(machines))


def scenarios():
    for name, code in cases.programs().items():
        yield name, code, 1, 1, 256
    code = cases.programs()["integer"]
    for grant in (2, 256):
        for threads in (1, 4):
            yield "integer", code, 64, threads, grant


def benchmark(forks, warmups, samples, bridge):
    data = []
    digests = {}
    if bridge:
        code = cases.programs()["integer"].hex()
        _, digests["bridge"] = reference_bench(f"bench {code} 64 1 128 256")
    for fork in range(forks):
        print(f"Benchmark {fork+1}/{forks}", flush=True)
        groups = list(scenarios())
        if fork % 2:
            groups.reverse()
        commands = []
        for _, code, count, threads, grant in groups:
            rounds = 4194304 // (count * grant)
            cmd = f"bench {code.hex()} {count} {threads} {rounds} {grant}"
            commands.extend([cmd] * (warmups + samples))
        for name in (["rust", "java"] if fork % 2 else ["java", "rust"]):
            lines = invoke(BACKENDS[name], commands)
            for i, line in enumerate(lines):
                group, sample = divmod(i, warmups + samples)
                workload, _, count, threads, grant = groups[group]
                ns, spent, digest = map(int, line.split())
                assert ns > 0 and spent == 4194304
                key = workload, count
                assert digests.setdefault(key, digest) == digest, (name, key, digest)
                if sample >= warmups:
                    data.append(("core", workload, count, threads, grant, name,
                                 fork, sample - warmups, ns, spent, digest))
            print(f"  {name} passed", flush=True)
        if bridge:
            code = cases.programs()["integer"].hex()
            result = subprocess.run([*JAVA, "Bridge", LIB, code, str(warmups), str(samples)],
                                    text=True, stdout=subprocess.PIPE, check=True, timeout=120)
            rows = list(csv.DictReader(result.stdout.splitlines()))
            assert len(rows) == samples * 6
            for row in rows:
                ns, spent, digest = (int(row[key]) for key in ("nanos", "spent", "digest"))
                assert ns > 0 and spent == 2097152
                assert digests["bridge"] == digest
                data.append(("bridge", "integer", 64, 1, int(row["grant"]), row["path"],
                             fork, int(row["sample"]) - 1, ns, spent, digest))
            print("  JNI passed", flush=True)
    target = OUT / "samples.csv"
    with target.open("w", encoding="utf-8", newline="") as f:
        writer = csv.writer(f)
        writer.writerow("kind workload machines threads grant backend fork sample ns spent digest".split())
        writer.writerows(data)
    print(target)
    timings = defaultdict(list)
    for *key, _, _, ns, spent, _ in data:
        timings[tuple(key)].append(ns / spent)
    print("case / machines / threads / grant / backend / median ns per CU / M CU per s")
    for key, values in sorted(timings.items()):
        median = statistics.median(values)
        print(*key, f"{median:.3f} {1000/median:.2f}")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable assertions")
    cli = argparse.ArgumentParser()
    cli.add_argument("--bench", action="store_true", help="run throughput benchmarks after conformance")
    cli.add_argument("--bridge", action="store_true", help="include JNI in benchmarks")
    cli.add_argument("--forks", type=int, default=3)
    cli.add_argument("--warmups", type=int, default=8)
    cli.add_argument("--samples", type=int, default=15)
    args = cli.parse_args()
    if min(args.forks, args.warmups, args.samples) < 1:
        cli.error("forks, warmups and samples must be positive")
    build(args.bridge)
    check()
    if args.bench or args.bridge:
        benchmark(args.forks, args.warmups, args.samples, args.bridge)
