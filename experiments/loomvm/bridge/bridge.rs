#[allow(dead_code)]
#[path = "../rust/cpu.rs"]
mod cpu;

use cpu::{Context, Stop};
use std::cell::RefCell;
use std::ffi::c_void;
use std::panic::{catch_unwind, UnwindSafe};

type JniHandle = *mut c_void;

struct Bank {
    code: Vec<u32>,
    machines: Vec<Context>,
}

thread_local! {
    static BANK: RefCell<Bank> = const {
        RefCell::new(Bank { code: Vec::new(), machines: Vec::new() })
    };
}

fn guarded(f: impl FnOnce(&mut Bank) -> i32 + UnwindSafe) -> i32 {
    match catch_unwind(|| BANK.with(|bank| f(&mut bank.borrow_mut()))) {
        Ok(status) => status,
        Err(payload) => {
            std::mem::forget(payload);
            -1
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_Bridge_reset(_: JniHandle, _: JniHandle, count: i32) -> i32 {
    guarded(|bank| {
        if !(1..=64).contains(&count) {
            return -1;
        }
        bank.code.clear();
        bank.machines = (0..count).map(|_| Context::new(false)).collect();
        0
    })
}

#[no_mangle]
pub extern "system" fn Java_Bridge_append(_: JniHandle, _: JniHandle, word: i32) -> i32 {
    guarded(|bank| {
        if bank.code.len() >= 12272 / 4 {
            return -1;
        }
        bank.code.push(word as u32);
        0
    })
}

#[no_mangle]
pub extern "system" fn Java_Bridge_step(
    _: JniHandle, _: JniHandle, first: i32, count: i32, grant: i32,
) -> i32 {
    guarded(|bank| {
        if first < 0 || !(1..=64).contains(&count) || !(1..=256).contains(&grant) {
            return -1;
        }
        let start = first as usize;
        let Some(slice) = bank.machines.get_mut(start..start + count as usize) else {
            return -1;
        };
        let mut spent = 0;
        for ctx in slice {
            let (stop, used) = ctx.run(&bank.code, grant as u32);
            if stop != Stop::Budget || used != grant as u32 {
                return -1;
            }
            spent += used as i32;
        }
        spent
    })
}

#[no_mangle]
pub extern "system" fn Java_Bridge_matches(
    _: JniHandle, _: JniHandle, index: i32, digest: i64,
) -> i32 {
    guarded(|bank| {
        let Some(ctx) = bank.machines.get(index as usize) else {
            return -1;
        };
        i32::from(ctx.digest() == digest)
    })
}
