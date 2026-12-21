import "assembler.ls" as asm;
import "lexer.ls" as lex;

let arena = 0;
let limit = 0;
let issue = 0;
let previous = 1;
let unit = 0;
let units = 0;
let scope = 0;
let boundary = 0;
let routine = 0;
let slots = 0;
let peak = 0;
let statics = 648;
let literals = 0;
let failures = 0;
let returns = 0;
let stops = 0;
let restart = -1;
let nesting = 0;
let primitive = 0;
let members = 0;
let constructorId = 0;
let thisId = 0;
let folder = "/data/";
let outputError = 0;
let reserved = 0;
let terminal = 0;
let indirect = 0;
let cleanBreak = 0;
let cleanNext = 0;
let protectLoop = 0;
let startFrame = 0;


fn fail() {
    if (issue == 0) {
        issue = lex.line;
        if (lex.error != 0) { issue = lex.error; }
        if (issue <= 0) { issue = 1; }
    }
    return 0;
}

fn reserve(n) {
    let p = arena;
    if (p+n > limit) { fail(); return limit; }
    arena += n;
    return p;
}

fn advance() {
    previous = lex.line;
    lex.next();
    if (lex.error != 0) { return fail(); }
    return 1;
}

fn take(c) {
    if (lex.t != c || issue != 0) { return 0; }
    return advance();
}

fn need(c) {
    if (take(c) == 0) { return fail(); }
    return 1;
}

fn semi() {
    if (take(59) == 0 && lex.t != 0 && lex.t != 125 && previous == lex.line) { return fail(); }
    return 1;
}

fn equal(actual, expected) {
    if (actual != expected) { return fail(); }
    return actual;
}

fn nameId() {
    if (lex.t != 3) { return fail(); }
    let name = lex.id;
    advance();
    return name;
}

fn binding() {
    if (lex.t != 3 || vm.readU8(reserved+lex.id) != 0) { return fail(); }
    return nameId();
}

fn word(s) {
    if (lex.is(s) == 0) { return 0; }
    return advance();
}

fn fix(at, n) {
    if (at < 0 || at >= asm.pc) { return fail(); }
    let p = asm.code + 4*at;
    vm.writeU32(p, (vm.readU32(p) & 65535) | ((n & 65535) << 16));
    return 0;
}

fn resolve(head, to) {
    while (head > 0 && issue == 0) {
        let at = head-1;
        head = vm.readU32(asm.code + 4*at) >> 16;
        asm.patch(at, to);
    }
    return 0;
}

fn jump(to) {
    return asm.emit(34,0,0,to-asm.pc-1);
}

fn imm(r, n) {
    if (n >= -32768 && n <= 32767) { return asm.emit(1,r,0,n); }
    let low = ((n+32768) & 65535)-32768;
    let high = n >> 16;
    if (low < 0) { high += 1; }
    imm(r,high);
    asm.emit(1,13,0,16);
    asm.emit(12,r,r,13);
    if (low != 0) { asm.emit(1,r,r,low); }
    return 0;
}

fn checkError() {
    failures = asm.emit(33,11,0,failures)+1;
    return 0;
}

fn guard(op, reg, err) {
    asm.emit(op,reg,0,2);
    imm(11,err);
    failures = asm.emit(34,0,0,failures)+1;
    return 0;
}

fn frame() {
    let pos = asm.emit(1,13,15,0);
    asm.emit(7,11,13,12);
    asm.emit(32,11,0,2);
    imm(11,4);
    if (routine == 0) { imm(1,-4); asm.emit(48,0,0,0); asm.patch(pos+2,asm.pc); }
    else { asm.emit(35,0,14,0); }
    asm.emit(1,15,13,0);
    asm.emit(23,14,15,0);
    return pos;
}

fn slot() {
    slots += 8;
    if (slots > 32752) { return fail(); }
    if (slots > peak) { peak = slots; }
    return slots;
}

fn stash() {
    let pos = slot();
    asm.emit(23,1,15,pos);
    return pos;
}

fn pop(r) {
    asm.emit(19,r,15,slots);
    slots -= 8;
    return 0;
}

fn data(n) {
    let p = statics;
    statics += (n+7) & -8;
    if (statics > 32760) { return fail(); }
    return p;
}

fn literal(s) {
    let n = text.size(s);
    if (n == 0) { imm(1,0); return 3; }
    let p = data(n+9)+8;
    let skip = asm.emit(34,0,0,0);
    asm.patch(literals,asm.pc);
    imm(1,n);
    asm.emit(22,1,0,p-8);
    imm(1,s.length);
    asm.emit(22,1,0,p-4);
    let i = 0;
    while (i < n) {
        let v = text.byteAt(s,i);
        if (i+1 < n) { v += 256*text.byteAt(s,i+1); }
        asm.emit(1,1,0,v);
        asm.emit(21,1,0,p+i);
        i += 2;
    }
    literals = asm.emit(34,0,0,0);
    asm.patch(skip,asm.pc);
    imm(1,p);
    return 3;
}

fn unquote() {
    let p = lex.start+1;
    let end = lex.end-1;
    let first = p;
    while (p < end && vm.readU8(p) != 92) { p += 1; }
    if (p == end) { return text.decode(first,end-first); }
    let out = reserve((end-first+3) & -4);
    let n = 0;
    p = first;
    while (p < end && issue == 0) {
        let c = vm.readU8(p);
        p += 1;
        if (c == 92) {
            c = vm.readU8(p);
            p += 1;
            if (c == 110) { c = 10; }
            else if (c == 114) { c = 13; }
            else if (c == 116) { c = 9; }
            else if (c == 98) { c = 8; }
            else if (c == 102) { c = 12; }
            else if (c == 115) { c = 32; }
            else if (c >= 48 && c <= 55) {
                c -= 48;
                let more = 1;
                if (c <= 3) { more = 2; }
                while (more > 0 && p < end && vm.readU8(p) >= 48 && vm.readU8(p) <= 55) {
                    c = c*8+vm.readU8(p)-48;
                    p += 1;
                    more -= 1;
                }
                if (c >= 128) { vm.writeU8(out+n,192 | (c >> 6)); n += 1; c = 128 | (c & 63); }
            } else if (c != 34 && c != 39 && c != 92) { fail(); }
        }
        vm.writeU8(out+n,c);
        n += 1;
    }
    return text.decode(out,n);
}

fn bind(dir, id, size) {
    if (dir == 0 || id == 0) { fail(); return limit; }
    let addr = dir+id*4;
    if (vm.readU32(addr) != 0) { fail(); return limit; }
    let p = reserve(size);
    vm.writeU32(addr,p);
    return p;
}

fn variable(id, ty, fixed) {
    let p = 0;
    if (routine == 0 && boundary == 0) {
        p = bind(unit,id,12);
        vm.writeU32(p+4,data(8));
        vm.writeU32(p+8,fixed*16);
    } else {
        let q = scope;
        while (q != boundary && q != 0) {
            if (vm.readU32(q+12) == id) { fail(); return limit; }
            q = vm.readU32(q+16);
        }
        p = reserve(20);
        vm.writeU32(p+4,slot());
        vm.writeU32(p+8,15+fixed*16);
        vm.writeU32(p+12,id);
        vm.writeU32(p+16,scope);
        scope = p;
    }
    vm.writeU32(p,ty);
    return p;
}

fn find(id) {
    let q = scope;
    while (q != 0) {
        if (vm.readU32(q+12) == id) { return q; }
        q = vm.readU32(q+16);
    }
    return vm.readU32(unit+4*id);
}

fn access(op, r, p) {
    return asm.emit(op,r,vm.readU32(p+8) & 15,vm.readU32(p+4));
}

fn register(owner, method, label, sig, result) {
    let at = members+4*lex.intern(method);
    let p = reserve(24);
    vm.writeU32(p,owner);
    vm.writeU32(p+4,asm.lookup(label)+1);
    vm.writeU32(p+8,sig);
    vm.writeU32(p+12,result);
    vm.writeU32(p+16,vm.readU32(at));
    vm.writeU32(at,p);
    return 0;
}

fn setup() {
    reserved = reserve(2052);
    vm.writeU8(reserved+lex.intern("if"),1);
    vm.writeU8(reserved+lex.intern("else"),1);
    vm.writeU8(reserved+lex.intern("for"),1);
    vm.writeU8(reserved+lex.intern("while"),1);
    vm.writeU8(reserved+lex.intern("function"),1);
    vm.writeU8(reserved+lex.intern("fn"),1);
    vm.writeU8(reserved+lex.intern("return"),1);
    vm.writeU8(reserved+lex.intern("let"),1);
    vm.writeU8(reserved+lex.intern("const"),1);
    vm.writeU8(reserved+lex.intern("var"),1);
    vm.writeU8(reserved+lex.intern("true"),1);
    vm.writeU8(reserved+lex.intern("false"),1);
    vm.writeU8(reserved+lex.intern("break"),1);
    vm.writeU8(reserved+lex.intern("continue"),1);
    vm.writeU8(reserved+lex.intern("null"),1);
    vm.writeU8(reserved+lex.intern("undefined"),1);
    vm.writeU8(reserved+lex.intern("new"),1);
    vm.writeU8(reserved+lex.intern("class"),1);
    vm.writeU8(reserved+lex.intern("import"),1);
    vm.writeU8(reserved+lex.intern("this"),1);
    vm.writeU8(reserved+lex.intern("throw"),1);
    vm.writeU8(reserved+lex.intern("try"),1);
    vm.writeU8(reserved+lex.intern("catch"),1);
    vm.writeU8(reserved+lex.intern("finally"),1);
    vm.writeU8(reserved+lex.intern("print"),1);
    vm.writeU8(reserved+lex.intern("yield"),1);
    vm.writeU8(reserved+lex.intern("exit"),1);
    vm.writeU8(reserved+lex.intern("readLine"),1);
    vm.writeU8(reserved+lex.intern("vm"),1);
    members = reserve(8200);
    primitive = reserve(8200);
    vm.writeU32(primitive+4*lex.intern("vm"),7);
    vm.writeU32(primitive+4*lex.intern("fs"),8);
    vm.writeU32(primitive+4*lex.intern("text"),9);
    vm.writeU32(primitive+4*lex.intern("vec"),10);
    vm.writeU32(primitive+4*lex.intern("map"),11);
    vm.writeU32(primitive+4*lex.intern("mpm"),12);
    return 0;
}

let linked = 0;
let installed = 0;
let effects = 0;

fn include(bit, path) {
    if ((linked & bit) != 0) { return 0; }
    let skip = asm.emit(34,0,0,0);
    if (asm.link(path) != 0) { return fail(); }
    asm.patch(skip,asm.pc);
    linked = linked | bit;
    return 0;
}

fn install(group) {
    let bit = 1 << group;
    if ((installed & bit) != 0) { return 0; }
    include(1,"/data/memory.asm");
    if (group == 9) {
        include(2,"/data/strings.asm");
        include(8,"/data/codec.asm");
    }
    if (group == 10) { include(4,"/data/collections.asm"); }
    if (group == 12) {
        register(12,"call","mpm_call0",3,3);
        register(12,"call","mpm_call1",33,3);
        register(12,"call","mpm_call2",333,3);
        register(12,"call","mpm_call3",3333,3);
        register(12,"call","mpm_call4",33333,3);
    }
    if (group == 7) {
        register(7,"alloc","vm_alloc",1,1);
        register(7,"alloc","vm_named",31,1);
        register(7,"address","vm_address",3,1);
        register(7,"free","vm_free",1,0);
        register(7,"readU8","vm_readU8",1,1);
        register(7,"readU32","vm_readU32",1,1);
        register(7,"writeU8","vm_writeU8",11,1);
        register(7,"writeU32","vm_writeU32",11,1);
    }
    if (group == 8) {
        register(8,"read","fs_read",3111,1);
        register(8,"write","fs_write",3111,1);
        register(8,"commit","fs_commit",3,1);
        register(8,"abort","fs_abort",3,1);
    }
    if (group == 9) {
        register(9,"size","text_size",3,1);
        register(9,"byteAt","text_byteAt",31,1);
        register(9,"decode","text_decode",11,3);
        register(9,"encode","text_encode",31,1);
        register(9,"concat","str_concat",33,3);
        register(9,"compare","str_compare",33,1);
        register(9,"slice","str_slice",311,3);
        register(9,"char","str_char",31,3);
        register(9,"code","str_code",31,1);
        register(9,"number","str_number",3,1);
        register(9,"decimal","str_decimal",1,3);
        register(9,"fromCodePoint","str_fromCodePoint",1,3);
    }
    if (group == 10) {
        register(10,"new","vec_new",1,5);
        register(11,"new","map_new",1,6);
        register(5,"push","vec_push",51,1);
        register(5,"pop","vec_pop",5,1);
        register(5,"get","vec_get",51,1);
        register(5,"set","vec_set",511,1);
        register(5,"free","vec_free",5,0);
        register(6,"get","map_get",63,1);
        register(6,"set","map_set",631,1);
        register(6,"has","map_has",63,2);
        register(6,"delete","map_delete",63,2);
        register(6,"free","map_free",6,0);
    }
    installed = installed | bit;
    return 0;
}

fn callAt(target) {
    if (target < 0) { return fail(); }
    asm.emit(34,14,0,target-asm.pc-1);
    checkError();
    return 0;
}

fn library(label) {
    if (text.byteAt(label,0) == 115) { include(2,"/data/strings.asm"); }
    else { install(10); }
    return callAt(asm.lookup(label));
}

fn builtin(owner, method, sig) {
    if (owner == 7 || owner == 8 || owner == 9 || owner == 12) { install(owner); }
    else { install(10); }
    let p = vm.readU32(members+method*4);
    while (p != 0) {
        if (vm.readU32(p) == owner && vm.readU32(p+8) == sig) {
            callAt(vm.readU32(p+4)-1);
            return vm.readU32(p+12);
        }
        p = vm.readU32(p+16);
    }
    return fail();
}

fn specialize(p, count) {
    let savedPos = lex.start;
    let savedLine = lex.line;
    let last = previous;
    let oldUnit = unit;
    let oldScope = scope;
    let oldBound = boundary;
    let oldRoutine = routine;
    let oldPeak = peak;
    let oldSlots = slots;
    let oldFailures = failures;
    let oldReturns = returns;
    let oldStops = stops;
    let oldRestart = restart;
    let oldTerminal = terminal;
    let oldProtect = protectLoop;
    protectLoop = 0;
    let bypass = asm.emit(34,0,0,0);
    vm.writeU32(p+4,asm.pc);
    vm.writeU32(p+24,count+1);
    unit = vm.readU32(p+8);
    lex.reset(vm.readU32(p+12),vm.readU32(p+16));
    scope = 0;
    boundary = 0;
    routine = p;
    slots = 0;
    peak = 0;
    failures = 0;
    returns = 0;
    stops = 0;
    restart = -1;
    let at = frame();
    let arg = 0;
    if (vm.readU32(p+64) != 0) {
        access(23,1,variable(thisId,vm.readU32(p+28),1));
        arg = 1;
    }
    let parens = take(40);
    if (lex.t != 41) {
        while (issue == 0) {
            if (arg >= count) { fail(); break; }
            let id = binding();
            let param = variable(id,vm.readU32(p+28+4*arg),0);
            arg += 1;
            access(23,arg,param);
            if (take(58) != 0) { nameId(); }
            if (take(44) == 0) { break; }
        }
    }
    equal(arg,count);
    if (parens != 0) { need(41); }
    if (take(11582) != 0) { nameId(); }
    if (take(15678) != 0 && lex.t != 123) { vm.writeU32(p+20,expression(1)); }
    else {
        block();
        if (terminal == 0 && vm.readU32(p+20) != 0 && vm.readU32(p+64) != constructorId) { fail(); }
        imm(1,0);
    }
    terminal = oldTerminal;
    resolve(returns,asm.pc);
    if (vm.readU32(p+64) == constructorId) { asm.emit(19,1,15,8); vm.writeU32(p+20,vm.readU32(p+28)); }
    imm(11,0);
    resolve(failures,asm.pc);
    asm.emit(19,14,15,0);
    asm.emit(1,15,15,peak+8);
    asm.emit(35,0,14,0);
    fix(at,-peak-8);
    asm.patch(bypass,asm.pc);
    routine = oldRoutine;
    scope = oldScope;
    boundary = oldBound;
    unit = oldUnit;
    peak = oldPeak;
    slots = oldSlots;
    failures = oldFailures;
    returns = oldReturns;
    stops = oldStops;
    restart = oldRestart;
    protectLoop = oldProtect;
    lex.reset(savedPos,savedLine);
    previous = last;
    return 0;
}

fn invoke(p, owner, method) {
    if (owner != 9) { effects += 1; }
    need(40);
    let count = 0;
    let sig = 0;
    if (owner != 0 && (owner == 5 || owner == 6 || p != 0)) {
        stash();
        count = 1;
        sig = owner;
        if (p != 0) { vm.writeU32(p+28,owner); }
    }
    if (lex.t != 41) {
        while (issue == 0) {
            let ty = expression(1);
            if (owner == 9 && wide(ty) != 0 && method == lex.intern("decimal")) {
                need(41);
                return 3;
            }
            if (ty == 0 || count >= 9) { return fail(); }
            if (p != 0) {
                let a = p+28+count*4;
                if (vm.readU32(a) == 0) { vm.writeU32(a,ty); }
                else { equal(vm.readU32(a),ty); }
            }
            sig = sig*10+ty;
            count += 1;
            if (take(44) == 0) { break; }
            stash();
        }
    }
    need(41);
    if (issue != 0) { return 0; }
    if (count > 1) {
        asm.emit(1,count,1,0);
        let i = count-1;
        while (i > 0) { pop(i); i -= 1; }
    } else if (owner == 5 || owner == 6 || (owner != 0 && p != 0)) { pop(1); }
    if (p == 0) { return builtin(owner,method,sig); }
    if (vm.readU32(p+4) == 0) { specialize(p,count); }
    equal(vm.readU32(p+24),count+1);
    callAt(vm.readU32(p+4));
    let result = vm.readU32(p+20);
    if (result == 0) { return 1; }
    return result;
}

fn priority(op) {
    if (op == 61 || op == 11069 || op == 11581 || op == 10813 || op == 12093) { return 1; }
    if (op == 31868) { return 2; }
    if (op == 9766) { return 3; }
    if (op == 124) { return 4; }
    if (op == 94) { return 5; }
    if (op == 38) { return 6; }
    if (op == 15677 || op == 8509) { return 7; }
    if (op == 60 || op == 62 || op == 15421 || op == 15933) { return 8; }
    if (op == 15420 || op == 15934 || op == 40000) { return 9; }
    if (op == 43 || op == 45) { return 10; }
    if (op == 42 || op == 47 || op == 37) { return 11; }
    return 0;
}

fn invert() {
    imm(13,1);
    asm.emit(8,1,1,13);
    return 2;
}

fn message(code, label) {
    imm(2,code);
    let skip = asm.emit(33,1,2,0);
    literal(label);
    let out = asm.emit(34,0,0,0);
    asm.patch(skip,asm.pc);
    return out;
}

fn errorText() {
    let a = message(1,"E_OOB");
    let b = message(2,"E_RANGE");
    let c = message(3,"E_ADDRESS");
    let d = message(4,"E_NO_MEMORY");
    let e = message(5,"E_DIV_ZERO");
    literal("E_ALLOC");
    asm.patch(a,asm.pc);
    asm.patch(b,asm.pc);
    asm.patch(c,asm.pc);
    asm.patch(d,asm.pc);
    asm.patch(e,asm.pc);
    return 3;
}

fn wideType(id) {
    if (id == lex.intern("bigint")) { return 13; }
    if (id == lex.intern("ubigint")) { return 14; }
    if (id == lex.intern("i128")) { return 15; }
    if (id == lex.intern("u128")) { return 16; }
    return fail();
}

fn wide(ty) {
    if (ty >= 13 && ty <= 16) { return 1; }
    return 0;
}

fn wideName(ty) {
    if (ty == 13) { return "std/io.bigint"; }
    if (ty == 14) { return "std/io.ubigint"; }
    if (ty == 15) { return "std/io.i128"; }
    return "std/io.u128";
}

fn asString(ty) {
    if (wide(ty) != 0) { return 3; }
    if (ty == 4) { return errorText(); }
    if (ty == 1) { library("str_decimal"); }
    else if (ty == 2) {
        let no = asm.emit(32,1,0,0);
        literal("true");
        let end = asm.emit(34,0,0,0);
        asm.patch(no,asm.pc);
        literal("false");
        asm.patch(end,asm.pc);
    } else if (ty != 3) { return fail(); }
    return 3;
}

fn wideValue(ty) {
    let start = lex.start;
    let line = lex.line;
    let minus = take(45);
    if (lex.t == 4) {
        let digits = text.decode(lex.start,lex.end-lex.start);
        if (minus != 0) { digits = "-" + digits; }
        literal(digits);
        advance();
    } else {
        if (minus != 0) { lex.reset(start,line); }
        let arg = expression(1);
        if (arg != 1 && arg != 3 && wide(arg) == 0) { return fail(); }
        asString(arg);
    }
    asm.emit(1,2,1,0);
    literal(wideName(ty));
    install(12);
    callAt(asm.lookup("mpm_call1"));
    ref = 0;
    return ty;
}

fn combine(op, a, b) {
    if (a == 4 && b == 3) {
        stash();
        asm.emit(19,1,15,slots-8);
        errorText();
        asm.emit(23,1,15,slots-8);
        pop(1);
        a = 3;
    }
    if (op == 43 && (a == 3 || b == 3)) {
        asString(b);
        if (a != 3) {
            stash();
            asm.emit(19,1,15,slots-8);
            asString(a);
            pop(2);
            slots -= 8;
        } else { asm.emit(1,2,1,0); pop(1); }
        library("str_concat");
        return 3;
    }
    let level = priority(op);
    if (wide(a) != 0 || wide(b) != 0) {
        if (a != b && a != 1 && b != 1) { return fail(); }
        let ty = a;
        if (a == 1) { ty = b; }
        asString(b);
        if (a == 1) {
            stash();
            asm.emit(19,1,15,slots-8);
            asString(a);
            pop(3);
            slots -= 8;
            asm.emit(1,2,1,0);
        } else { asm.emit(1,3,1,0); pop(2); }
        let suffix = "cmp";
        if (level != 7 && level != 8) {
            if (level != 10 && level != 11) { return fail(); }
            suffix = text.fromCodePoint(op);
        }
        literal(wideName(ty) + "." + suffix);
        install(12);
        callAt(asm.lookup("mpm_call2"));
        if (level > 8) { return ty; }
        library("str_number");
        imm(2,0);
        a = 1;
    } else {
        asm.emit(1,2,1,0);
        pop(1);
        equal(a,b);
    }
    if (a == 3) {
        if (level != 7 && level != 8) { return fail(); }
        library("str_compare");
        imm(2,0);
    }
    if (level == 7) {
        asm.emit(11,1,1,2);
        if (op == 15677) { return invert(); }
        asm.emit(8,1,0,1);
        return 2;
    }
    if (level == 8) {
        if (a != 1 && a != 3) { return fail(); }
        if (op == 62 || op == 15421) { asm.emit(7,1,2,1); }
        else { asm.emit(7,1,1,2); }
        if (op > 255) { invert(); }
        return 2;
    }
    equal(a,1);
    let opcode = 0;
    if (op == 43) { opcode = 2; }
    else if (op == 45) { opcode = 3; }
    else if (op == 42) { opcode = 4; }
    else if (op == 47) { opcode = 5; guard(33,2,5); }
    else if (op == 37) { opcode = 6; guard(33,2,5); }
    else if (op == 38) { opcode = 9; }
    else if (op == 124) { opcode = 10; }
    else if (op == 94) { opcode = 11; }
    else if (op == 15420) { opcode = 12; }
    else if (op == 40000) { opcode = 13; }
    else if (op == 15934) { opcode = 14; }
    else { return fail(); }
    asm.emit(opcode,1,1,2);
    return 1;
}

let ref = 0;
let trueId = 0;
let falseId = 0;
let lengthId = 0;

fn field(shape, id) {
    let p = vm.readU32(shape+4);
    while (p != 0) {
        if (vm.readU32(p+64) == id) { return p; }
        p = vm.readU32(p+68);
    }
    return 0;
}

fn addField(shape, id, ty) {
    let p = reserve(72);
    let n = vm.readU32(shape);
    vm.writeU32(p,ty);
    vm.writeU32(p+4,8*n);
    vm.writeU32(p+8,2);
    vm.writeU32(p+64,id);
    vm.writeU32(p+68,vm.readU32(shape+4));
    vm.writeU32(shape+4,p);
    vm.writeU32(shape,n+1);
    return p;
}

fn klass() {
    let p = bind(unit,binding(),8);
    let shape = reserve(8);
    vm.writeU32(p,12);
    vm.writeU32(p+4,shape);
    need(123);
    while (lex.t == 3 && issue == 0) { defineFunction(binding(),shape); }
    return need(125);
}

fn allocate() {
    let at = asm.emit(1,13,12,0);
    asm.emit(8,14,15,13);
    guard(32,14,4);
    asm.emit(1,1,12,0);
    asm.emit(1,12,13,0);
    return at;
}

fn sized(at, n) {
    if (n > 4095) { return fail(); }
    if (n == 0) { n = 1; }
    return fix(at,n*8);
}

fn aggregate(array) {
    let ty = 0;
    if (array == 0) { ty = reserve(8); }
    let at = allocate();
    let n = 0;
    let last = 125;
    if (array != 0) { last = 93; }
    advance();
    stash();
    if (lex.t != last) {
        while (issue == 0) {
            let id = 0;
            if (array == 0) {
                if (lex.t == 2) { id = lex.intern(unquote()); advance(); }
                else { id = nameId(); }
                need(58);
                if (field(ty,id) != 0) { return fail(); }
            }
            let item = expression(1);
            if (item == 0) { return fail(); }
            if (array == 0) { addField(ty,id,item); }
            else if (ty == 0) { ty = item; }
            else { equal(ty,item); }
            asm.emit(19,2,15,slots);
            asm.emit(23,1,2,8*(n+array));
            n += 1;
            if (take(44) == 0) { break; }
        }
    }
    need(last);
    pop(1);
    sized(at,n+array);
    ref = 0;
    if (array != 0) {
        imm(13,n);
        asm.emit(23,13,1,0);
        if (ty == 0) { ty = 1; }
        return ty+1048576;
    }
    return ty;
}

fn atom() {
    if (lex.t == 91) { return aggregate(1); }
    if (lex.t == 123) { return aggregate(0); }
    if (lex.t == 1) {
        imm(1,lex.value);
        advance();
        return 1;
    }
    if (lex.t == 2) {
        literal(unquote());
        advance();
        return 3;
    }
    if (take(40) != 0) {
        let valueType = expression(1);
        need(41);
        return valueType;
    }
    let op = lex.t;
    if (op == 45 || op == 33 || op == 126) {
        advance();
        let ty = expression(12);
        ref = 0;
        if (op == 33) { truth(ty,1); return invert(); }
        equal(ty,1);
        if (op == 45) { asm.emit(3,1,0,1); }
        else { imm(13,-1); asm.emit(11,1,1,13); }
        return 1;
    }
    let construct = word("new");
    let id = nameId();
    if (id == trueId) { imm(1,1); return 2; }
    if (id == falseId) { imm(1,0); return 2; }
    let p = find(id);
    if (p == 0) {
        if (id == lex.intern("io")) {
            need(46);
            let ty = wideType(nameId());
            need(40);
            wideValue(ty);
            need(41);
            return ty;
        }
        let owner = vm.readU32(primitive+id*4);
        if (owner == 0 || take(46) == 0) { return fail(); }
        let built = invoke(0,owner,nameId());
        ref = 0;
        return built;
    }
    let imported = 0;
    if (vm.readU32(p) == 11) {
        need(46);
        p = vm.readU32(vm.readU32(p+4)+4*nameId());
        if (p == 0) { return fail(); }
        imported = 1;
    }
    if (construct != 0) {
        if (vm.readU32(p) != 12) { return fail(); }
        let shape = vm.readU32(p+4);
        let ctor = field(shape,constructorId);
        let at = allocate();
        if (ctor != 0) { invoke(ctor,shape,0); }
        else { need(40); need(41); }
        sized(at,vm.readU32(shape));
        ref = 0;
        return shape;
    }
    if (vm.readU32(p) == 10) {
        let result = invoke(p,0,0);
        ref = 0;
        return result;
    }
    if (vm.readU32(p) >= 10 && vm.readU32(p) <= 12) { return fail(); }
    if (imported == 0 && vm.readU32(p+8) < 16) { ref = p; }
    access(19,1,p);
    return vm.readU32(p);
}

fn expression(minimum) {
    if (issue != 0 || nesting > 512) { return fail(); }
    nesting += 1;
    ref = 0;
    let ty = atom();
    while (issue == 0) {
        let op = lex.t;
        if (op == 11051 || op == 11565) {
            if (ref == 0 || ty != 1) { return fail(); }
            advance();
            let delta = 1;
            if (op == 11565) { delta = -1; }
            asm.emit(1,13,1,delta);
            access(23,13,ref);
        } else if (take(91) != 0) {
            stash();
            equal(expression(1),1);
            need(93);
            if (ty == 3) {
                asm.emit(1,2,1,0);
                pop(1);
                library("str_char");
            } else {
                if (ty < 1048576) { return fail(); }
                ty -= 1048576;
                pop(2);
                asm.emit(19,13,2,0);
                asm.emit(8,13,1,13);
                guard(33,13,1);
                imm(13,3);
                asm.emit(12,1,1,13);
                asm.emit(2,2,2,1);
                ref = indirect;
                access(19,1,ref);
                continue;
            }
        } else if (take(46) != 0) {
            let method = nameId();
            if (ty >= 640 && ty < 1048576) {
                let f = field(ty,method);
                if (f == 0 && lex.t == 61 && routine != 0 && vm.readU32(routine+64) == constructorId) {
                    f = addField(ty,method,0);
                }
                if (f == 0) { return fail(); }
                if (vm.readU32(f) == 10) {
                    if (method == constructorId) { return fail(); }
                    ty = invoke(f,ty,method);
                } else {
                    ref = f;
                    ty = vm.readU32(f);
                    asm.emit(1,2,1,0);
                    if (ty != 0) { access(19,1,ref); }
                    continue;
                }
            } else if (method == lengthId) {
                if (ty == 3) { asm.emit(32,1,0,1); asm.emit(18,1,1,-4); }
                else if (ty >= 1048576) { asm.emit(19,1,1,0); }
                else if (ty == 5) { library("vec_length"); }
                else if (ty == 6) { library("map_length"); }
                else { return fail(); }
                ty = 1;
            } else if (ty == 5 || ty == 6) { ty = invoke(0,ty,method); }
            else { return fail(); }
        } else {
            let level = priority(op);
            if (level < minimum) { break; }
            advance();
            let place = ref;
            if (level == 1) {
                if (place == 0) { return fail(); }
                effects += 1;
                let indexed = vm.readU32(place+8);
                if (indexed == 2) { asm.emit(23,2,15,slot()); }
                if (op != 61) { stash(); }
                let rhs = expression(1);
                if (op != 61) { rhs = combine(op >> 8,ty,rhs); }
                if (ty == 0 && indexed == 2) { ty = rhs; vm.writeU32(place,ty); }
                equal(ty,rhs);
                if (indexed == 2) { pop(2); }
                access(23,1,place);
            } else if (level == 2 || level == 3) {
                let test = truth(ty,13);
                let end = asm.emit(35-level,test,0,0);
                equal(ty,expression(level+1));
                asm.patch(end,asm.pc);
            } else {
                stash();
                ty = combine(op,ty,expression(level+1));
            }
        }
        ref = 0;
    }
    nesting -= 1;
    return ty;
}

fn block() {
    need(123);
    let oldScope = scope;
    let oldBound = boundary;
    let oldSlots = slots;
    boundary = scope;
    if (boundary == 0) { boundary = -1; }
    let exits = 0;
    while (lex.t != 125 && lex.t != 0 && issue == 0) {
        statement(0);
        exits = exits | terminal;
    }
    terminal = exits;
    need(125);
    scope = oldScope;
    boundary = oldBound;
    slots = oldSlots;
    return 0;
}

fn defineFunction(id, shape) {
    let p = 0;
    if (shape == 0) { p = bind(unit,id,68); }
    else {
        if (field(shape,id) != 0) { return fail(); }
        p = reserve(72);
        vm.writeU32(p+64,id);
        vm.writeU32(p+68,vm.readU32(shape+4));
        vm.writeU32(shape+4,p);
    }
    vm.writeU32(p,10);
    vm.writeU32(p+8,unit);
    vm.writeU32(p+12,lex.start);
    vm.writeU32(p+16,lex.line);
    if (take(40) != 0) {
        while (issue == 0 && lex.t != 41) {
            binding();
            if (take(58) != 0) { nameId(); }
            if (take(44) == 0) { break; }
        }
        need(41);
        if (take(11582) != 0) { nameId(); }
    } else { binding(); }
    if (take(15678) != 0 && lex.t != 123) {
        while (issue == 0 && lex.t != 0 && lex.t != 59) { advance(); }
        semi();
        return 0;
    }
    need(123);
    let depth = 1;
    while (depth > 0 && issue == 0) {
        if (lex.t == 0) { return fail(); }
        if (lex.t == 123) { depth += 1; }
        if (lex.t == 125) { depth -= 1; }
        advance();
    }
    return 0;
}

fn arrow() {
    if (lex.t != 40 && lex.t != 3) { return 0; }
    let pos = lex.start;
    let number = lex.line;
    if (lex.t == 40) {
        while (lex.t != 0 && lex.t != 41 && lex.error == 0) { lex.next(); }
    }
    lex.next();
    let result = lex.t;
    lex.reset(pos,number);
    if (result == 15678) { return 1; }
    return 0;
}

fn declaration(top) {
    let fixed = lex.is("const");
    advance();
    let id = binding();
    if (take(58) != 0) {
        let kind = wideType(nameId());
        need(61);
        wideValue(kind);
        access(23,1,variable(id,kind,fixed));
        return semi();
    }
    need(61);
    if (top != 0 && fixed != 0 && arrow() != 0) { return defineFunction(id,0); }
    let ty = expression(1);
    if (ty == 0 || issue != 0) { return fail(); }
    access(23,1,variable(id,ty,fixed));
    return semi();
}

fn truth(ty, reg) {
    if (wide(ty) == 0) { return 1; }
    asm.emit(16,reg,1,0);
    asm.emit(1,reg,reg,-48);
    return reg;
}

fn condition() {
    need(40);
    truth(expression(1),1);
    need(41);
    return asm.emit(32,1,0,0);
}

fn iteration(isFor) {
    let oldScope = scope;
    let oldBound = boundary;
    let oldSlots = slots;
    let outer = stops;
    let next = restart;
    stops = 0;
    boundary = scope;
    if (boundary == 0) { boundary = -1; }
    need(40);
    let parentLoop = protectLoop;
    protectLoop = 0;
    let each = 0;
    if (isFor != 0) {
        if (lex.is("let") != 0 || lex.is("const") != 0) {
            let fixed = lex.is("const");
            advance();
            let id = binding();
            if (word("of") != 0) {
                let ty = expression(1);
                if (ty < 1048576) { return fail(); }
                each = variable(id,ty-1048576,fixed);
                asm.emit(19,2,1,0);
                asm.emit(1,1,1,8);
                stash();
                imm(13,3);
                asm.emit(12,2,2,13);
                asm.emit(2,2,1,2);
                asm.emit(23,2,15,slot());
            } else {
                need(61);
                let item = expression(1);
                access(23,1,variable(id,item,fixed));
                need(59);
            }
        }
        else if (take(59) == 0) { expression(1); need(59); }
    }
    let test = asm.pc;
    if (each != 0) {
        asm.emit(19,1,15,slots-8);
        asm.emit(19,2,15,slots);
        stops = asm.emit(32,1,2,0)+1;
        asm.emit(19,2,1,0);
        access(23,2,each);
        asm.emit(1,1,1,8);
        asm.emit(23,1,15,slots-8);
    } else if (lex.t != 59) {
        truth(expression(1),1);
        stops = asm.emit(32,1,0,0)+1;
    }
    restart = test;
    if (isFor != 0 && each == 0) {
        need(59);
        let body = asm.emit(34,0,0,0);
        restart = asm.pc;
        if (lex.t != 41) { expression(1); }
        jump(test);
        asm.patch(body,asm.pc);
    }
    need(41);
    scoped();
    terminal = 0;
    jump(restart);
    resolve(stops,asm.pc);
    stops = outer;
    restart = next;
    protectLoop = parentLoop;
    scope = oldScope;
    boundary = oldBound;
    slots = oldSlots;
    return 0;
}

fn transfer(kind) {
    if (kind == 1) { failures = asm.emit(34,0,0,failures)+1; }
    else if (kind == 2) { returns = asm.emit(34,0,0,returns)+1; }
    else if (restart < 0) { return fail(); }
    else if (kind == 3) {
        if (protectLoop != 0) { cleanBreak = asm.emit(34,0,0,cleanBreak)+1; }
        else { stops = asm.emit(34,0,0,stops)+1; }
    } else if (protectLoop != 0) { cleanNext = asm.emit(34,0,0,cleanNext)+1; }
    else { jump(restart); }
    return 0;
}

fn route(head, tag, join) {
    if (head == 0) { return join; }
    resolve(head,asm.pc);
    if (tag == 1) { asm.emit(1,1,11,0); imm(11,0); }
    imm(13,tag);
    return asm.emit(34,0,0,join)+1;
}

fn resume(head, tag) {
    if (head == 0) { return 0; }
    imm(14,tag);
    let other = asm.emit(33,13,14,0);
    if (tag == 1) { asm.emit(1,11,1,0); }
    transfer(tag);
    asm.patch(other,asm.pc);
    return 0;
}

fn attempt() {
    let parent = failures;
    let done = returns;
    let stop = cleanBreak;
    let next = cleanNext;
    let outer = protectLoop;
    failures = 0;
    returns = 0;
    cleanBreak = 0;
    cleanNext = 0;
    protectLoop = 1;
    block();
    let exits = terminal;
    let normal = asm.emit(34,0,0,0)+1;
    let caught = word("catch");
    if (caught != 0) {
        resolve(failures,asm.pc);
        failures = 0;
        need(40);
        let saved = scope;
        let bound = boundary;
        boundary = -1;
        access(23,11,variable(binding(),4,1));
        imm(11,0);
        need(41);
        block();
        exits = exits & terminal;
        scope = saved;
        boundary = bound;
        slots -= 8;
        normal = asm.emit(34,0,0,normal)+1;
    }
    let err = failures;
    let ret = returns;
    let brk = cleanBreak;
    let cont = cleanNext;
    failures = parent;
    returns = done;
    cleanBreak = stop;
    cleanNext = next;
    protectLoop = outer;
    if (word("finally") != 0) {
        let join = route(err,1,0);
        join = route(ret,2,join);
        join = route(brk,3,join);
        join = route(cont,4,join);
        resolve(normal,asm.pc);
        imm(13,0);
        resolve(join,asm.pc);
        stash();
        asm.emit(23,13,15,slot());
        block();
        exits = exits | terminal;
        pop(13);
        pop(1);
        resume(err,1);
        resume(ret,2);
        resume(brk,3);
        resume(cont,4);
    } else {
        if (caught == 0) { return fail(); }
        if (err != 0) { resolve(err,asm.pc); transfer(1); }
        if (ret != 0) { resolve(ret,asm.pc); transfer(2); }
        if (brk != 0) { resolve(brk,asm.pc); transfer(3); }
        if (cont != 0) { resolve(cont,asm.pc); transfer(4); }
        resolve(normal,asm.pc);
    }
    terminal = exits;
    return 0;
}

fn echo() {
    need(40);
    need(41);
    let buf = data(120);
    imm(1,buf);
    imm(2,119);
    asm.emit(48,0,0,2);
    imm(3,10);
    asm.emit(20,3,1,buf);
    asm.emit(1,2,1,1);
    imm(1,buf);
    asm.emit(48,0,0,1);
    return semi();
}

fn scoped() {
    let saved = scope;
    let bound = boundary;
    let before = slots;
    boundary = scope;
    if (boundary == 0) { boundary = -1; }
    statement(0);
    scope = saved;
    boundary = bound;
    slots = before;
    return 0;
}

fn industrial(op) {
    let count = 2;
    if (op != 3) {
        if (op == 2 || word("me") != 0) { literal("me"); }
        else { equal(expression(1),3); }
        stash();
        if (op == 1 && word("to") == 0) { return fail(); }
        if (word("me") == 0) { equal(expression(1),3); }
        else { literal("me"); }
        stash();
        if (word("with") == 0) { return fail(); }
        count = 4;
    }
    equal(expression(1),3);
    stash();
    if (word("x") == 0) { return fail(); }
    let quantity = expression(1);
    if (quantity != 1 && wide(quantity) == 0) { return fail(); }
    asString(quantity);
    stash();
    if (word("timeout") != 0) { equal(expression(1),1); asString(1); }
    else { literal("200"); }
    let saved = slot();
    asm.emit(23,1,15,saved);
    slots -= 8;
    let i = count+1;
    while (i >= 2) { pop(i); i -= 1; }
    install(12);
    if (count == 2) { literal("std/io.craft"); callAt(asm.lookup("mpm_call2")); }
    else { literal("std/io.move"); callAt(asm.lookup("mpm_call4")); }
    let again = asm.pc;
    literal("std/io.poll");
    asm.emit(19,2,15,saved);
    callAt(asm.lookup("mpm_call1"));
    asm.emit(33,1,0,2);
    asm.emit(49,0,0,0);
    asm.emit(34,0,0,again-asm.pc-1);
    return semi();
}

fn statement(top) {
    terminal = 0;
    if (issue != 0 || asm.error != 0) { return fail(); }
    if (take(59) != 0) { return 0; }
    if (lex.t == 123) { return block(); }
    if (lex.is("let") != 0 || lex.is("const") != 0) { return declaration(top); }
    if (lex.is("io") != 0 || lex.is("supply") != 0 || lex.is("craft") != 0) {
        let start = lex.start;
        let line = lex.line;
        let op = 1;
        if (lex.is("supply") != 0) { op = 2; }
        if (lex.is("craft") != 0) { op = 3; }
        advance();
        if (lex.t != 46) { return industrial(op); }
        lex.reset(start,line);
    }
    if (word("if") != 0) {
        let no = condition();
        scoped();
        let yes = terminal;
        if (word("else") != 0) {
            let after = asm.emit(34,0,0,0);
            asm.patch(no,asm.pc);
            scoped();
            terminal = terminal & yes;
            asm.patch(after,asm.pc);
        } else { terminal = 0; asm.patch(no,asm.pc); }
        return 0;
    }
    if (word("try") != 0) { return attempt(); }
    if (word("while") != 0) { return iteration(0); }
    if (word("for") != 0) { return iteration(1); }
    if (top != 0 && (word("fn") != 0 || word("function") != 0)) { return defineFunction(binding(),0); }
    if (top != 0 && word("class") != 0) { return klass(); }
    if (top != 0 && word("import") != 0) { return dependency(); }
    if (word("return") != 0 || (routine == 0 && word("exit") != 0)) {
        let ty = 1;
        if (lex.t == 59 || lex.t == 125 || lex.t == 0) { imm(1,0); }
        else { ty = expression(1); }
        if (routine == 0) { equal(ty,1); }
        else if (vm.readU32(routine+20) == 0) { vm.writeU32(routine+20,ty); }
        else { equal(vm.readU32(routine+20),ty); }
        terminal = 1;
        returns = asm.emit(34,0,0,returns)+1;
    } else if (word("break") != 0) {
        transfer(3);
    } else if (word("continue") != 0) {
        transfer(4);
    } else if (word("print") != 0) {
        if (word("readLine") != 0) { return echo(); }
        let before = effects;
        let mark = slot();
        asm.emit(23,12,15,mark);
        asString(expression(1));
        include(2,"/data/strings.asm");
        asm.emit(34,14,0,asm.lookup("str_print")-asm.pc-1);
        if (effects == before) { asm.emit(19,12,15,mark); }
        slots -= 8;
        imm(1,10);
        asm.emit(20,1,0,640);
        imm(1,640);
        imm(2,1);
        asm.emit(48,0,0,1);
    } else if (word("yield") != 0) {
        need(40);
        need(41);
        asm.emit(49,0,0,0);
    } else { expression(1); }
    return semi();
}

fn module(path) {
    let key = units+4*lex.intern(path);
    let existing = vm.readU32(key);
    if (existing == 1) { return fail(); }
    if (existing != 0) { return existing; }
    vm.writeU32(key,1);
    let pos = lex.start;
    let number = lex.line;
    let last = previous;
    let saved = unit;
    let parent = folder;
    let slash = path.length-1;
    while (slash > 0 && text.code(path,slash) != 47) { slash -= 1; }
    folder = text.slice(path,0,slash+1);
    let dir = reserve(8200);
    unit = dir;
    let source = lex.load(path);
    if (source == 0) { return fail(); }
    lex.reset(source,1);
    while (lex.t != 0 && issue == 0) { statement(1); }
    if (lex.error != 0) { fail(); }
    vm.writeU32(key,dir);
    unit = saved;
    folder = parent;
    if (saved != 0) { lex.reset(pos,number); previous = last; }
    return dir;
}

fn dependency() {
    if (lex.t != 2) { return fail(); }
    let path = unquote();
    let i = path.length-1;
    while (i >= 0 && text.code(path,i) != 47) { i -= 1; }
    let dot = i+1;
    while (dot < path.length && text.code(path,dot) != 46) { dot += 1; }
    let alias = lex.intern(text.slice(path,i+1,dot));
    advance();
    if (word("as") != 0) { alias = binding(); }
    if (alias == 0 || vm.readU8(reserved+alias) != 0) { return fail(); }
    semi();
    if (text.compare(text.slice(path,0,4),"std/") == 0) { path = "/os/lib/" + path; }
    if (text.code(path,0) == 64) { path = "/os/lib/mpm/" + path + ".mpm"; }
    if (text.code(path,0) != 47) { path = text.concat(folder,path); }
    if (text.compare(text.slice(path,0,12),"/os/lib/mpm/") != 0 || text.compare(text.slice(path,-4,path.length),".mpm") != 0) {
        if (text.compare(text.slice(path,-3,path.length),".ls") != 0) { path = text.concat(path,".ls"); }
    }
    let p = bind(unit,alias,8);
    vm.writeU32(p,11);
    vm.writeU32(p+4,module(path));
    return 0;
}

fn fatal(code, msg) {
    imm(2,code);
    let skip = asm.emit(33,11,2,0);
    let i = 0;
    while (i < text.size(msg)) {
        let v = text.byteAt(msg,i);
        if (i+1 < text.size(msg)) { v += 256*text.byteAt(msg,i+1); }
        imm(1,v);
        asm.emit(21,1,0,640+i);
        i += 2;
    }
    imm(1,640);
    imm(2,text.size(msg));
    asm.emit(48,0,0,1);
    asm.emit(3,1,0,11);
    asm.emit(48,0,0,0);
    asm.patch(skip,asm.pc);
    return 0;
}

fn compile() {
    asm.init();
    arena = vm.alloc(120000);
    limit = arena+111800;
    lex.init();
    units = reserve(8200);
    trueId = lex.intern("true");
    falseId = lex.intern("false");
    lengthId = lex.intern("length");
    thisId = lex.intern("this");
    constructorId = lex.intern("constructor");
    indirect = reserve(12);
    vm.writeU32(indirect+4,8);
    vm.writeU32(indirect+8,2);
    let heap = imm(12,0);
    asm.emit(8,13,15,12);
    asm.emit(32,13,0,2);
    imm(1,-4);
    asm.emit(48,0,0,0);
    literals = asm.emit(34,0,0,0);
    setup();
    startFrame = frame();
    module("/data/input.ls");
    if (issue != 0 || asm.error != 0) { return fail(); }
    imm(1,0);
    resolve(returns,asm.pc);
    asm.emit(48,0,0,0);
    if (failures != 0) {
        resolve(failures,asm.pc);
        fatal(1,"E_OOB\n");
        fatal(2,"E_RANGE\n");
        fatal(3,"E_ADDRESS\n");
        fatal(4,"E_NO_MEMORY\n");
        fatal(5,"E_DIV_ZERO\n");
        fatal(6,"E_ALLOC\n");
        fatal(7,"E_MPM\n");
        imm(1,-1);
        asm.emit(48,0,0,0);
    }
    fix(startFrame,-peak-8);
    asm.patch(literals,startFrame);
    fix(heap,statics);
    if (issue != 0 || asm.error != 0) { return fail(); }
    if (asm.prune() != 0) { return fail(); }
    if (asm.save("/bin/output.exl") != 0) { outputError = 1; return fail(); }
    return 1;
}

if (compile() == 0) {
    if (outputError != 0) { print "E_WRITE"; return -7; }
    print "line " + issue;
    return issue;
}
return 0;
