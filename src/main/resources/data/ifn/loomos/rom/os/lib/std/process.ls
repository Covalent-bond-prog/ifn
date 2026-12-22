fn pid() { return text.number(mpm.call("std/process.pid")); }
fn argc() { return text.number(mpm.call("std/process.argc")); }
fn argv(index) { return mpm.call("std/process.argv", text.decimal(index)); }
fn cwd() { return mpm.call("std/process.cwd"); }
fn stdin() { return mpm.call("std/process.stdin"); }
fn write(value) { return mpm.call("std/process.write", value); }
fn resolve(path) { return mpm.call("std/process.resolve", path); }
fn list() { return mpm.call("std/process.list"); }
fn send(a0, a1) { return mpm.call("std/process.send", text.decimal(a0), a1); }
fn receive() { return mpm.call("std/process.receive"); }
fn sender() { return mpm.call("std/process.sender"); }
