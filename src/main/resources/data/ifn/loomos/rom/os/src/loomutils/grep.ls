import "std/process" as proc;
import "std/fs" as files;
import "std/lines" as lines;

let fold = false;
let numbered = false;
let invert = false;
let count = false;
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
        if (f == 105) { fold = true; }
        else if (f == 110) { numbered = true; }
        else if (f == 118) { invert = true; }
        else if (f == 99) { count = true; }
        else if (f != 70) { return 2; }
        j += 1;
    }
}
if (arg >= argc) { return 2; }
let pattern = proc.argv(arg);
arg += 1;
if (arg + 1 < argc) { return 2; }
let data = "";
if (arg == argc || proc.argv(arg) == "-") { data = proc.stdin(); }
else { data = files.read(proc.resolve(proc.argv(arg))); }
let size = text.size(data);

fn normalized(b) {
    if (fold && b >= 65 && b <= 90) { return b + 32; }
    return b;
}

let length = text.size(pattern);
let prefix = 0;
fn advance(matched, b) {
    let key = normalized(b);
    while (normalized(text.byteAt(pattern, matched)) != key) {
        if (matched == 0) { return 0; }
        matched = vm.readU32(prefix + 4 * (matched - 1));
    }
    return matched + 1;
}

if (length > 1 && length <= size) {
    prefix = vm.alloc(length * 4);
    vm.writeU32(prefix, 0);
    let n = 0;
    let i = 1;
    while (i < length) {
        n = advance(n, text.byteAt(pattern, i));
        vm.writeU32(prefix + 4 * i, n);
        i += 1;
    }
}

fn contains(pos, end) {
    if (length == 0) { return true; }
    if (end - pos < length) { return false; }
    let matched = 0;
    while (pos < end) {
        matched = advance(matched, text.byteAt(data, pos));
        if (matched == length) { return true; }
        pos += 1;
    }
    return false;
}

let line = 0;
let found = 0;
let pos = 0;
while (pos < size) {
    line += 1;
    let end = lines.endOfLine(data, pos);
    if (contains(pos, end) != invert) {
        found += 1;
        if (!count) {
            if (numbered) { lines.prefix(line, 58); }
            lines.row(data, pos, end);
        }
    }
    pos = lines.nextLine(data, end);
}
if (count) { print found; }
else { lines.flush(); }
if (found == 0) { return 1; }
return 0;
