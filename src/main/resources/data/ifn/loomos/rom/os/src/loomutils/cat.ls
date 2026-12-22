import "std/process" as proc;
import "std/fs" as files;
import "std/lines" as lines;

let numbered = false;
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
        if (f == 110) { numbered = true; }
        else { return 2; }
        j += 1;
    }
}

let line = 1;
let start = true;
let afterCR = false;
fn copy(data) {
    let size = text.size(data);
    if (size == 0) { return 0; }
    if (!numbered) { proc.write(data); return 0; }
    let pos = 0;
    while (pos < size) {
        let b = text.byteAt(data, pos);
        if (start && !(afterCR && b == 10)) {
            lines.prefix(line, 9);
            line += 1;
        }
        lines.put(b);
        start = b == 10 || b == 13;
        afterCR = b == 13;
        pos += 1;
    }
    return 0;
}

if (arg == argc) { copy(proc.stdin()); }
while (arg < argc) {
    let path = proc.argv(arg);
    if (path == "-") { copy(proc.stdin()); }
    else { copy(files.read(proc.resolve(path))); }
    arg += 1;
}
return lines.flush();
