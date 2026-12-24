fn faces(a0) { return text.number(mpm.call("std/sequence.faces", a0)); }
fn physical(a0, a1) { return text.number(mpm.call("std/sequence.physical", a0, a1)); }
fn available(a0, a1) { return text.number(mpm.call("std/sequence.available", a0, a1)); }
fn put(device, face, item, amount) {
    mpm.call("std/io.put", device, face, item, text.decimal(amount));
    while (mpm.call("std/io.poll", "1200") == "") { yield(); }
    return amount;
}
fn take(device, face, item, amount) {
    mpm.call("std/io.take", device, face, item, text.decimal(amount));
    while (mpm.call("std/io.poll", "1200") == "") { yield(); }
    return amount;
}
