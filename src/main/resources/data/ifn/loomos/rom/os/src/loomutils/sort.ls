import "std/process" as proc;
import "std/fs" as files;
import "std/lines" as lines;

let reverse = false;
let unique = false;
let arg = 1;
let argc = proc.argc();
while (arg < argc) {
    let flags = proc.argv(arg);
    if (text.byteAt(flags, 0) != 45 || flags == "-") { break; }
    arg += 1;
    if (flags == "--") { break; }
    let j = 1;
    while (j < text.size(flags)) {
        let f = text.byteAt(flags, j);
        if (f == 114) { reverse = true; }
        else if (f == 117) { unique = true; }
        else { return 2; }
        j += 1;
    }
}
if (arg + 1 < argc) { return 2; }
let data = "";
if (arg == argc || proc.argv(arg) == "-") { data = proc.stdin(); }
else { data = files.read(proc.resolve(proc.argv(arg))); }
let size = text.size(data);
if (size == 0) { return 0; }

fn rank(b) {
    if (b == 10 || b == 13) { return -1; }
    if (b == 238 || b == 239) { return b + 8; }
    return b;
}

fn compare(a, b) {
    while (a < size || b < size) {
        let x = text.byteAt(data, a);
        let y = text.byteAt(data, b);
        if (x != y) {
            if (reverse) { return rank(y) - rank(x); }
            return rank(x) - rank(y);
        }
        if (x == 10 || x == 13) { return 0; }
        a += 1;
        b += 1;
    }
    return 0;
}

fn merge(rows, temp, begin, mid, end) {
    let left = begin;
    let right = mid;
    let dest = begin;
    let a = vm.readU32(rows + left);
    let b = 0;
    if (right < end) { b = vm.readU32(rows + right); }
    while (dest < end) {
        if (right >= end || left < mid && compare(a, b) <= 0) {
            vm.writeU32(temp + dest, a);
            left += 4;
            if (left < mid && left < end) { a = vm.readU32(rows + left); }
        } else {
            vm.writeU32(temp + dest, b);
            right += 4;
            if (right < end) { b = vm.readU32(rows + right); }
        }
        dest += 4;
    }
    return 0;
}

let pos = 0;
let bytes = 0;
while (pos < size) {
    bytes += 4;
    pos = lines.nextLine(data, lines.endOfLine(data, pos));
}
let rows = vm.alloc(bytes);
let temp = vm.alloc(bytes);
let i = 0;
pos = 0;
while (pos < size) {
    vm.writeU32(rows + i, pos);
    i += 4;
    pos = lines.nextLine(data, lines.endOfLine(data, pos));
}
let width = 4;
while (width < bytes) {
    i = 0;
    while (i < bytes) {
        let end = i + 2 * width;
        if (end > bytes) { end = bytes; }
        merge(rows, temp, i, i + width, end);
        i = end;
    }
    let swap = rows;
    rows = temp;
    temp = swap;
    width = width * 2;
}
vm.free(temp);
let previous = -1;
i = 0;
while (i < bytes) {
    pos = vm.readU32(rows + i);
    if (!unique || previous < 0 || compare(previous, pos) != 0) {
        previous = pos;
        lines.row(data, pos, lines.endOfLine(data, pos));
    }
    i += 4;
}
return lines.flush();
