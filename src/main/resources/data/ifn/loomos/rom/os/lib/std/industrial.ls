fn status(ip) { return mpm.call("std/industrial.call", ip, "status", ""); }
fn train(ip, epochs) { return mpm.call("std/industrial.call", ip, "train", text.decimal(epochs)); }
fn deploy(ip) { return mpm.call("std/industrial.call", ip, "deploy", ""); }
fn connect(ip, endpoint, key) { return mpm.call("std/industrial.call", ip, "connect", text.concat(endpoint, text.concat(" ", key))); }
fn submit(ip, json) { return mpm.call("std/industrial.call", ip, "submit", json); }
fn cancel(ip) { return mpm.call("std/industrial.call", ip, "cancel", ""); }
