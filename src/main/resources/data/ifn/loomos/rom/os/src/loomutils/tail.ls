import "std/process" as proc;
import "std/fs" as files;

let count = 10;
let arg = 1;
let argc = proc.argc();
if (arg < argc && proc.argv(arg) == "-n") {
    if (arg + 1 >= argc) { return 2; }
    count = text.number(proc.argv(arg + 1));
    if (count < 0) { return 2; }
    arg += 2;
}
if (arg < argc && proc.argv(arg) == "--") { arg += 1; }
if (arg + 1 < argc) { return 2; }
let data = "";
if (arg == argc) { data = proc.stdin(); }
else { data = files.read(proc.resolve(proc.argv(arg))); }
if (count == 0) { return 0; }

let start = data.length;
let i = text.size(data) - 1;
if (text.byteAt(data, i) == 10) {
    start -= 1;
    i -= 1;
}
while (i >= 0) {
    let b = text.byteAt(data, i);
    if (b == 10) {
        count -= 1;
        if (count == 0) { break; }
    }
    if (b < 128 || b >= 192) { start -= 1; }
    if (b >= 240) { start -= 1; }
    i -= 1;
}
proc.write(text.slice(data, start, data.length));
return 0;
