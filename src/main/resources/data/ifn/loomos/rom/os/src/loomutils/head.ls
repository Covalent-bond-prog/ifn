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

let end = 0;
let i = 0;
let size = text.size(data);
while (i < size && count > 0) {
    let b = text.byteAt(data, i);
    if (b < 128 || b >= 192) { end += 1; }
    if (b >= 240) { end += 1; }
    if (b == 10) { count -= 1; }
    i += 1;
}
proc.write(text.slice(data, 0, end));
return 0;
