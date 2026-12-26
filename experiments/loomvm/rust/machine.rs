use crate::cpu::{Context, Fault, Stop};
use std::collections::VecDeque;

const TIMER: u64 = 1;
const COMPLETION: u64 = 2;
const TASK: u64 = 8;
const EDGES: u64 = TIMER | 4 | TASK;
const OK: u64 = 0;
const BAD_CALL: u64 = 1;
const INVALID: u64 = 2;
const STALE: u64 = 3;
const AGAIN: u64 = 4;
const TOO_SMALL: u64 = 5;
const NO_DEVICE: u64 = 7;
const BOARD: [u32; 4] = [2048, 1, 2, 0];

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum State {
    Dropped = 0,
    Ready,
    Suspended,
    Fault,
}

struct Ticket {
    id: u64,
    owed: u32,
    data: Vec<u8>,
}

pub struct Machine {
    pub kernel: Context,
    pub user: Context,
    pub state: State,
    pub quantum: u32,
    pub irq: u64,
    pub sleep: bool,
    pub log: VecDeque<Vec<u8>>,
    tickets: Vec<Ticket>,
    last_ticket: u64,
    last_paid: u64,
    alarm: Option<u64>,
}

impl Machine {
    pub fn new() -> Self {
        Self {
            kernel: Context::new(true),
            user: Context::new(false),
            state: State::Ready,
            quantum: 0,
            irq: 0,
            sleep: false,
            log: VecDeque::new(),
            tickets: Vec::new(),
            last_ticket: 0,
            last_paid: 0,
            alarm: None,
        }
    }

    pub fn pending(&self) -> usize {
        self.tickets.len()
    }

    pub fn tick(
        &mut self,
        k: &[u32],
        u: &[u32],
        now: u64,
        grant: u32,
        irq: u64,
        devices: u32,
        revoke: bool,
    ) -> (u32, Option<Fault>) {
        if revoke && self.state != State::Dropped {
            if self.quantum != 0 {
                self.resume(6, 1);
            }
            self.release_user();
            self.irq |= TASK;
        }
        self.irq |= irq & EDGES;
        if self.alarm.is_some_and(|deadline| deadline <= now) {
            self.irq |= TIMER;
            self.alarm = None;
        }
        self.pay(devices);
        if self.irq != 0 {
            self.sleep = false;
        }

        let mut spent = 0;
        loop {
            if self.quantum != 0 && self.irq != 0 {
                self.resume(4, self.irq);
            }
            if self.sleep || spent == grant {
                return (spent, None);
            }
            if self.quantum != 0 {
                let (stop, used) = self.user.run(u, self.quantum.min(grant - spent));
                self.quantum -= used;
                spent += used;
                match stop {
                    Stop::Budget if self.quantum == 0 => self.resume(3, 0),
                    Stop::Budget => {}
                    Stop::Fault(fault) => {
                        self.state = State::Fault;
                        self.resume(5, fault as u64);
                    }
                    Stop::Svc(n) => {
                        self.state = State::Suspended;
                        self.resume(1, n as u64);
                    }
                    Stop::Yield => self.resume(2, 0),
                    _ => unreachable!(),
                }
            } else {
                let (stop, used) = self.kernel.run(k, grant - spent);
                spent += used;
                match stop {
                    Stop::Budget => {}
                    Stop::Fault(fault) => return (spent, Some(fault)),
                    Stop::Wait => self.sleep = self.irq == 0,
                    Stop::Run => self.enter(),
                    Stop::Host(n) => self.host(n, now),
                    _ => unreachable!(),
                }
            }
        }
    }

    fn enter(&mut self) {
        let r = &self.kernel.regs;
        if r[1] != 1 || matches!(self.state, State::Dropped | State::Fault) {
            self.resume(6, 1);
        } else if !(1..=256).contains(&r[2]) {
            self.resume(6, 2);
        } else {
            if self.state == State::Suspended {
                self.user.regs[1] = r[3];
                self.state = State::Ready;
            }
            self.quantum = r[2] as u32;
        }
    }

    fn resume(&mut self, reason: u64, detail: u64) {
        self.quantum = 0;
        let r = &mut self.kernel.regs;
        let (handle, pc) = if reason == 6 { (r[1], 0) } else { (1, self.user.pc) };
        r[1..5].copy_from_slice(&[reason, detail, handle, pc as u64]);
        if reason == 1 {
            r[5..9].copy_from_slice(&self.user.regs[1..5]);
        } else {
            r[5..9].fill(0);
        }
    }

    fn release_user(&mut self) {
        self.state = State::Dropped;
        self.user.pc = 0;
        self.user.regs.fill(0);
        self.user.ram.fill(0);
        self.user.ram = Vec::new();
    }

    fn host(&mut self, number: u16, now: u64) {
        let r = &mut self.kernel.regs;
        let arg = r[1];
        let status = match number {
            0 => {
                r[2..6].copy_from_slice(&[BOARD[0] as u64, BOARD[1] as u64, now, self.irq]);
                OK
            }
            1 => {
                if arg == 0 && self.state != State::Dropped {
                    r[2] = 1;
                    r[3] = self.state as u64;
                } else {
                    r[2..4].fill(0);
                }
                OK
            }
            2 if arg > i32::MAX as u64 => INVALID,
            2 => {
                self.alarm = (arg != 0).then(|| now + arg);
                OK
            }
            3 => {
                r[2] = self.irq;
                self.irq &= COMPLETION;
                OK
            }
            4 if arg != 1 || self.state == State::Dropped => STALE,
            4 => {
                self.release_user();
                OK
            }
            5 => self.submit(),
            6 => self.collect(),
            _ => BAD_CALL,
        };
        self.kernel.regs[1] = status;
    }

    fn window(address: u64, size: u64) -> Option<std::ops::Range<usize>> {
        if size == 0 {
            return (address == 0).then_some(0..0);
        }
        if size > 256 || !(384..=640 - size).contains(&address) {
            return None;
        }
        let base = address as usize - 128;
        Some(base..base + size as usize)
    }

    fn submit(&mut self) -> u64 {
        let r = &mut self.kernel.regs;
        if !(1..=2).contains(&r[1]) || r[2] != 1 {
            return NO_DEVICE;
        }
        let Some(range) = Self::window(r[3], r[4]) else { return INVALID };
        let input = &self.kernel.ram[range];
        if (r[1] == 1 && (input.is_empty() || std::str::from_utf8(input).is_err()))
            || (r[1] == 2 && !input.is_empty()) {
            return INVALID;
        }
        if self.pending() >= 8 || self.last_ticket == u64::MAX {
            return AGAIN;
        }
        self.last_ticket += 1;
        self.tickets.push(Ticket { id: self.last_ticket, owed: 4, data: input.to_vec() });
        self.kernel.regs[2] = self.last_ticket;
        OK
    }

    fn pay(&mut self, credit: u32) {
        for _ in 0..credit {
            let next = self.tickets.iter()
                .position(|t| t.owed != 0 && t.id > self.last_paid)
                .or_else(|| self.tickets.iter().position(|t| t.owed != 0));
            let Some(index) = next else { break };
            let ticket = &mut self.tickets[index];
            self.last_paid = ticket.id;
            ticket.owed -= 1;
            if ticket.owed == 0 {
                if ticket.data.is_empty() {
                    for word in BOARD {
                        ticket.data.extend_from_slice(&word.to_le_bytes());
                    }
                } else {
                    if self.log.len() == 32 {
                        self.log.pop_front();
                    }
                    self.log.push_back(std::mem::take(&mut ticket.data));
                }
                self.irq |= COMPLETION;
            }
        }
    }

    fn collect(&mut self) -> u64 {
        let r = &mut self.kernel.regs;
        let Some(index) = self.tickets.iter().position(|ticket| ticket.id == r[1]) else {
            return STALE;
        };
        let ticket = &self.tickets[index];
        if ticket.owed != 0 {
            return AGAIN;
        }
        let Some(range) = Self::window(r[2], r[3]) else { return INVALID };
        let size = ticket.data.len();
        r[2] = size as u64;
        if size > range.len() {
            return TOO_SMALL;
        }
        self.kernel.ram[range][..size].copy_from_slice(&ticket.data);
        r[3] = OK;
        self.tickets.remove(index);
        if self.tickets.iter().all(|ticket| ticket.owed != 0) {
            self.irq &= !COMPLETION;
        }
        OK
    }
}
