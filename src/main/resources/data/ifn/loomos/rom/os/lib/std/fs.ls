fn read(a0) { return mpm.call("std/fs.read", a0); }
fn exists(a0) { return mpm.call("std/fs.exists", a0) == "true"; }
fn list(a0) { return mpm.call("std/fs.list", a0); }
fn write(a0, a1) { return mpm.call("std/fs.write", a0, a1); }
