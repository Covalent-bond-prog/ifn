mod bench;
mod cpu;
mod machine;

use cpu::{decode, Context, Fault, Stop};
use machine::{Machine, State};
use std::fmt::Write;
use std::io::{self, BufRead, Write as IoWrite};

fn fault_name(fault: Fault) -> &'static str {
    match fault {
        Fault::Fetch => "FETCH",
        Fault::Illegal => "ILLEGAL",
        Fault::Priv => "PRIV",
        Fault::DivZero => "DIV_ZERO",
        Fault::Bounds => "BOUNDS",
        Fault::Align => "ALIGN",
    }
}

fn hex(out: &mut String, bytes: &[u8]) {
    const DIGITS: &[u8] = b"0123456789abcdef";
    for &b in bytes {
        out.push(DIGITS[(b >> 4) as usize] as char);
        out.push(DIGITS[(b & 15) as usize] as char);
    }
}

fn context(out: &mut String, cpu: &Context) {
    write!(out, "{}:0", cpu.pc).unwrap();
    for &value in &cpu.regs[1..] {
        write!(out, ",{}", value as i64).unwrap();
    }
    out.push(':');
    hex(out, &cpu.ram);
}

fn single(out: &mut String, kernel: bool, code: &[u32], regs: &str, grants: &str) {
    let mut cpu = Context::new(kernel);
    for (dest, value) in cpu.regs.iter_mut().zip(regs.split(',')) {
        *dest = value.parse::<i64>().unwrap() as u64;
    }
    cpu.regs[0] = 0;
    for grant in grants.split(',') {
        let (stop, spent) = cpu.run(code, grant.parse().unwrap());
        let (name, detail) = match stop {
            Stop::Budget => ("budget", 0),
            Stop::Fault(fault) => (fault_name(fault), 0),
            Stop::Run => ("run", 0),
            Stop::Wait => ("wait", 0),
            Stop::Svc(n) => ("svc", n),
            Stop::Yield => ("yield", 0),
            Stop::Host(n) => ("host", n),
        };
        if !out.is_empty() {
            out.push(' ');
        }
        write!(out, "{name}:{detail}:{spent}:").unwrap();
        context(out, &cpu);
        if stop != Stop::Budget {
            break;
        }
    }
}

fn machine(out: &mut String, kernel: &[u32], user: &[u32], ticks: &str) {
    let mut vm = Machine::new();
    for (now, tick) in ticks.split(',').enumerate() {
        let mut parts = tick.split('/');
        let cpu = parts.next().unwrap().parse().unwrap();
        let irq = parts.next().unwrap().parse().unwrap();
        let devices = parts.next().unwrap().parse().unwrap();
        let revoke = parts.next() == Some("1");
        let (spent, fault) = vm.tick(kernel, user, now as u64, cpu, irq, devices, revoke);
        let mode = fault.map(fault_name).unwrap_or(if vm.quantum == 0 { "K" } else { "U" });
        if now != 0 {
            out.push(' ');
        }
        write!(out, "{mode}:{spent}:{}:{}:{}:{}:", vm.irq, vm.sleep as u8,
               vm.quantum, vm.state as u8).unwrap();
        context(out, &vm.kernel);
        out.push(':');
        if vm.state == State::Dropped {
            out.push_str("0:-:-");
        } else {
            context(out, &vm.user);
        }
        write!(out, ":{}:", vm.pending()).unwrap();
        if vm.log.is_empty() {
            out.push('-');
        }
        for (index, entry) in vm.log.iter().enumerate() {
            if index != 0 {
                out.push(',');
            }
            hex(out, entry);
        }
        if fault.is_some() {
            break;
        }
    }
}

fn main() -> io::Result<()> {
    let mut stdout = io::stdout().lock();
    let mut out = String::new();
    for input in io::stdin().lock().lines() {
        let line = input?;
        let args: Vec<_> = line.split_ascii_whitespace().collect();
        out.clear();
        match args.as_slice() {
            ["cpu", mode, code, regs, grants] => {
                single(&mut out, *mode == "K", &decode(code), regs, grants)
            }
            ["vm", kernel, user, ticks] => {
                machine(&mut out, &decode(kernel), &decode(user), ticks)
            }
            ["bench", code, count, threads, rounds, grant] => {
                let (ns, spent, digest) = bench::measure(
                    &decode(code),
                    count.parse().unwrap(),
                    threads.parse().unwrap(),
                    rounds.parse().unwrap(),
                    grant.parse().unwrap(),
                );
                write!(out, "{ns} {spent} {digest}").unwrap();
            }
            [] => continue,
            _ => panic!("Invalid L100 protocol request"),
        }
        writeln!(stdout, "{out}")?;
        stdout.flush()?;
    }
    Ok(())
}
