import "std/process" as proc;
import "std/fs" as files;

fn whitespace(data, i, b) {
    if (b < 128) { return (b >= 9 && b <= 13) || (b >= 28 && b <= 32); }
    if (b != 225 && b != 226 && b != 227) { return false; }
    let cp = (b - 224) * 4096 + (text.byteAt(data, i + 1) - 128) * 64 + text.byteAt(data, i + 2) - 128;
    if (cp >= 8192 && cp <= 8202) { return cp != 8199; }
    return cp == 5760 || cp == 8232 || cp == 8233 || cp == 8287 || cp == 12288;
}

let arg = 1;
let argc = proc.argc();
let lines = 0;
let words = 0;
let chars = 0;
let bytes = 0;
while (arg < argc) {
    let flags = proc.argv(arg);
    if (text.byteAt(flags, 0) != 45) { break; }
    arg += 1;
    if (flags == "--") { break; }
    let j = 1;
    while (j < text.size(flags)) {
        let f = text.byteAt(flags, j);
        if (f == 108) { lines = 1; }
        else if (f == 119) { words = 1; }
        else if (f == 109) { chars = 1; }
        else if (f == 99) { bytes = 1; }
        else { return 2; }
        j += 1;
    }
}
if (lines + words + chars + bytes == 0) { lines = 1; words = 1; bytes = 1; }
if (arg + 1 < argc) { return 2; }
let data = "";
if (arg == argc) { data = proc.stdin(); }
else { data = files.read(proc.resolve(proc.argv(arg))); }

let size = text.size(data);
let nl = 0;
let nw = 0;
let nc = 0;
let space = true;
let i = 0;
while (i < size && lines + words + chars > 0) {
    let b = text.byteAt(data, i);
    if (b == 10) { nl += 1; }
    if (b < 128 || b >= 192) {
        nc += 1;
        if (words == 1) {
            let gap = whitespace(data, i, b);
            if (space && !gap) { nw += 1; }
            space = gap;
        }
    }
    i += 1;
}
let result = "";
if (lines == 1) { result = text.decimal(nl); }
if (words == 1) {
    if (result != "") { result += " "; }
    result += text.decimal(nw);
}
if (chars == 1) {
    if (result != "") { result += " "; }
    result += text.decimal(nc);
}
if (bytes == 1) {
    if (result != "") { result += " "; }
    result += text.decimal(size);
}
print result;
return 0;
