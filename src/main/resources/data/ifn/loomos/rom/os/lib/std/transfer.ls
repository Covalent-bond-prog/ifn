fn item(a0, a1, a2, a3) { return text.number(mpm.call("std/transfer.item", a0, a1, a2, text.decimal(a3))); }
fn fluid(a0, a1, a2, a3) { return text.number(mpm.call("std/transfer.fluid", a0, a1, a2, text.decimal(a3))); }
fn chemical(a0, a1, a2, a3) { return text.number(mpm.call("std/transfer.chemical", a0, a1, a2, text.decimal(a3))); }
fn energy(a0, a1, a2) { return text.number(mpm.call("std/transfer.energy", a0, a1, text.decimal(a2))); }
