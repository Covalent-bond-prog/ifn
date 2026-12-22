import "std/process" as proc;
import "std/fs" as files;
import "std/lines" as lines;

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
        if (f == 99) { count = true; }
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

fn same(a, b, length) {
    let i = 0;
    while (i < length) {
        if (text.byteAt(data, a + i) != text.byteAt(data, b + i)) { return false; }
        i += 1;
    }
    return true;
}

let pos = 0;
while (pos < size) {
    let begin = pos;
    let end = lines.endOfLine(data, pos);
    let length = end - begin;
    let n = 1;
    pos = lines.nextLine(data, end);
    while (pos < size) {
        end = lines.endOfLine(data, pos);
        if (end - pos != length || !same(begin, pos, length)) { break; }
        n += 1;
        pos = lines.nextLine(data, end);
    }
    if (count) { lines.prefix(n, 32); }
    lines.row(data, begin, begin + length);
}
return lines.flush();
