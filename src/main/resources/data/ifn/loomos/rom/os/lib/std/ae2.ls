fn count(a0) { return text.number(mpm.call("std/ae2.count", a0)); }
fn has(a0, a1) { return mpm.call("std/ae2.has", a0, text.decimal(a1)) == "true"; }
fn orders() { return mpm.call("std/ae2.orders"); }
fn craft(a0, a1) { return mpm.call("std/ae2.craft", a0, text.decimal(a1)); }
fn poll() { return mpm.call("std/ae2.poll"); }
