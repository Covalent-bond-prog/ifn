fn listen(a0) { return mpm.call("std/net.listen", a0); }
fn send(a0, a1, a2) { return mpm.call("std/net.send", a0, a1, a2); }
fn receive() { return mpm.call("std/net.receive"); }
fn sender() { return mpm.call("std/net.sender"); }
fn request(a0, a1, a2, a3) { return mpm.call("std/net.request", a0, a1, a2, a3); }
