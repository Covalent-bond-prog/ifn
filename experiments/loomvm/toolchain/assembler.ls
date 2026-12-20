let code = 0;
let pc = 0;
let error = 0;
let line = 1;
let symbols = 0;
let pool = 0;
let buffer = 0;
let mnemonics = 0;
let chunk = 0;
let cursor = 0;
let pending = 0;
let trailing = 0;
let extra = 0;

fn fail() {
    if (error == 0) { error = line; }
    return error;
}

fn opSlot(key) {
    let i = key % 127;
    let entry = vm.readU32(mnemonics + 4*i);
    while (entry != 0 && (entry >> 6) != key) {
        i = (i+1) % 127;
        entry = vm.readU32(mnemonics + 4*i);
    }
    return mnemonics + 4*i;
}

fn install(names, first) {
    let op = first;
    let key = 0;
    let i = 0;
    let length = text.size(names);
    while (i <= length) {
        let c = text.byteAt(names, i);
        if (c <= 32) {
            vm.writeU32(opSlot(key), key*64 + op);
            op += 1;
            key = 0;
        } else { key = key*32 + c - 64; }
        i += 1;
    }
    return 0;
}

fn init() {
    if (code != 0) { vm.free(code-16); }
    pc = 0;
    error = 0;
    line = 1;
    pending = 0;
    trailing = 0;
    code = vm.alloc(176776) + 16;
    symbols = code + 122880;
    pool = symbols + 8192;
    buffer = pool + 40960;
    mnemonics = buffer + 4096;
    chunk = mnemonics + 512;
    install("NOP ADDI ADD SUB MUL DIV REM SLT SLTU AND OR XOR SHL SHR SAR", 0);
    install("LBU LHU LWU LD SB SH SW SD", 16);
    install("BEQ BNE JAL JALR", 32);
    install("SVC YIELD RUN WAIT HOST", 48);
    return 0;
}

fn emit(op, d, a, b) {
    if (pc >= 30720 || error != 0) { fail(); return -1; }
    vm.writeU32(code + pc*4, op + 256*d + 4096*a + 65536*(b & 65535));
    pc += 1;
    trailing = 0;
    return pc-1;
}

fn patch(index, target) {
    if (index < 0 || index >= pc || target < 0 || target >= 30720) { return fail(); }
    let p = code + 4*index;
    vm.writeU32(p, (vm.readU32(p) & 65535) + ((target-index-1) & 65535)*65536);
    return error;
}

fn symbol(start, n, create) {
    let i = 0;
    let h = 0;
    while (i < n) {
        h = (h*31 + vm.readU8(start+i)) % 2048;
        i += 1;
    }
    let probes = 0;
    while (probes < 2048) {
        let slot = symbols + 4*h;
        let p = vm.readU32(slot);
        if (p == 0) {
            if (create == 0) { return 0; }
            let next = pool + ((n+12)/4)*4;
            if (next > buffer) { fail(); return 0; }
            p = pool;
            pool = next;
            vm.writeU32(slot, p);
            vm.writeU32(p, 32768);
            vm.writeU32(p+4, line);
            i = 0;
            while (i < n) {
                vm.writeU8(p+8+i, vm.readU8(start+i));
                i += 1;
            }
            return p;
        }
        i = 0;
        while (i < n && vm.readU8(p+8+i) == vm.readU8(start+i)) { i += 1; }
        if (i == n && vm.readU8(p+8+i) == 0) { return p; }
        h = (h+1) % 2048;
        probes += 1;
    }
    if (create != 0) { fail(); }
    return 0;
}

fn lookup(name) {
    let n = text.size(name);
    if (n == 0 || n >= 4096) { return -1; }
    let i = 0;
    while (i < n) {
        vm.writeU8(buffer+i, text.byteAt(name, i));
        i += 1;
    }
    let p = symbol(buffer, n, 0);
    if (p == 0 || vm.readU32(p) >= 32768) { return -1; }
    return vm.readU32(p);
}

fn define(p) {
    if (p == 0) { return fail(); }
    let head = vm.readU32(p) - 32768;
    if (head < 0) { return fail(); }
    if (head > 0) { pending -= 1; }
    while (head > 0 && error == 0) {
        let index = head - 1;
        head = vm.readU32(code+4*index) >> 16;
        patch(index, pc);
    }
    trailing = line;
    vm.writeU32(p, pc);
    return error;
}

fn branch(p) {
    if (p == 0) { return 0; }
    let target = vm.readU32(p);
    if (target < 32768) { return target-pc-1; }
    if (target == 32768) { pending += 1; }
    vm.writeU32(p, 32768+pc+1);
    return target-32768;
}

fn skip() {
    let c = vm.readU8(cursor);
    while (c == 32 || c == 9) {
        cursor += 1;
        c = vm.readU8(cursor);
    }
    return c;
}

fn comma() {
    if (skip() != 44) { return fail(); }
    cursor += 1;
    return 0;
}

fn reg() {
    let c = skip();
    if (c != 82 && c != 114) { fail(); return 0; }
    cursor += 1;
    let r = vm.readU8(cursor)-48;
    if (r < 0 || r > 9) { fail(); return 0; }
    cursor += 1;
    c = vm.readU8(cursor)-48;
    if (r == 1 && c >= 0 && c <= 5) { cursor += 1; r = 10+c; }
    return r;
}

fn number(unsigned) {
    let sign = 1;
    let c = skip();
    if (c == 45 || c == 43) {
        if (c == 45) { sign = -1; }
        cursor += 1;
        c = vm.readU8(cursor);
    }
    if (c < 48 || c > 57) { fail(); return 0; }
    let n = 0;
    while (c >= 48 && c <= 57) {
        n = n*10 + c-48;
        if (n > 65535) { fail(); return 0; }
        cursor += 1;
        c = vm.readU8(cursor);
    }
    n = n*sign;
    if (unsigned == 1 && n < 0) { fail(); }
    if (unsigned == 0 && (n < -32768 || n > 32767)) { fail(); }
    return n;
}

fn word() {
    let start = cursor;
    let c = vm.readU8(cursor);
    while ((c >= 65 && c <= 90) || (c >= 97 && c <= 122) || c == 95 ||
           (cursor > start && c >= 48 && c <= 57)) {
        cursor += 1;
        c = vm.readU8(cursor);
    }
    return cursor-start;
}

fn opcode(start, n) {
    if (n > 5) { return -1; }
    let i = 0;
    let key = 0;
    while (i < n) {
        let c = vm.readU8(start+i);
        if (c >= 97) { c -= 32; }
        if (c < 65 || c > 90) { return -1; }
        key = key*32 + c-64;
        i += 1;
    }
    let entry = vm.readU32(opSlot(key));
    if (entry == 0) { return -1; }
    return entry % 64;
}

fn assemble() {
    cursor = buffer;
    if (skip() == 0) { return 0; }
    let start = cursor;
    let n = word();
    if (n == 0) { return fail(); }
    if (vm.readU8(cursor) == 58) {
        cursor += 1;
        if (skip() != 0) { return fail(); }
        return define(symbol(start, n, 1));
    }
    let sep = vm.readU8(cursor);
    if (sep != 0 && sep != 9 && sep != 32) { return fail(); }
    let op = opcode(start, n);
    if (op < 0) { return fail(); }
    let d = 0;
    let a = 0;
    let b = 0;
    if (op == 48 || op == 52) {
        b = number(1);
    } else if (op > 0 && op < 48) {
        d = reg();
        comma();
        if (op != 34) { a = reg(); comma(); }
        if (op >= 2 && op <= 14) { b = reg(); }
        else if (op >= 32 && op <= 34) {
            skip();
            start = cursor;
            n = word();
            if (n > 0) { b = branch(symbol(start, n, 1)); }
            else { b = number(0); }
        } else { b = number(0); }
    }
    if (skip() != 0) { return fail(); }
    emit(op, d, a, b);
    return error;
}

fn link(path) {
    let first = pc;
    let offset = 0;
    let n = 0;
    let cr = 0;
    let comment = 0;
    line = 1;
    while (error == 0) {
        let count = fs.read(path, offset, chunk, 120);
        if (count < 0) { return fail(); }
        let i = 0;
        while (i < count && error == 0) {
            let c = vm.readU8(chunk+i);
            i += 1;
            if (cr == 1 && c == 10) { cr = 0; continue; }
            cr = 0;
            if (c == 13 || c == 10) {
                if (c == 13) { cr = 1; }
                vm.writeU8(buffer+n, 0);
                assemble();
                n = 0;
                comment = 0;
                line += 1;
            } else if (comment == 0) {
                if (c == 47 && n > 0 && vm.readU8(buffer+n-1) == 47) {
                    n -= 1;
                    comment = 1;
                } else {
                    if (c == 0 || n >= 4095) { return fail(); }
                    vm.writeU8(buffer+n, c);
                    n += 1;
                }
            }
        }
        offset += count;
        if (count == 0) { break; }
    }
    if (error != 0) { return error; }
    vm.writeU8(buffer+n, 0);
    assemble();
    if (error != 0) { return error; }
    if (trailing != 0) { line = trailing; return fail(); }
    if (pc == first) { line = 1; return fail(); }
    if (pending != 0) {
        let i = symbols;
        let bad = 0;
        while (i < symbols+8192) {
            let p = vm.readU32(i);
            if (p != 0 && vm.readU32(p) >= 32768) {
                let ref = vm.readU32(p+4);
                if (bad == 0 || ref < bad) { bad = ref; }
            }
            i += 4;
        }
        if (bad != 0) { line = bad; fail(); }
    }
    return error;
}

fn cell(i) {
    if (i < 24576) { return symbols+2*i; }
    return extra+2*(i-24576);
}

fn getMark(i) {
    let p = cell(i);
    return vm.readU8(p) + vm.readU8(p+1)*256;
}

fn setMark(i, n) {
    let p = cell(i);
    vm.writeU8(p, n & 255);
    vm.writeU8(p+1, n >> 8);
    return 0;
}

fn visit(i, head) {
    if (i < 0 || i >= pc) { fail(); return head; }
    if (getMark(i) != 0) { return head; }
    setMark(i, head);
    return i+1;
}

fn destination(i, ins) {
    let offset = ins >> 16;
    if (offset >= 32768) { offset -= 65536; }
    return i+1+offset;
}

fn compact() {
    let head = visit(0, 65535);
    while (head != 65535 && error == 0) {
        let i = head-1;
        head = getMark(i);
        let ins = vm.readU32(code+4*i);
        let op = ins & 255;
        if (op >= 32 && op <= 34) {
            head = visit(destination(i, ins), head);
            if (op == 34 && (ins & 3840) == 0) { continue; }
        }
        if (ins == 48) { continue; }
        if (op == 35) {
            if (ins == 53283 || ins == 57379) { continue; }
            return 0;
        }
        head = visit(i+1, head);
    }
    if (error != 0) { return error; }

    let n = 0;
    let i = 0;
    while (i < pc) {
        if (getMark(i) != 0) {
            n += 1;
            setMark(i, n);
        }
        i += 1;
    }
    i = 0;
    while (i < pc) {
        let target = getMark(i);
        if (target != 0) {
            let ins = vm.readU32(code+4*i);
            let op = ins & 255;
            if (op >= 32 && op <= 34) {
                let offset = getMark(destination(i, ins)) - target - 1;
                ins = (ins & 65535) + (offset & 65535)*65536;
            }
            vm.writeU32(code+4*(target-1), ins);
        }
        i += 1;
    }
    pc = n;
    return 0;
}

fn prune() {
    if (error != 0 || pc <= 0 || pc > 30720) { return fail(); }
    let i = 0;
    while (i < pc*2 && i < 49152) {
        vm.writeU32(symbols+i, 0);
        i += 4;
    }
    if (pc > 24576) { extra = vm.alloc((pc-24576)*2); }
    let status = compact();
    if (extra != 0) { vm.free(extra); extra = 0; }
    return status;
}

fn save(path) {
    if (error != 0 || pc <= 0 || pc > 30720) { return fail(); }
    let p = code-16;
    vm.writeU32(p, 827151948);
    vm.writeU32(p+4, 1);
    vm.writeU32(p+8, pc*4);
    vm.writeU32(p+12, 0);
    let last = code+pc*4;
    let offset = 0;
    let n = 0;
    while (p < last) {
        let size = last-p;
        let bits = vm.readU8(p)*65536;
        if (size >= 2) { bits += vm.readU8(p+1)*256; }
        if (size >= 3) { bits += vm.readU8(p+2); }
        let shift = 18;
        let packed = 0;
        let scale = 1;
        while (shift >= 0) {
            let b = 61;
            if (size >= 3 || shift >= 12 || (size == 2 && shift == 6)) {
                b = text.byteAt("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/", (bits >> shift) & 63);
            }
            packed += scale*b;
            scale = scale*256;
            shift -= 6;
        }
        vm.writeU32(chunk+n, packed);
        n += 4;
        p += 3;
        if (n == 120 || p >= last) {
            if (fs.write(path, offset, chunk, n) != n) { fs.abort(path); return fail(); }
            offset += n;
            n = 0;
        }
    }
    if (fs.commit(path) != 0) { fs.abort(path); return fail(); }
    return 0;
}
