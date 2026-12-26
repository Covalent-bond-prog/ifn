use crate::cpu::{Context, Stop};
use std::sync::Barrier;
use std::thread;
use std::time::Instant;

fn drive(code: &[u32], machines: &mut [Context], rounds: usize, grant: u32) -> u64 {
    let mut spent = 0;
    for _ in 0..rounds {
        for machine in &mut *machines {
            let (stop, used) = machine.run(code, grant);
            if stop != Stop::Budget {
                return 0;
            }
            spent += used as u64;
        }
    }
    spent
}

pub fn measure(
    code: &[u32],
    count: usize,
    threads: usize,
    rounds: usize,
    grant: u32,
) -> (u128, u64, i64) {
    assert!(count > 0 && threads > 0 && count % threads == 0);
    assert!(rounds > 0 && (1..=256).contains(&grant));
    let mut machines: Vec<_> = (0..count).map(|_| Context::new(false)).collect();
    let (elapsed, spent) = if threads == 1 {
        let start = Instant::now();
        let used = drive(code, &mut machines, rounds, grant);
        (start.elapsed(), used)
    } else {
        let ready = &Barrier::new(threads + 1);
        let start = &Barrier::new(threads + 1);
        let done = &Barrier::new(threads + 1);
        thread::scope(|pool| {
            let mut jobs = Vec::with_capacity(threads);
            for chunk in machines.chunks_exact_mut(count / threads) {
                jobs.push(pool.spawn(move || {
                    ready.wait();
                    start.wait();
                    let spent = drive(code, chunk, rounds, grant);
                    done.wait();
                    spent
                }));
            }
            ready.wait();
            let before = Instant::now();
            start.wait();
            done.wait();
            let elapsed = before.elapsed();
            let spent = jobs.into_iter().map(|job| job.join().unwrap()).sum();
            (elapsed, spent)
        })
    };
    assert_eq!(spent, count as u64 * rounds as u64 * grant as u64);
    let digest = machines.iter().map(Context::digest).fold(0, i64::wrapping_add);
    (elapsed.as_nanos(), spent, digest)
}
