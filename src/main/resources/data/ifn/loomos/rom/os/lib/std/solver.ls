fn next() { return mpm.call("std/solver.next"); }
fn read(ticket, key) { return mpm.call("std/solver.read", ticket, key); }
fn commit(ticket, solution) { return mpm.call("std/solver.commit", ticket, solution); }
fn size(ticket) { return text.number(read(ticket, "size")); }
fn target(ticket, i) { return text.number(read(ticket, text.concat("target", text.decimal(i)))); }

fn swaps(sevens, ones) {
    if (sevens < ones) { return sevens; }
    return ones;
}

fn cost(n) {
    let sevens = n / 7;
    let rest = n % 7;
    return sevens * 23 + rest / 4 * 15 + rest % 4 * 8 - swaps(sevens, rest % 4);
}

fn pair(a, b) {
    let limit = a / 3;
    if (b / 3 < limit) { limit = b / 3; }
    if (limit == 0) { return 0; }
    let best = cost(a) + cost(b);
    let joint = 0;
    let k = limit;
    while (k > 0 && k > limit - 7) {
        let trial = 16 * k + cost(a - 3 * k) + cost(b - 3 * k);
        if (trial < best) {
            best = trial;
            joint = k;
        }
        k -= 1;
    }
    return joint;
}

fn emit(p, n) {
    let power = 1;
    while (n / power >= 10) { power = power * 10; }
    while (power > 0) {
        vm.writeU8(p, 48 + n / power % 10);
        p += 1;
        power = power / 10;
    }
    vm.writeU8(p, 44);
    return p + 1;
}

fn solve(ticket, improve) {
    let count = size(ticket);
    let buffer = vm.alloc(count * 18);
    let p = buffer;
    let n = target(ticket, 0);
    let i = 0;
    while (i < count) {
        i += 1;
        let right = 0;
        if (i < count) { right = target(ticket, i); }
        let joint = 0;
        if (improve) { joint = pair(n, right); }
        n -= 3 * joint;
        let sevens = n / 7;
        let rest = n % 7;
        let trade = 0;
        if (improve) { trade = swaps(sevens, rest % 4); }
        p = emit(p, rest % 4 - trade);
        p = emit(p, rest / 4 + 2 * trade);
        p = emit(p, sevens - trade);
        p = emit(p, joint);
        n = right - 3 * joint;
    }
    let result = text.decode(buffer, p - buffer - 1);
    vm.free(buffer);
    return result;
}

fn greedy(ticket) { return solve(ticket, false); }
fn coordinateDescent(ticket) { return solve(ticket, true); }
