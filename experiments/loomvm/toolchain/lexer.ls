let t = 0;
let start = 0;
let end = 0;
let line = 1;
let value = 0;
let error = 0;
let id = 0;
let base = 0;
let tail = 0;
let table = 0;
let words = 0;
let files = 0;

fn init() {
    if (base != 0) { vm.free(table); }
    table = vm.alloc(20480);
    if (base != 0) { vm.free(base); }
    base = vm.alloc(147456);
    tail = base;
    words = table + 16384;
    files = table + 20480;
    start = base;
    end = base;
    line = 1;
    t = 0;
    id = 0;
    error = 0;
    value = 0;
    return 0;
}

fn bad(number) {
    if (error == 0) { error = number; }
    t = 0;
    id = 0;
    return 0;
}

fn load(path) {
    if (error != 0 || files-4 < words) { return bad(1); }
    let p = tail;
    while (tail < base+147456) {
        let n = base+147456-tail;
        if (n > 120) { n = 120; }
        let count = fs.read(path, tail-p, tail, n);
        if (count < 0) { return bad(1); }
        if (count == 0) {
            vm.writeU8(tail, 0);
            files -= 4;
            vm.writeU32(files, tail);
            tail += 1;
            if (tail-p >= 4 && vm.readU8(p) == 239 && vm.readU8(p+1) == 187 && vm.readU8(p+2) == 191) {
                return p+3;
            }
            return p;
        }
        tail += count;
    }
    return bad(1);
}

fn find(p, n, hash) {
    let h = hash;
    let slots = 2048;
    while (slots > 0) {
        let slot = table + h*8;
        let other = vm.readU32(slot);
        if (other == 0) {
            vm.writeU32(slot, p);
            vm.writeU32(slot+4, n);
            return h+1;
        }
        if (vm.readU32(slot+4) == n) {
            let i = 0;
            while (i < n && vm.readU8(p+i) == vm.readU8(other+i)) { i += 1; }
            if (i == n) { return h+1; }
        }
        h = (h+1) & 2047;
        slots -= 1;
    }
    return bad(line);
}

fn intern(s) {
    let n = text.size(s);
    if (error != 0 || n == 0 || words+n > files) { return bad(line); }
    let i = 0;
    let h = 0;
    while (i < n) {
        let b = text.byteAt(s, i);
        vm.writeU8(words+i, b);
        h = (h*31+b) & 2047;
        i += 1;
    }
    let tag = find(words, n, h);
    if (tag != 0 && vm.readU32(table + 8*(tag-1)) == words) { words += n; }
    return tag;
}

fn is(s) {
    if (t != 3 || end-start != text.size(s)) { return 0; }
    let i = 0;
    while (i < end-start) {
        if (vm.readU8(start+i) != text.byteAt(s, i)) { return 0; }
        i += 1;
    }
    return 1;
}

fn newline(c) {
    if (c == 13 && vm.readU8(end) == 10) { end += 1; }
    line += 1;
    return 0;
}

fn skip() {
    while (error == 0) {
        let c = vm.readU8(end);
        if (c == 32 || c == 9 || c == 11 || c == 12) {
            end += 1;
        } else if (c == 10 || c == 13) {
            end += 1;
            newline(c);
        } else if (c == 47) {
            let second = vm.readU8(end+1);
            if (second == 47) {
                end += 2;
                c = vm.readU8(end);
                while (c != 0 && c != 10 && c != 13) {
                    end += 1;
                    c = vm.readU8(end);
                }
            } else if (second == 42) {
                let opening = line;
                end += 2;
                while (error == 0) {
                    c = vm.readU8(end);
                    if (c == 0) { return bad(opening); }
                    end += 1;
                    if (c == 42 && vm.readU8(end) == 47) { end += 1; break; }
                    if (c == 10 || c == 13) { newline(c); }
                }
            } else { return c; }
        } else { return c; }
    }
    return 0;
}

fn next() {
    t = 0;
    value = 0;
    id = 0;
    if (error != 0) { return 0; }
    let c = skip();
    start = end;
    if (c == 0) {
        let p = files;
        while (p < table+20480) {
            if (vm.readU32(p) == end) { return 0; }
            p += 4;
        }
        return bad(line);
    }
    end += 1;
    if (c >= 48 && c <= 57) {
        value = c-48;
        c = vm.readU8(end);
        while (c >= 48 && c <= 57) {
            let v = value*10 + c-48;
            if (v < 0 || v/10 != value) { t = 4; }
            value = v;
            end += 1;
            c = vm.readU8(end);
        }
        if (t == 0) { t = 1; }
    } else if (c == 34 || c == 39) {
        let quote = c;
        while (error == 0) {
            c = vm.readU8(end);
            if (c == quote) { end += 1; break; }
            if (c == 92) { end += 1; c = vm.readU8(end); }
            if (c == 0 || c == 10 || c == 13) { return bad(line); }
            end += 1;
        }
        t = 2;
    } else if ((c >= 65 && c <= 90) || (c >= 97 && c <= 122) || c == 95 || c == 36) {
        let h = c;
        c = vm.readU8(end);
        while ((c >= 65 && c <= 90) || (c >= 97 && c <= 122) || c == 95 || c == 36 ||
               (c >= 48 && c <= 57)) {
            h = (h*31+c) & 2047;
            end += 1;
            c = vm.readU8(end);
        }
        id = find(start, end-start, h);
        if (id == 0) { return 0; }
        t = 3;
    } else {
        if (c < 33 || c > 126) { return bad(line); }
        t = c;
        let b = vm.readU8(end);
        if ((b == 61 && (c == 33 || c == 42 || c == 43 || c == 45 || c == 47 || c == 60 || c == 61 || c == 62)) ||
            (b == c && (c == 38 || c == 43 || c == 45 || c == 60 || c == 62 || c == 124)) ||
            (b == 62 && (c == 45 || c == 61))) {
            t = c*256+b;
            end += 1;
            if (c == 62 && b == 62 && vm.readU8(end) == 62) { end += 1; t = 40000; }
            if ((c == 33 || c == 61) && b == 61 && vm.readU8(end) == 61) { end += 1; }
        }
    }
    return t;
}

fn reset(p, number) {
    if (p < base || p >= tail || number < 1) { return bad(1); }
    end = p;
    line = number;
    return next();
}
