fn pid() { return text.number(mpm.call("std/process.pid")); }
fn list() { return mpm.call("std/process.list"); }
fn send(a0, a1) { return mpm.call("std/process.send", text.decimal(a0), a1); }
fn receive() { return mpm.call("std/process.receive"); }
fn sender() { return mpm.call("std/process.sender"); }
