import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class LoomCompiler implements LoomTree {
    private interface Type {}
    private enum Scalar implements Type { INT, BOOL, TEXT, ERROR, VEC, MAP, VOID, BIGINT, UBIGINT, I128, U128 }
    private static boolean wide(Type type) {
        return type == Scalar.BIGINT || type == Scalar.UBIGINT || type == Scalar.I128 || type == Scalar.U128;
    }
    private enum Endpoint implements Type { SET, DEVICE, PORT, PROCESS, ME }
    private static final Type INT = Scalar.INT, BOOL = Scalar.BOOL, TEXT = Scalar.TEXT, ERROR = Scalar.ERROR, VOID = Scalar.VOID;
    private static final Type VEC = Scalar.VEC, MAP = Scalar.MAP;
    private record Array(Type element) implements Type {}
    private record Pieces(List<Type> parts) implements Type {}
    private record Member(int offset, Type type) {}
    private static final class Shape implements Type {
        final Map<String, Member> fields = new LinkedHashMap<>();
        final Map<String, Routine> methods = new HashMap<>();

        void field(String name, Type type) {
            fields.putIfAbsent(name, new Member(fields.size() * 8, type));
        }
    }
    private final class Routine {
        final Function fn;
        final Shape owner;
        final Unit module;
        final String entry = code.label();
        List<Type> inputs;
        Type result;
        Routine(Function fn, Shape owner, Unit module) { this.fn = fn; this.owner = owner; this.module = module; }
        boolean constructor() { return owner != null && fn.name().equals("constructor"); }

        Type specialize(List<Type> args, int line) {
            int arity = fn.params().size() + (owner == null ? 0 : 1);
            if (arity != args.size()) throw LoomTree.error(line, "argument count");
            if (inputs == null) {
                if (++callDepth > 32) throw LoomTree.error(line, "call nesting limit");
                if (constructor()) result = owner;
                inputs = List.copyOf(args);
                new Frame(this).generate();
                callDepth--;
            } else if (!inputs.equals(args)) throw LoomTree.error(line, "argument types changed");
            if (result == null) result = INT;
            return result;
        }
    }

    private record Slot(String address, Type type, boolean fixed) {}
    private record Target(String label, Cleanup scope) {}
    private static final class Cleanup {
        final Map<Target, String> routes = new LinkedHashMap<>();
    }

    private static final class Unit {
        final Map<String, Routine> functions = new HashMap<>();
        final Map<String, Shape> classes = new HashMap<>();
        final Map<String, Slot> globals = new HashMap<>();
        final Map<String, Unit> imports = new HashMap<>();
        String path;
        boolean ready;

        void unique(String name) {
            if (functions.containsKey(name) || classes.containsKey(name) || globals.containsKey(name) || imports.containsKey(name))
                throw new IllegalArgumentException("E_LS duplicate name");
        }
    }

    private final GuestDisk disk;
    private final LoomCode code;
    private final Map<String, Unit> modules = new HashMap<>();
    private final List<LoomCode.Section> routines = new ArrayList<>();
    private int callDepth, nesting, sourceSize;

    private LoomCompiler(GuestDisk disk) {
        this.disk = disk;
        code = new LoomCode(disk != null && disk.development());
    }

    static byte[] compile(String source) {
        return new LoomCompiler(null).generate("/main.ls", source).assemble();
    }

    static byte[] compile(GuestDisk disk, String path) {
        return prepare(disk, path).assemble();
    }

    static L100Assembler.Plan prepare(GuestDisk disk, String path) {
        return new LoomCompiler(disk).generate(path, disk.source(path));
    }

    private L100Assembler.Plan generate(String path, String source) {
        Frame main = new Frame(null);
        module(main, path, source);
        main.s.constant(1, 0);
        main.s.mark(main.done.label());
        main.s.line("SVC 0");
        return code.link(main.s, routines, main.peak);
    }

    private Unit module(Frame main, String path, String source) {
        sourceSize += source.length();
        if (modules.size() >= 32 || sourceSize > (code.development ? 163_864 : 16_384))
            throw new IllegalArgumentException("E_LS module limit");
        Block program = new LoomParser(source, code.development).program();
        Unit unit = new Unit(), parent = main.unit;
        unit.path = path;
        modules.put(path, unit);
        main.unit = unit;
        main.scopes.push(unit.globals);
        for (Statement stmt : program.body()) {
            if (stmt instanceof Import imp) {
                unit.unique(imp.name());
                if (disk == null) throw LoomTree.error(imp.line(), "import needs guest volume");
                String file = imp.path();
                if (file.startsWith("std/")) file = "/os/lib/" + file;
                if (file.startsWith("@")) file = "/os/lib/mpm/" + file + ".mpm";
                if (!file.endsWith(".ls") && !(file.startsWith("/os/lib/mpm/") && file.endsWith(".mpm"))) file += ".ls";
                if (!file.startsWith("/")) file = path.substring(0, path.lastIndexOf('/') + 1) + file;
                Unit dependency = modules.get(file);
                if (dependency == null) dependency = module(main, file, disk.source(file));
                else if (!dependency.ready) throw LoomTree.error(imp.line(), "circular import");
                unit.imports.put(imp.name(), dependency);
            } else if (stmt instanceof Function fn) {
                unit.unique(fn.name());
                unit.functions.put(fn.name(), new Routine(fn, null, unit));
            } else if (stmt instanceof Klass klass) {
                unit.unique(klass.name());
                Shape shape = new Shape();
                unit.classes.put(klass.name(), shape);
                for (Function method : klass.methods().values()) {
                    shape.methods.put(method.name(), new Routine(method, shape, unit));
                    if (method.name().equals("constructor")) {
                        for (Statement init : method.body().body()) {
                            if (init instanceof Action a && a.value() instanceof Binary b && b.op().equals("=")
                                    && b.left() instanceof Field f && f.base() instanceof Name n && n.id().equals("this"))
                                shape.field(f.name(), null);
                        }
                    }
                }
            } else main.statement(stmt);
        }
        unit.ready = true;
        main.scopes.pop();
        main.unit = parent;
        return unit;
    }

    private final class Frame {
        final Routine routine;
        Unit unit;
        final LoomCode.Section s = code.new Section();
        final ArrayDeque<Map<String, Slot>> scopes = new ArrayDeque<>();
        final Target done = new Target(code.label(), null);
        String failure;
        Cleanup cleanup;
        Target next, stop;
        int slots, peak;

        Frame(Routine routine) {
            this.routine = routine;
            if (routine != null) {
                unit = routine.module;
                scopes.push(unit.globals);
                scopes.push(new HashMap<>());
            }
            failure = routine == null ? "uncaught" : code.label();
        }

        void generate() {
            code.heap = code.errors = true;
            var prefix = code.new Section();
            routines.add(prefix);
            routines.add(s);
            int arg = 0;
            if (routine.owner != null) store(declare("this", routine.owner, true), ++arg);
            for (String name : routine.fn.params()) {
                Slot param = declare(name, routine.inputs.get(arg), false);
                store(param, ++arg);
            }
            statement(routine.fn.body());
            if (routine.result == null) routine.result = VOID;
            if (routine.result != VOID && !routine.constructor() && !terminates(routine.fn.body()))
                throw new IllegalArgumentException("E_LS missing return");
            int bytes = (peak + 1) * 8;
            if (bytes > 32767) throw new IllegalArgumentException("E_LS frame limit");
            prefix.mark(routine.entry);
            prefix.line("ADDI r13,r15,-" + bytes);
            prefix.line("SLT r11,r13,r12");
            String ready = code.label();
            prefix.line("BEQ r11,r0," + ready);
            prefix.constant(11, 4);
            prefix.line("JALR r0,r14,0");
            prefix.mark(ready);
            prefix.move(15, 13);
            prefix.line("SD r14,r15," + (bytes - 8));
            s.constant(1, 0);
            s.mark(done.label());
            if (routine.constructor()) load(1, scopes.peek().get("this"));
            s.constant(11, 0);
            s.mark(failure);
            s.line("LD r14,r15," + (bytes - 8));
            s.line("ADDI r15,r15," + bytes);
            s.line("JALR r0,r14,0");
        }

        private boolean terminates(Statement stmt) {
            if (stmt instanceof Action a)
                return a.op().equals("return") || a.op().equals("exit");
            if (stmt instanceof Block b) return b.body().stream().anyMatch(this::terminates);
            if (stmt instanceof Branch b) return terminates(b.yes()) && terminates(b.no());
            if (stmt instanceof Attempt a) return terminates(a.cleanup())
                    || terminates(a.body()) && (a.handler() == null || terminates(a.handler()));
            return false;
        }

        private Slot slot(Type type, boolean fixed) {
            int offset = slots++ * 8;
            peak = Math.max(peak, slots);
            return new Slot(routine == null ? "r0,@" + offset : "r15," + offset, type, fixed);
        }

        private Slot declare(String id, Type type, boolean fixed) {
            if (scopes.peek().containsKey(id) || unit.functions.containsKey(id) || unit.classes.containsKey(id)
                    || unit.imports.containsKey(id))
                throw new IllegalArgumentException("E_LS duplicate name");
            Slot var = slot(type, fixed);
            scopes.peek().put(id, var);
            return var;
        }

        private Slot resolve(Name name) {
            Slot slot = lookup(name);
            if (slot == null) throw LoomTree.error(name.line(), "unknown name");
            return slot;
        }

        private Slot lookup(Name name) {
            for (var scope : scopes) {
                Slot var = scope.get(name.id());
                if (var != null) return var;
                if (scope == unit.globals) break;
            }
            return null;
        }

        private void store(Slot var, int r) { s.line("SD r" + r + "," + var.address); }
        private void load(int r, Slot var) { s.line("LD r" + r + "," + var.address); }

        private void scoped(Statement stmt) {
            int start = slots;
            scopes.push(new HashMap<>());
            statement(stmt);
            scopes.pop();
            slots = start;
        }

        private void statement(Statement stmt) {
            if (stmt == null) return;
            s.boundary();
            if (stmt instanceof Block block) {
                int start = slots;
                scopes.push(new HashMap<>());
                for (Statement item : block.body()) statement(item);
                scopes.pop();
                slots = start;
            } else if (stmt instanceof Declaration d) {
                Type type = value(d.value(), 1);
                store(declare(d.name(), type, d.fixed()), 1);
            } else if (stmt instanceof Branch b) {
                String no = code.label();
                truth(value(b.test(), 1),1,1);
                s.line("BEQ r1,r0," + no);
                scoped(b.yes());
                if (b.no() == null) s.mark(no);
                else {
                    String end = code.label();
                    s.jump(end);
                    s.mark(no);
                    scoped(b.no());
                    s.mark(end);
                }
            } else if (stmt instanceof Each || stmt instanceof Loop) loop(stmt);
            else if (stmt instanceof Wait w) waitUntil(w);
            else if (stmt instanceof Industrial i) industrial(i);
            else if (stmt instanceof Attempt a) attempt(a);
            else if (stmt instanceof Action a) action(a);
            else throw new AssertionError(stmt);
            s.boundary();
        }

        private void loop(Statement stmt) {
            int start = slots;
            scopes.push(new HashMap<>());
            Target outerNext = next, outerStop = stop;
            next = new Target(code.label(), cleanup);
            stop = new Target(code.label(), cleanup);
            String test = code.label();
            if (stmt instanceof Loop loop) {
                statement(loop.init());
                s.mark(test);
                if (loop.test() != null) {
                    truth(value(loop.test(), 1),1,1);
                    s.line("BEQ r1,r0," + stop.label);
                }
                scoped(loop.body());
                s.mark(next.label);
                if (loop.update() != null) expression(loop.update(), 1);
            } else if (stmt instanceof Each each) {
                Type collection = value(each.array(), 1);
                if (collection == Endpoint.SET) devices(each, test);
                else if (collection instanceof Array array) array(each, test, array);
                else throw LoomTree.error(each.array().line(), "array required");
            }
            s.jump(test);
            s.mark(stop.label);
            next = outerNext;
            stop = outerStop;
            scopes.pop();
            slots = start;
        }

        private void devices(Each each, String test) {
            Slot snapshot = slot(Endpoint.SET, true), cursor = slot(INT, false), end = slot(INT, true);
            Slot device = declare(each.name(), Endpoint.DEVICE, each.fixed());
            store(snapshot, 1);
            endpointCall("size", List.of(), 1, INT, each.array().line());
            store(end, 1);
            store(cursor, 0);
            s.mark(test);
            load(1, cursor);
            load(2, end);
            s.line("BEQ r1,r2," + stop.label);
            s.line("ADDI r2,r1,1");
            store(cursor, 2);
            invoke("str_decimal", 1, 1, true);
            s.move(3, 1);
            load(2, snapshot);
            system("device.at", 2);
            store(device, 1);
            scoped(each.body());
            s.mark(next.label);
        }

        private void array(Each each, String test, Array array) {
            Slot cursor = slot(INT, false), end = slot(INT, false);
            Slot item = declare(each.name(), array.element(), each.fixed());
            s.line("LD r2,r1,0");
            s.line("ADDI r1,r1,8");
            store(cursor, 1);
            s.constant(3, 3);
            s.line("SHL r2,r2,r3");
            s.line("ADD r2,r1,r2");
            store(end, 2);
            s.mark(test);
            load(1, cursor);
            load(2, end);
            s.line("BEQ r1,r2," + stop.label);
            s.line("LD r2,r1,0");
            store(item, 2);
            s.line("ADDI r1,r1,8");
            store(cursor, 1);
            scoped(each.body());
            s.mark(next.label);
        }

        private void system(String operation, int arity) {
            s.line("ADDI r1,r0," + code.string("std/" + operation));
            invoke("mpm_call" + arity, 1, arity + 1, true);
        }

        private void waitUntil(Wait w) {
            if (!installed()) throw LoomTree.error(w.line(), "wait requires factory");
            require(value(w.timeout(), 2), INT, w.line());
            invoke("str_decimal", 2, 1, true);
            system("time.deadline", 1);
            Slot deadline = slot(TEXT, true);
            store(deadline, 1);
            String retry = code.label(), done = code.label();
            s.mark(retry);
            truth(value(w.test(), 1),1,1);
            s.line("BNE r1,r0," + done);
            load(2, deadline);
            system("time.check", 1);
            s.line("YIELD");
            s.jump(retry);
            s.mark(done);
            slots--;
        }

        private void port(Expr expr, int register) {
            Type type = value(expr, register);
            if (type != Endpoint.ME && type != Endpoint.PORT && type != TEXT)
                throw LoomTree.error(expr.line(), "port required");
        }

        private void industrial(Industrial action) {
            if (!installed()) throw LoomTree.error(action.line(), "operation requires factory");
            boolean move = action.from() != null;
            if (move) {
                port(action.from(), 2);
                port(action.to(), 3);
            }
            int n = move ? 4 : 2;
            require(value(action.item(), n), TEXT, action.line());
            Type amount = value(action.quantity(), n + 1);
            if (!wide(amount)) require(amount, INT, action.line());
            require(value(action.timeout(), n + 2), INT, action.line());
            Slot heap = slot(INT, true), timeout = slot(TEXT, true);
            store(heap, 12);
            invoke("str_decimal", n + 2, 1, true);
            store(timeout, n + 2);
            if (amount == INT) invoke("str_decimal", n + 1, 1, true);
            system(move ? "io.move" : "io.craft", n);
            String retry = code.label(), done = code.label();
            s.mark(retry);
            load(2, timeout);
            system("io.poll", 1);
            s.line("BNE r1,r0," + done);
            s.line("YIELD");
            s.jump(retry);
            s.mark(done);
            load(12, heap);
            slots -= 2;
        }

        private void action(Action a) {
            switch (a.op()) {
                case "eval" -> expression(a.value(), 1);
                case "print" -> print(a.value());
                case "yield" -> s.line("YIELD");
                case "return" -> {
                    Type type = a.value() == null ? VOID : value(a.value(), 1);
                    if (type == VOID) s.constant(1, 0);
                    if (routine == null) {
                        if (type != VOID) require(type, INT, a.line());
                    } else if (!routine.constructor()) {
                        if (routine.result != null) require(type, routine.result, a.line());
                        routine.result = type;
                    }
                    leave(done);
                }
                case "exit" -> {
                    require(value(a.value(), 1), INT, a.line());
                    if (routine != null) throw LoomTree.error(a.line(), "exit at top level only");
                    leave(done);
                }
                case "break", "continue" -> {
                    if (next == null) throw LoomTree.error(a.line(), a.op() + " outside loop");
                    leave(a.op().equals("break") ? stop : next);
                }
                default -> throw new AssertionError(a.op());
            }
        }

        private void leave(Target target) {
            if (target.scope == cleanup) s.jump(target.label);
            else s.jump(cleanup.routes.computeIfAbsent(target, k -> code.label()));
        }

        private void attempt(Attempt a) {
            String outer = failure, end = code.label(), caught = code.label();
            Cleanup parent = cleanup;
            boolean clean = a.cleanup() != null;
            String failed = clean ? code.label() : outer;
            String normal = clean ? code.label() : end;
            if (clean) cleanup = new Cleanup();
            failure = a.handler() == null ? failed : caught;
            statement(a.body());
            s.jump(normal);
            if (a.handler() != null) {
                s.mark(caught);
                failure = failed;
                scopes.push(new HashMap<>());
                store(declare(a.name(), ERROR, true), 11);
                s.constant(11, 0);
                statement(a.handler());
                scopes.pop();
                slots--;
                s.jump(normal);
            }
            failure = outer;
            if (clean) {
                var routes = cleanup.routes;
                cleanup = parent;
                Slot reason = slot(INT, false), saved = slot(INT, false);
                String run = code.label();
                int i = 2;
                for (String landing : routes.values()) {
                    s.mark(landing);
                    store(saved, 1);
                    s.constant(13, i++);
                    s.jump(run);
                }
                s.mark(failed);
                store(saved, 11);
                s.constant(13, 1);
                s.jump(run);
                s.mark(normal);
                s.constant(13, 0);
                s.mark(run);
                store(reason, 13);
                statement(a.cleanup());
                load(13, reason);
                s.line("BEQ r13,r0," + end);
                load(1, saved);
                i = 2;
                for (Target target : routes.keySet()) {
                    String other = code.label();
                    s.constant(14, i++);
                    s.line("BNE r13,r14," + other);
                    leave(target);
                    s.mark(other);
                }
                code.errors = true;
                s.move(11, 1);
                s.jump(outer);
                slots -= 2;
            }
            s.mark(end);
        }

        private void require(Type actual, Type expected, int line) {
            if (!actual.equals(expected)) throw LoomTree.error(line, "incompatible types");
        }

        private Type value(Expr e, int r) {
            Type type = expression(e, r);
            if (type == VOID) throw LoomTree.error(e.line(), "value required");
            return type;
        }

        private Type expression(Expr e, int r) { return expression(e, r, false); }

        private Type expression(Expr e, int r, boolean printing) {
            if (r > 9) throw LoomTree.error(e.line(), "expression limit");
            if (++nesting > 64) throw LoomTree.error(e.line(), "expression nesting limit");
            Type result;
            if (r > 1 && (e instanceof Call c && r + c.arguments().size() > 9
                    || r == 9 && (e instanceof Index || e instanceof Binary || e instanceof ArrayLiteral
                            || e instanceof ObjectLiteral))) {
                var saved = save(r - 1);
                result = lower(e, 1, false);
                restore(saved, r);
            } else result = lower(e, r, printing);
            nesting--;
            return result;
        }

        private Type lower(Expr e, int r, boolean printing) {
            if (e instanceof Name name && name.id().equals("me") && lookup(name) == null && installed()) {
                s.line("ADDI r" + r + ",r0," + code.string("me"));
                return Endpoint.ME;
            }
            if (e instanceof Literal l) {
                if (l.value() instanceof String text) {
                    s.line("ADDI r" + r + ",r0," + code.string(text));
                    return TEXT;
                }
                if (l.value() instanceof Boolean b) {
                    s.constant(r, b ? 1 : 0);
                    return BOOL;
                }
                s.constant(r, (long) l.value());
                return INT;
            }
            if (e instanceof Unary u) {
                if (u.op().equals("++") || u.op().equals("--")) {
                    Slot target = reference(u.value(), r);
                    require(target.type, INT, u.line());
                    if (target.fixed) throw LoomTree.error(u.line(), "const assignment");
                    int old = indirect(u.value()) ? 13 : r;
                    load(old, target);
                    s.line("ADDI r14,r" + old + "," + (u.op().equals("++") ? 1 : -1));
                    store(target, 14);
                    s.move(r, old);
                    return INT;
                }
                Type type = value(u.value(), r);
                if (u.op().equals("!")) {
                    truth(type,r,r);
                    invert(r);
                    return BOOL;
                }
                require(type, INT, u.line());
                if (u.op().equals("~")) {
                    s.constant(13, -1);
                    s.line("XOR r" + r + ",r" + r + ",r13");
                } else s.line("SUB r" + r + ",r0,r" + r);
                return INT;
            }
            if (e instanceof Binary b) return binary(b, r, printing);
            if (e instanceof Call c) return call(c, r);
            if (e instanceof Index index) {
                Type base = value(index.base(), r);
                if (base == TEXT) {
                    require(value(index.index(), r + 1), INT, index.line());
                    invoke("str_char", r, 2, true);
                    return TEXT;
                }
                Slot item = arrayItem(index, base, r);
                load(r, item);
                return item.type;
            }
            if (e instanceof ArrayLiteral array) {
                allocate(r, 8 + 8 * array.items().size());
                s.constant(13, array.items().size());
                s.line("SD r13,r" + r + ",0");
                Type element = null;
                int offset = 8;
                for (Expr item : array.items()) {
                    Type type = value(item, r + 1);
                    if (element != null) require(type, element, item.line());
                    element = type;
                    s.line("SD r" + (r + 1) + ",r" + r + "," + offset);
                    offset += 8;
                }
                return new Array(element == null ? INT : element);
            }
            if (e instanceof ObjectLiteral object) {
                var shape = new Shape();
                allocate(r, 8 * object.fields().size());
                for (var entry : object.fields().entrySet()) {
                    Type type = value(entry.getValue(), r + 1);
                    s.line("SD r" + (r + 1) + ",r" + r + "," + shape.fields.size() * 8);
                    shape.field(entry.getKey(), type);
                }
                return shape;
            }
            if (e instanceof Field f && f.name().equals("length") && imported(f) == null) {
                if (f.base() instanceof Literal l && l.value() instanceof String str) s.constant(r, str.length());
                else {
                    Type type = value(f.base(), r);
                    if (type == Endpoint.SET) return endpointCall("size", List.of(), r, INT, f.line());
                    if (type instanceof Array) s.line("LD r" + r + ",r" + r + ",0");
                    else if (type == VEC || type == MAP)
                        invoke(type == VEC ? "vec_length" : "map_length", r, 1, true);
                    else if (type == TEXT) {
                        String end = code.label();
                        s.line("BEQ r" + r + ",r0," + end);
                        s.line("LWU r" + r + ",r" + r + ",-4");
                        s.mark(end);
                    } else {
                        Slot member = member(type, f, r);
                        load(r, member);
                        return member.type;
                    }
                }
                return INT;
            }
            if (e instanceof Field f && imported(f) == null) {
                Type receiver = value(f.base(), r);
                if (receiver == Endpoint.DEVICE) {
                    if (f.name().equals("process")) return Endpoint.PROCESS;
                    if (f.name().equals("input") || f.name().equals("output")) {
                        if (r >= 9) throw LoomTree.error(f.line(), "expression limit");
                        s.line("ADDI r" + (r + 1) + ",r0," + code.string(f.name().equals("input") ? "/up" : "/down"));
                        invoke("str_concat", r, 2, true);
                        return Endpoint.PORT;
                    }
                }
                var field = member(receiver, f, r);
                load(r, field);
                return field.type;
            }
            Slot target = reference(e, r);
            load(r, target);
            return target.type;
        }

        private void allocate(int r, int bytes) {
            code.heap = true;
            s.line("ADDI r13,r12," + Math.max(8, bytes));
            s.line("SLTU r14,r15,r13");
            guard("BEQ", 14, 4);
            s.move(r, 12);
            s.move(12, 13);
        }

        private void guard(String ok, int r, int error) {
            code.errors = true;
            String pass = code.label();
            s.line(ok + " r" + r + ",r0," + pass);
            s.constant(11, error);
            s.jump(failure);
            s.mark(pass);
        }

        private Unit imported(Expr e) {
            return e instanceof Field f && f.base() instanceof Name n ? unit.imports.get(n.id()) : null;
        }

        private boolean indirect(Expr e) { return !(e instanceof Name) && imported(e) == null; }

        private Slot member(Type type, Field f, int r) {
            if (type instanceof Shape shape) {
                Member field = shape.fields.get(f.name());
                if (field != null && field.type != null) return new Slot("r" + r + "," + field.offset, field.type, false);
            }
            throw LoomTree.error(f.line(), "unknown field");
        }

        private Slot reference(Expr e, int r) {
            if (e instanceof Name name) return resolve(name);
            if (e instanceof Field f && imported(f) != null) {
                Slot member = imported(f).globals.get(f.name());
                if (member == null) throw LoomTree.error(f.line(), "unknown export");
                return new Slot(member.address, member.type, true);
            }
            if (e instanceof Field field) return member(value(field.base(), r), field, r);
            if (e instanceof Index index) return arrayItem(index, value(index.base(), r), r);
            throw LoomTree.error(e.line(), "assignment target");
        }

        private Slot arrayItem(Index index, Type base, int r) {
            if (!(base instanceof Array array)) throw LoomTree.error(index.line(), "array required");
            require(value(index.index(), r + 1), INT, index.line());
            s.line("LD r13,r" + r + ",0");
            s.line("SLTU r13,r" + (r + 1) + ",r13");
            guard("BNE", 13, 1);
            s.constant(13, 3);
            s.line("SHL r13,r" + (r + 1) + ",r13");
            s.line("ADD r" + r + ",r" + r + ",r13");
            return new Slot("r" + r + ",8", array.element(), false);
        }

        private Type binary(Binary b, int r, boolean printing) {
            String op = b.op();
            if (op.equals("=") && routine != null && routine.constructor()
                    && b.left() instanceof Field field && field.base() instanceof Name n && n.id().equals("this")) {
                Member member = routine.owner.fields.get(field.name());
                if (member != null && member.type == null) {
                    Type type = value(b.right(), r);
                    if (!(type instanceof Scalar)) throw LoomTree.error(b.line(), "scalar class field required");
                    routine.owner.fields.put(field.name(), new Member(member.offset, type));
                    load(13, resolve(n));
                    s.line("SD r" + r + ",r13," + member.offset);
                    return type;
                }
            }
            if (List.of("=", "+=", "-=", "*=", "/=").contains(op)) {
                Slot ref = reference(b.left(), r);
                if (ref.fixed) throw LoomTree.error(b.line(), "const assignment");
                int dst = indirect(b.left()) ? r + 1 : r;
                if (dst > 9) throw LoomTree.error(b.line(), "expression limit");
                if (op.equals("=")) require(value(b.right(), dst), ref.type, b.line());
                else if (ref.type == TEXT && op.equals("+=")) {
                    load(dst, ref);
                    concat(TEXT, value(b.right(), dst + 1), dst, b.line());
                } else if (wide(ref.type)) {
                    load(dst, ref);
                    wideOp(op.substring(0,1),ref.type,value(b.right(),dst+1),dst,b.line());
                } else {
                    require(ref.type, INT, b.line());
                    load(dst, ref);
                    require(value(b.right(), dst + 1), INT, b.line());
                    arithmetic(op.substring(0, 1), dst);
                }
                store(ref, dst);
                s.move(r, dst);
                return ref.type;
            }
            if (op.equals("||") || op.equals("&&")) {
                Type left = value(b.left(), r);
                String end = code.label();
                int test = wide(left) ? 13 : r;
                truth(left,r,test);
                s.line((op.equals("||") ? "BNE" : "BEQ") + " r" + test + ",r0," + end);
                require(value(b.right(), r), left, b.line());
                s.mark(end);
                return left;
            }
            boolean defer = printing && op.equals("+");
            boolean equality = op.equals("==") || op.equals("===") || op.equals("!=") || op.equals("!==");
            Type left = expression(b.left(), r, defer);
            int width = left instanceof Pieces p ? p.parts.size() : 1;
            Type right;
            if (equality && left == ERROR && b.right() instanceof Literal l && l.value() instanceof String msg) {
                s.constant(r + 1, LoomCode.ERRORS.indexOf(msg));
                right = ERROR;
            } else right = expression(b.right(), r + width, defer);
            if (left == VOID || right == VOID) throw LoomTree.error(b.line(), "value required");
            if (op.equals("+") && (left == TEXT || right == TEXT || left instanceof Pieces || right instanceof Pieces)) {
                if (!defer) return concat(left, right, r, b.line());
                var parts = new ArrayList<Type>();
                parts.addAll(left instanceof Pieces p ? p.parts : List.of(left));
                parts.addAll(right instanceof Pieces p ? p.parts : List.of(right));
                return new Pieces(parts);
            }
            if (wide(left) || wide(right)) return wideOp(op,left,right,r,b.line());
            if (left == TEXT || right == TEXT) {
                if (!equality && !List.of("<", "<=", ">", ">=").contains(op))
                    throw LoomTree.error(b.line(), "incompatible types");
                if (left == ERROR) asText(left, r, b.line());
                else require(left, TEXT, b.line());
                if (right == ERROR) asText(right, r + 1, b.line());
                else require(right, TEXT, b.line());
                invoke("str_compare", r, 2, true);
                if (!equality) {
                    s.constant(r + 1, 0);
                    return arithmetic(op, r);
                }
            } else if (equality) {
                require(right, left, b.line());
                instruction("XOR", r, false);
            } else {
                require(left, INT, b.line());
                require(right, INT, b.line());
                return arithmetic(op, r);
            }
            if (op.startsWith("=")) invert(r);
            else s.line("SLTU r" + r + ",r0,r" + r);
            return BOOL;
        }

        private Type concat(Type left, Type right, int r, int line) {
            if (left != TEXT) {
                Slot other = slot(TEXT, true);
                store(other, r + 1);
                asText(left, r, line);
                load(r + 1, other);
                slots--;
            } else asText(right, r + 1, line);
            invoke("str_concat", r, 2, true);
            return TEXT;
        }

        private void asText(Type type, int r, int line) {
            if (type == TEXT || wide(type)) return;
            if (type == INT) {
                invoke("str_decimal", r, 1, true);
                return;
            }
            if (type != BOOL && type != ERROR) throw LoomTree.error(line, "scalar required");
            List<String> names = type == BOOL ? List.of("false", "true") : LoomCode.ERRORS;
            String end = code.label();
            for (int i = 1; i < names.size(); i++) {
                String next = code.label();
                s.constant(13, i);
                s.line("BNE r" + r + ",r13," + next);
                s.line("ADDI r" + r + ",r0," + code.string(names.get(i)));
                s.jump(end);
                s.mark(next);
            }
            s.line("ADDI r" + r + ",r0," + code.string(names.getFirst()));
            s.mark(end);
        }

        private void truth(Type type, int r, int dst) {
            if (!wide(type)) return;
            s.line("LBU r"+dst+",r"+r+",0");
            s.line("ADDI r"+dst+",r"+dst+",-48");
        }

        private Type wideOp(String op, Type left, Type right, int r, int line) {
            Type kind = wide(left) ? left : right;
            if (left != INT && left != kind || right != INT && right != kind) throw LoomTree.error(line,"explicit integer conversion required");
            boolean compare = List.of("==","!=","===","!==","<",">","<=",">=").contains(op);
            if (!compare && !List.of("+","-","*","/","%").contains(op)) throw LoomTree.error(line,"unsupported integer operator");
            if (left == INT) {
                Slot other = slot(TEXT,true);
                store(other,r+1);
                asText(INT,r,line);
                load(r+1,other);
                slots--;
            } else if (right == INT) asText(INT,r+1,line);
            var saved = save(r-1);
            if (r == 1) { s.move(3,2); s.move(2,1); }
            else { s.move(2,r); s.move(3,r+1); }
            String name = "std/io."+kind.toString().toLowerCase(java.util.Locale.ROOT)+"."+(compare ? "cmp" : op);
            s.line("ADDI r1,r0,"+code.string(name));
            invoke("mpm_call2",1,3,true);
            if (compare) invoke("str_number",1,1,true);
            restore(saved,r);
            if (!compare) return kind;
            if (op.startsWith("=")) invert(r);
            else if (op.startsWith("!")) s.line("SLTU r"+r+",r0,r"+r);
            else { s.constant(r+1,0); return arithmetic(op,r); }
            return BOOL;
        }

        private Type arithmetic(String op, int r) {
            if (op.equals("/") || op.equals("%")) guard("BNE", r + 1, 5);
            switch (op) {
                case "+" -> instruction("ADD", r, false);
                case "-" -> instruction("SUB", r, false);
                case "*" -> instruction("MUL", r, false);
                case "/" -> instruction("DIV", r, false);
                case "%" -> instruction("REM", r, false);
                case "&" -> instruction("AND", r, false);
                case "|" -> instruction("OR", r, false);
                case "^" -> instruction("XOR", r, false);
                case "<<" -> instruction("SHL", r, false);
                case ">>" -> instruction("SAR", r, false);
                case ">>>" -> instruction("SHR", r, false);
                case "<", ">", "<=", ">=" -> {
                    instruction("SLT", r, op.equals(">") || op.equals("<="));
                    if (op.endsWith("=")) invert(r);
                    return BOOL;
                }
                default -> throw new AssertionError(op);
            }
            return INT;
        }

        private void instruction(String op, int left, boolean swap) {
            int right = left + 1;
            s.line(op + " r" + left + ",r" + (swap ? right : left) + ",r" + (swap ? left : right));
        }

        private void invert(int r) {
            s.constant(13, 1);
            s.line("SLTU r" + r + ",r" + r + ",r13");
        }

        private boolean installed() { return disk != null && disk.installed(); }

        private Type endpointCall(String method, List<Expr> arguments, int r, Type result, int line) {
            if (r + arguments.size() + 1 > 9) throw LoomTree.error(line, "expression limit");
            s.move(r + 1, r);
            s.line("ADDI r" + r + ",r0," + code.string("std/device." + method));
            int cursor = r + 2;
            for (var arg : arguments) {
                Type actual = value(arg, cursor);
                if (actual == INT) invoke("str_decimal", cursor, 1, true);
                else if (!wide(actual) || !method.equals("has")) require(actual, TEXT, line);
                cursor++;
            }
            boolean scalar = result == INT || result == BOOL;
            Slot heap = scalar ? slot(INT, true) : null;
            if (scalar) store(heap, 12);
            invoke("mpm_call" + (arguments.size() + 1), r, arguments.size() + 2, true);
            if (scalar) {
                invoke("str_number", r, 1, true);
                load(12, heap);
                slots--;
            }
            return result;
        }

        private Type endpoint(Endpoint receiver, String method, Call call, int r) {
            Type result = switch (receiver) {
                case SET -> switch (method) {
                    case "one", "at" -> Endpoint.DEVICE;
                    case "count" -> INT;
                    case "empty" -> BOOL;
                    default -> null;
                };
                case DEVICE -> switch (method) {
                    case "ip", "name", "type" -> TEXT;
                    case "online", "cap" -> BOOL;
                    default -> null;
                };
                case PROCESS -> method.equals("busy") || method.equals("done") ? BOOL : null;
                case PORT -> switch (method) {
                    case "side", "slot" -> Endpoint.PORT;
                    case "count", "capacity", "free" -> INT;
                    default -> null;
                };
                case ME -> method.equals("count") ? INT : method.equals("has") ? BOOL : null;
            };
            if (result == null) throw LoomTree.error(call.line(), "unknown device method");
            if (receiver == Endpoint.SET && method.equals("count")) method = "size";
            int arity = switch (method) {
                case "has" -> 2;
                case "at", "cap", "side", "slot", "count" -> 1;
                default -> 0;
            };
            if (arity != call.arguments().size()) throw LoomTree.error(call.line(), "argument count");
            return endpointCall(method, call.arguments(), r, result, call.line());
        }

        private Type intrinsic(String name, Call call, int r) {
            int count = switch (name) {
                case "time.tick", "time.day", "time.date" -> 0;
                case "math.min", "math.max" -> 2;
                case "math.abs", "log.tail", "item.classOf", "item.tags", "resource.kind" -> 1;
                default -> throw LoomTree.error(call.line(), "unknown function");
            };
            if (call.arguments().size() != count) throw LoomTree.error(call.line(), "argument count");
            if (r + count > 9) throw LoomTree.error(call.line(), "expression limit");
            boolean math = name.startsWith("math.");
            Type input = math || name.equals("log.tail") ? INT : TEXT;
            for (int i = 0; i < count; i++) require(value(call.arguments().get(i),r+i+1),input,call.line());
            boolean numeric = math || name.equals("time.tick") || name.equals("time.day");
            Slot heap = numeric ? slot(INT, true) : null;
            if (numeric) store(heap, 12);
            if (input == INT && count == 2) {
                Slot right = slot(INT, true);
                store(right, r + 2);
                invoke("str_decimal", r + 1, 1, true);
                load(r + 2, right);
                slots--;
                invoke("str_decimal", r + 2, 1, true);
            } else if (input == INT) invoke("str_decimal", r + 1, 1, true);
            s.line("ADDI r" + r + ",r0," + code.string("std/" + name));
            invoke("mpm_call" + count, r, count + 1, true);
            if (!numeric) return TEXT;
            invoke("str_number", r, 1, true);
            load(12, heap);
            slots--;
            return INT;
        }

        private Type call(Call c, int r) {
            Routine target;
            var args = new ArrayList<Type>();
            if (c.construct()) {
                Shape shape = c.target() instanceof Name n ? unit.classes.get(n.id())
                        : c.target() instanceof Field f && imported(f) != null ? imported(f).classes.get(f.name()) : null;
                if (shape == null) throw LoomTree.error(c.line(), "unknown class");
                allocate(r, shape.fields.size() * 8);
                for (Member field : shape.fields.values()) s.line("SD r0,r" + r + "," + field.offset);
                target = shape.methods.get("constructor");
                if (target == null) {
                    if (!c.arguments().isEmpty()) throw LoomTree.error(c.line(), "argument count");
                    return shape;
                }
                args.add(shape);
            } else if (c.target() instanceof Field f && imported(f) != null) {
                target = imported(f).functions.get(f.name());
            } else if (c.target() instanceof Field f) {
                if (f.base() instanceof Name ns && ns.id().equals("io") && lookup(ns) == null && WideInteger.type(f.name())) {
                    if (c.arguments().size() != 1) throw LoomTree.error(c.line(), "argument count");
                    Type arg = value(c.arguments().getFirst(),r);
                    if (arg != INT && arg != TEXT && !wide(arg)) throw LoomTree.error(c.line(),"integer required");
                    asText(arg,r,c.line());
                    s.move(r+1,r);
                    s.line("ADDI r"+r+",r0,"+code.string("std/io."+f.name()));
                    invoke("mpm_call1",r,2,true);
                    return Scalar.valueOf(f.name().toUpperCase(java.util.Locale.ROOT));
                }
                if (installed() && f.base() instanceof Name name && lookup(name) == null
                        && List.of("math","time","log","resource","item").contains(name.id()))
                    return intrinsic(name.id() + "." + f.name(), c, r);
                if (f.base() instanceof Name name && name.id().equals("vm")) return memory(c, f.name(), r);
                if (f.base() instanceof Name name && name.id().equals("fs")) return file(c, f.name(), r);
                if (f.base() instanceof Name name && name.id().equals("mpm") && f.name().equals("call")) {
                    int count = c.arguments().size();
                    if (count < 1 || count > 5) throw LoomTree.error(c.line(), "argument count");
                    var types = new Type[count];
                    java.util.Arrays.fill(types, TEXT);
                    return builtin(c, "mpm_call" + (count - 1), r, TEXT, types);
                }
                if (f.base() instanceof Name name && name.id().equals("text")) return text(c, f.name(), r);
                if (f.base() instanceof Name n && f.name().equals("new")) {
                    if (n.id().equals("vec")) return builtin(c, "vec_new", r, VEC, INT);
                    if (n.id().equals("map")) return builtin(c, "map_new", r, MAP, INT);
                }
                Type receiver = value(f.base(), r);
                if (receiver instanceof Endpoint endpoint) return endpoint(endpoint, f.name(), c, r);
                if (receiver == VEC || receiver == MAP) return collection(c, receiver, f.name(), r);
                if (!(receiver instanceof Shape shape) || f.name().equals("constructor"))
                    throw LoomTree.error(c.line(), "invalid receiver");
                target = shape.methods.get(f.name());
                args.add(receiver);
            } else if (c.target() instanceof Name name) {
                target = unit.functions.get(name.id());
                if (target == null && installed() && (name.id().equals("bind") || name.id().equals("bindAll"))) {
                    if (c.arguments().isEmpty() && name.id().equals("bindAll"))
                        s.line("ADDI r" + r + ",r0," + code.string("*"));
                    else if (c.arguments().size() == 1) require(value(c.arguments().getFirst(),r),TEXT,c.line());
                    else throw LoomTree.error(c.line(), "argument count");
                    return endpointCall("bindAll", List.of(), r, Endpoint.SET, c.line());
                }
            }
            else throw LoomTree.error(c.line(), "call target");
            if (target == null) throw LoomTree.error(c.line(), "unknown name");
            boolean sequence = target.module.path.equals("/os/lib/std/sequence.ls");
            boolean industrial = sequence || target.module.path.equals("/os/lib/std/transfer.ls");
            for (Expr arg : c.arguments()) {
                int reg = r + args.size();
                Type type = value(arg, reg);
                if (industrial && type instanceof Endpoint) type = TEXT;
                if (sequence && args.size() == 1 && type == INT) {
                    invoke("str_decimal", reg, 1, true);
                    type = TEXT;
                }
                args.add(type);
            }
            if (sequence && args.size() == 3 && target.fn.params().size() == 4) {
                if (r + 3 > 9) throw LoomTree.error(c.line(), "expression limit");
                s.constant(r + 3, 1);
                args.add(INT);
            }
            Type result = target.specialize(args, c.line());
            invoke(target.entry, r, args.size(), false);
            return result;
        }

        private Type collection(Call c, Type receiver, String method, int r) {
            boolean vector = receiver == VEC;
            Type key = vector ? INT : TEXT;
            String label = (vector ? "vec_" : "map_") + method;
            if (vector && method.equals("push")) return nativeCall(c, label, r, 1, INT, INT);
            if (vector && method.equals("pop")) return nativeCall(c, label, r, 1, INT);
            if (!vector && (method.equals("has") || method.equals("delete")))
                return nativeCall(c, label, r, 1, BOOL, TEXT);
            return switch (method) {
                case "get" -> nativeCall(c, label, r, 1, INT, key);
                case "set" -> nativeCall(c, label, r, 1, INT, key, INT);
                case "free" -> nativeCall(c, label, r, 1, VOID);
                default -> throw LoomTree.error(c.line(), "unknown collection method");
            };
        }

        private Type memory(Call c, String method, int r) {
            return switch (method) {
                case "address" -> builtin(c, "vm_address", r, INT, TEXT);
                case "alloc" -> c.arguments().size() == 2 ? builtin(c, "vm_named", r, INT, TEXT, INT)
                        : builtin(c, "vm_alloc", r, INT, INT);
                case "free" -> builtin(c, "vm_free", r, VOID, INT);
                case "readU8", "readU32" -> builtin(c, "vm_" + method, r, INT, INT);
                case "writeU8", "writeU32" -> builtin(c, "vm_" + method, r, INT, INT, INT);
                default -> throw LoomTree.error(c.line(), "unknown vm method");
            };
        }

        private Type builtin(Call c, String label, int r, Type result, Type... args) {
            return nativeCall(c, label, r, 0, result, args);
        }

        private Type nativeCall(Call c, String label, int r, int receivers, Type result, Type... args) {
            if (c.arguments().size() != args.length) throw LoomTree.error(c.line(), "argument count");
            for (int i = 0; i < args.length; i++) require(value(c.arguments().get(i), r + receivers + i), args[i], c.line());
            invoke(label, r, receivers + args.length, true);
            return result;
        }

        private Type file(Call c, String method, int r) {
            return switch (method) {
                case "read", "write" -> builtin(c, "fs_" + method, r, INT, TEXT, INT, INT, INT);
                case "commit", "abort" -> builtin(c, "fs_" + method, r, INT, TEXT);
                default -> throw LoomTree.error(c.line(), "unknown fs method");
            };
        }

        private Type text(Call c, String method, int r) {
            if (method.equals("decimal") && c.arguments().size()==1) {
                Type arg = value(c.arguments().getFirst(),r);
                if (!wide(arg)) require(arg,INT,c.line());
                asText(arg,r,c.line());
                return TEXT;
            }
            return switch (method) {
                case "size" -> builtin(c, "text_size", r, INT, TEXT);
                case "byteAt", "encode" -> builtin(c, "text_" + method, r, INT, TEXT, INT);
                case "decode" -> builtin(c, "text_decode", r, TEXT, INT, INT);
                case "concat" -> builtin(c, "str_concat", r, TEXT, TEXT, TEXT);
                case "compare" -> builtin(c, "str_compare", r, INT, TEXT, TEXT);
                case "slice" -> builtin(c, "str_slice", r, TEXT, TEXT, INT, INT);
                case "char" -> builtin(c, "str_char", r, TEXT, TEXT, INT);
                case "code" -> builtin(c, "str_code", r, INT, TEXT, INT);
                case "number" -> builtin(c, "str_number", r, INT, TEXT);
                case "fromCodePoint" -> builtin(c, "str_" + method, r, TEXT, INT);
                default -> throw LoomTree.error(c.line(), "unknown text method");
            };
        }

        private void invoke(String label, int r, int count, boolean runtime) {
            var saved = save(r - 1);
            for (int i = 0; i < count; i++) s.move(i + 1, r + i);
            if (runtime) s.runtime(label);
            else s.line("JAL r14," + label);
            if (!runtime || !(label.equals("str_compare") || label.equals("text_size") || label.equals("text_byteAt"))) {
                code.heap = code.errors = true;
                s.line("BNE r11,r0," + failure);
            }
            restore(saved, r);
        }

        private void restore(List<Slot> saved, int r) {
            s.move(r, 1);
            for (int i = 1; i < r; i++) load(i, saved.get(i - 1));
            slots -= saved.size();
        }

        private List<Slot> save(int count) {
            var saved = new ArrayList<Slot>();
            for (int i = 1; i <= count; i++) {
                Slot temp = slot(INT, false);
                store(temp, i);
                saved.add(temp);
            }
            return saved;
        }

        private void print(Expr expr) {
            if (expr instanceof Literal l && l.value() instanceof String str) {
                s.print(str + "\n");
                return;
            }
            if (expr instanceof Call c && c.target() instanceof Name n && n.id().equals("readLine")
                    && !c.construct() && c.arguments().isEmpty()) {
                s.echo();
                return;
            }
            Type type = expression(expr, 1, true);
            if (type instanceof Pieces parts) {
                var saved = save(parts.parts.size());
                for (int i = 0; i < saved.size(); i++) {
                    load(1, saved.get(i));
                    display(parts.parts.get(i), i == saved.size() - 1, expr.line());
                }
                slots -= saved.size();
            } else display(type, true, expr.line());
        }

        private void display(Type type, boolean newline, int line) {
            String suffix = newline ? "\n" : "";
            if (type == INT) {
                code.decimal = true;
                s.line("JAL r14," + (newline ? "decimal" : "digits"));
            } else if (type == BOOL) {
                String no = code.label(), end = code.label();
                s.line("BEQ r1,r0," + no);
                s.print("true" + suffix);
                s.jump(end);
                s.mark(no);
                s.print("false" + suffix);
                s.mark(end);
            } else if (type == ERROR) {
                code.display = true;
                s.line("JAL r14,show");
                if (newline) s.print("\n");
            } else if (type == TEXT || wide(type)) {
                s.runtime("str_print");
                if (newline) s.print("\n");
            } else throw LoomTree.error(line, "print requires scalar");
        }
    }
}
