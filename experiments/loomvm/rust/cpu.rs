#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(u8)]
pub enum Fault {
    Fetch = 1,
    Illegal,
    Priv,
    DivZero,
    Bounds,
    Align,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Stop {
    Budget,
    Svc(u16),
    Yield,
    Run,
    Wait,
    Host(u16),
    Fault(Fault),
}

pub fn decode(hex: &str) -> Vec<u32> {
    assert!(!hex.is_empty() && hex.len() <= 12_272 * 2 && hex.len() % 8 == 0);
    (0..hex.len()).step_by(8)
        .map(|i| u32::from_str_radix(&hex[i..i + 8], 16).unwrap().swap_bytes())
        .collect()
}

pub struct Context {
    pub regs: [u64; 16],
    pub pc: u32,
    pub ram: Vec<u8>,
    base: u64,
    kernel: bool,
}

impl Context {
    pub fn new(kernel: bool) -> Self {
        let (base, sp, len) = if kernel { (128, 384, 512) } else { (640, 896, 256) };
        let mut regs = [0; 16];
        regs[15] = sp;
        Self { regs, pc: 0, ram: vec![0; len], base, kernel }
    }

    pub fn digest(&self) -> i64 {
        let mut sum = self.pc as i64;
        for &value in &self.regs {
            sum = sum.wrapping_mul(31).wrapping_add(value as i64);
        }
        for &byte in &self.ram {
            sum = sum.wrapping_mul(31).wrapping_add(byte as i64);
        }
        sum
    }

    pub fn run(&mut self, code: &[u32], grant: u32) -> (Stop, u32) {
        for spent in 1..=grant {
            match self.step(code) {
                Ok(None) => {}
                Ok(Some(event)) => return (event, spent),
                Err(fault) => return (Stop::Fault(fault), spent),
            }
        }
        (Stop::Budget, grant)
    }

    #[inline(always)]
    fn step(&mut self, code: &[u32]) -> Result<Option<Stop>, Fault> {
        use Fault::*;
        if self.pc & 3 != 0 {
            return Err(Fetch);
        }
        let word = *code.get((self.pc >> 2) as usize).ok_or(Fetch)?;
        let op = word as u8;
        let d = ((word >> 8) & 15) as usize;
        let a = self.regs[((word >> 12) & 15) as usize];
        let n = (word >> 16) as u16;
        let imm = n as i16 as i64;
        let mut next = self.pc + 4;
        let mut event = None;
        let value = match op {
            0x00 if word == 0 => None,
            0x01 => Some(a.wrapping_add_signed(imm)),
            0x02..=0x0e if n < 16 => {
                let b = self.regs[n as usize];
                Some(match op {
                    0x02 => a.wrapping_add(b),
                    0x03 => a.wrapping_sub(b),
                    0x04 => a.wrapping_mul(b),
                    0x05 | 0x06 if b == 0 => return Err(DivZero),
                    0x05 => (a as i64).wrapping_div(b as i64) as u64,
                    0x06 => (a as i64).wrapping_rem(b as i64) as u64,
                    0x07 => ((a as i64) < (b as i64)) as u64,
                    0x08 => (a < b) as u64,
                    0x09 => a & b,
                    0x0a => a | b,
                    0x0b => a ^ b,
                    0x0c => a.wrapping_shl(b as u32),
                    0x0d => a.wrapping_shr(b as u32),
                    0x0e => (a as i64).wrapping_shr(b as u32) as u64,
                    _ => unreachable!(),
                })
            }
            0x10..=0x17 => {
                let width = 1usize << (op & 3);
                let addr = a.checked_add_signed(imm).ok_or(Bounds)?;
                let offset = addr.checked_sub(self.base).ok_or(Bounds)?;
                if offset > (self.ram.len() - width) as u64 {
                    return Err(Bounds);
                }
                if (addr as usize) & (width - 1) != 0 {
                    return Err(Align);
                }
                let start = offset as usize;
                let data = &mut self.ram[start..start + width];
                if op < 0x14 {
                    Some(match width {
                        1 => data[0] as u64,
                        2 => u16::from_le_bytes(data.try_into().unwrap()) as u64,
                        4 => u32::from_le_bytes(data.try_into().unwrap()) as u64,
                        8 => u64::from_le_bytes(data.try_into().unwrap()),
                        _ => unreachable!(),
                    })
                } else {
                    data.copy_from_slice(&self.regs[d].to_le_bytes()[..width]);
                    None
                }
            }
            0x20..=0x23 => {
                if op == 0x22 && word & 0xf000 != 0 {
                    return Err(Illegal);
                }
                let jump = op >= 0x22;
                let link = next as u64;
                if jump || (self.regs[d] == a) == (op == 0x20) {
                    let target = if op == 0x23 {
                        a.checked_add_signed(imm).ok_or(Fetch)?
                    } else {
                        link.checked_add_signed(4 * imm).ok_or(Fetch)?
                    };
                    if target & 3 != 0 || target / 4 >= code.len() as u64 {
                        return Err(Fetch);
                    }
                    next = target as u32;
                }
                jump.then_some(link)
            }
            0x30..=0x34 => {
                if word & 0xff00 != 0 || (matches!(op, 0x31..=0x33) && n != 0) {
                    return Err(Illegal);
                }
                if (op >= 0x32) != self.kernel {
                    return Err(Priv);
                }
                event = Some(match op {
                    0x30 => Stop::Svc(n),
                    0x31 => Stop::Yield,
                    0x32 => Stop::Run,
                    0x33 => Stop::Wait,
                    0x34 => Stop::Host(n),
                    _ => unreachable!(),
                });
                None
            }
            _ => return Err(Illegal),
        };
        if let Some(result) = value {
            if d != 0 {
                self.regs[d] = result;
            }
        }
        self.pc = next;
        Ok(event)
    }
}
