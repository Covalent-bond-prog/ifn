import "std/process" as proc;
import "std/fs" as files;

let hidden = false;
let folders = false;
let full = false;

fn endOfName(names, pos) {
    let size = text.size(names);
    while (pos < size && text.byteAt(names, pos) != 10) { pos += 1; }
    return pos;
}

fn nextName(names, pos) {
    let size = text.size(names);
    while (pos < size) {
        if (hidden || text.byteAt(names, pos) != 46) {
            if (!folders || text.byteAt(names, endOfName(names, pos) - 1) == 47) { return pos; }
        }
        pos = endOfName(names, pos) + 1;
    }
    return size;
}

fn walk(path, indent, depth) {
    if (depth == 0) { return 0; }
    let names = files.entries(path);
    let size = text.size(names);
    if (size == 0) { return 0; }
    let buffer = vm.alloc(size);
    text.encode(names, buffer);
    let prefix = path;
    if (path != "/") { prefix += "/"; }
    let pos = nextName(names, 0);
    while (pos < size) {
        let end = endOfName(names, pos);
        let next = nextName(names, end + 1);
        let dir = text.byteAt(names, end - 1) == 47;
        if (dir) { end -= 1; }
        let name = text.decode(buffer + pos, end - pos);
        let branch = "├── ";
        let more = "│   ";
        if (next == size) {
            branch = "└── ";
            more = "    ";
        }
        let label = name;
        if (full) { label = prefix + name; }
        print indent + branch + label;
        if (dir && depth > 1) {
            let child = prefix + name;
            let mounted = true;
            if (child == "/data") {
                try { mounted = files.isDir(child); } catch (error) { mounted = false; }
            }
            if (mounted) { walk(child, indent + more, depth - 1); }
        }
        pos = next;
    }
    vm.free(buffer);
    return 0;
}

let depth = 16;
let path = proc.cwd();
let arg = 1;
let argc = proc.argc();
while (arg < argc) {
    let flags = proc.argv(arg);
    if (text.byteAt(flags, 0) != 45) { break; }
    arg += 1;
    if (flags == "--") { break; }
    if (flags == "-L") {
        if (arg >= argc) { return 2; }
        depth = text.number(proc.argv(arg));
        if (depth < 0 || depth > 16) { return 2; }
        arg += 1;
    } else {
        let j = 1;
        while (j < text.size(flags)) {
            let f = text.byteAt(flags, j);
            if (f == 97) { hidden = true; }
            else if (f == 100) { folders = true; }
            else if (f == 102) { full = true; }
            else { return 2; }
            j += 1;
        }
    }
}
if (arg + 1 < argc) { return 2; }
if (arg < argc) { path = proc.resolve(proc.argv(arg)); }
if (!files.isDir(path)) { return 1; }
print path;
return walk(path, "", depth);
