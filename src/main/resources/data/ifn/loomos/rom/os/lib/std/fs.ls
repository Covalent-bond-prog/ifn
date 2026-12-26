fn read(a0) { return mpm.call("std/fs.read", a0); }
fn exists(a0) { return mpm.call("std/fs.exists", a0) == "true"; }
fn list(a0) { return mpm.call("std/fs.list", a0); }
fn entries(path) { return mpm.call("std/fs.entries", path); }
fn write(a0, a1) { return mpm.call("std/fs.write", a0, a1); }
fn isDir(path) { return mpm.call("std/fs.isDir", path) == "true"; }
fn size(path) { return text.number(mpm.call("std/fs.size", path)); }
fn mkdir(path) { return mpm.call("std/fs.mkdir", path); }
fn copy(src, dst) { return mpm.call("std/fs.copy", src, dst); }
fn move(src, dst) { return mpm.call("std/fs.move", src, dst); }
fn remove(path) { return mpm.call("std/fs.remove", path); }
