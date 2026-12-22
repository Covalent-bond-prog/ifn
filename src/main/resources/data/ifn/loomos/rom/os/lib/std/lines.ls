import "std/process" as proc;

fn endOfLine(data, pos) {
    while (pos < text.size(data)) {
        let b = text.byteAt(data, pos);
        if (b == 10 || b == 13) { break; }
        pos += 1;
    }
    return pos;
}

fn nextLine(data, end) {
    if (text.byteAt(data, end) == 13 && text.byteAt(data, end + 1) == 10) { return end + 2; }
    return end + 1;
}

let buffer = 0;
let used = 0;

fn flush() {
    if (used > 0) {
        proc.write(text.decode(buffer, used));
        used = 0;
    }
    return 0;
}

fn put(b) {
    if (buffer == 0) { buffer = vm.alloc(256); }
    if (used >= 253 && (b < 128 || b >= 192)) { flush(); }
    vm.writeU8(buffer + used, b);
    used += 1;
    return 0;
}

fn prefix(n, separator) {
    let power = 1;
    while (n / power >= 10) { power = power * 10; }
    while (power > 0) {
        put(48 + n / power % 10);
        power = power / 10;
    }
    put(separator);
    return 0;
}

fn row(data, pos, end) {
    while (pos < end) {
        put(text.byteAt(data, pos));
        pos += 1;
    }
    put(10);
    return 0;
}
