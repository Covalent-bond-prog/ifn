fn bind(a0) { return mpm.call("std/device.bind", a0); }
fn bindAll(a0) { return mpm.call("std/device.bindAll", a0); }
fn name(a0) { return mpm.call("std/device.name", a0); }
fn type(a0) { return mpm.call("std/device.type", a0); }
fn count(a0, a1) { return text.number(mpm.call("std/device.count", a0, a1)); }
fn size(a0) { return text.number(mpm.call("std/device.size", a0)); }
fn at(a0, a1) { return mpm.call("std/device.at", a0, text.decimal(a1)); }
fn one(a0) { return mpm.call("std/device.one", a0); }
fn online(a0) { return text.number(mpm.call("std/device.online", a0)) != 0; }
fn cap(a0, a1) { return text.number(mpm.call("std/device.cap", a0, a1)) != 0; }
fn free(a0) { return text.number(mpm.call("std/device.free", a0)); }
fn capacity(a0) { return text.number(mpm.call("std/device.capacity", a0)); }
fn busy(a0) { return text.number(mpm.call("std/device.busy", a0)) != 0; }
fn done(a0) { return text.number(mpm.call("std/device.done", a0)) != 0; }
