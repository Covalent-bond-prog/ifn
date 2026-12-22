package com.covalent.ifn.loom;

import com.covalent.ifn.loom.k0.WideInteger;
import java.math.BigInteger;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LoomScript {
    public interface Runtime {
        void step();

        Object library(String name);

        void print(String value);

        void allocate(int bytes);

        Object io(
                String op, Object source, Object target, String item, long quantity, long timeout);

        default Object wideIo(String op, Object source, Object target, String item, BigInteger count, long timeout) {
            if (count.signum() <= 0 || count.bitLength() > 63) throw fault("E_RANGE");
            return io(op,source,target,item,count.longValueExact(),timeout);
        }

        long tick();
    }

    public interface Native {
        Object call(List<Object> args);
    }

    public interface Obj {
        Object get(String key);
    }

    public static final class Fault extends RuntimeException {
        public Fault(String message) {
            super(message, null, false, false);
        }
    }

    public static Fault fault(String code) {
        return new Fault(code);
    }

    static void check(boolean test, String error) {
        if (!test) throw fault(error);
    }

    private record Wide(String type, String value) {}

    static BigInteger quantity(Object v) {
        return v instanceof BigInteger big ? big : v instanceof Wide w ? new BigInteger(w.value) : BigInteger.valueOf(integer(v));
    }

    public static long integer(Object v) {
        if (v instanceof Wide w) {
            try { return Long.parseLong(w.value); }
            catch (NumberFormatException overflow) { throw fault("E_RANGE"); }
        }
        if (v instanceof BigInteger big) {
            try { return big.longValueExact(); }
            catch (ArithmeticException overflow) { throw fault("E_RANGE"); }
        }
        if (v instanceof Number n) return n.longValue();
        throw fault("E_INTEGER");
    }

    static String string(Object v) {
        if (v instanceof String s) return s;
        throw fault("E_STRING");
    }

    public static Object arg(List<Object> a, int i) {
        if (a.size() <= i) throw fault("E_ARITY");
        return a.get(i);
    }

    static Native fn(int arity, Native impl) {
        return a -> {
            check(a.size() == arity, "E_ARITY");
            return impl.call(a);
        };
    }

    public static String display(Object v) {
        if (v instanceof Wide w) return w.value;
        if (v instanceof String || v instanceof Number || v instanceof Boolean || v == null)
            return String.valueOf(v);
        if (v instanceof Map) return "[object]";
        if (v instanceof List l) return "[array " + l.size() + "]";
        return "[handle]";
    }

    private static boolean truth(Object v) {
        if (v instanceof Wide w) return !w.value.equals("0");
        return v != null
                && !Boolean.FALSE.equals(v)
                && !(v instanceof Number n && n.longValue() == 0)
                && !"".equals(v);
    }

    private static final class Env {
        final Env parent;
        final Runtime rt;
        Map<String, Object> vars = Collections.emptyMap();
        Set<String> fixed = Collections.emptySet();

        Env(Env parent, Runtime rt) {
            this.parent = parent;
            this.rt = rt;
        }

        Env child() {
            return new Env(this, rt);
        }

        Env scope(String key) {
            for (Env e = this; e != null; e = e.parent) if (e.vars.containsKey(key)) return e;
            throw fault("E_NAME " + key);
        }

        Object receiver() {
            for (Env e = this; e != null; e = e.parent)
                if (e.vars.containsKey("this")) return e.vars.get("this");
            return null;
        }

        void declare(String key, Object value, boolean constant) {
            if (vars.isEmpty()) vars = new HashMap<>();
            else if (vars.containsKey(key)) throw fault("E_DUP_NAME " + key);
            vars.put(key, value);
            if (constant) {
                if (fixed.isEmpty()) fixed = new HashSet<>();
                fixed.add(key);
            }
        }
    }

    interface Expr {
        Object eval(Env e);

        default Expr reference(Env e) {
            throw fault("E_ASSIGN");
        }

        default void set(Env e, Object value) {
            throw fault("E_ASSIGN");
        }
    }

    interface Numeric extends Expr {
        long number(Env e);
        default Object eval(Env e) { return number(e); }
    }

    private record Arithmetic(Expr left, char op, Expr right) implements Numeric {
        public long number(Env e) {
            e.rt.step();
            long x, y;
            if (left instanceof Numeric a) {
                x = a.number(e);
                y = right instanceof Numeric b ? b.number(e) : integer(right.eval(e));
            } else {
                Object first = left.eval(e);
                Object second = right.eval(e);
                x = integer(first);
                y = integer(second);
            }
            return calculate(op,x,y);
        }
    }

    private static long calculate(char op, long x, long y) {
        if ((op=='/' || op=='%') && y==0) throw fault("E_DIV_ZERO");
        return switch (op) {
            case '+' -> x+y;
            case '-' -> x-y;
            case '*' -> x*y;
            case '/' -> x/y;
            case '%' -> x%y;
            default -> throw fault("E_OPERATOR");
        };
    }

    record Name(String key) implements Expr {
        public Expr reference(Env e) {
            return this;
        }

        public Object eval(Env e) {
            return e.scope(key).vars.get(key);
        }

        public void set(Env e, Object v) {
            Env s = e.scope(key);
            if (s.fixed.contains(key)) throw fault("E_CONST " + key);
            s.vars.put(key, v);
        }
    }

    record Field(Expr obj, Expr key) implements Expr {
        public Expr reference(Env e) {
            Object target = obj.eval(e), field = key.eval(e);
            return new Field(ignored -> target, ignored -> field);
        }

        public Object eval(Env e) {
            return member(obj.eval(e), key.eval(e));
        }

        @SuppressWarnings("unchecked")
        public void set(Env e, Object value) {
            Object o = obj.eval(e), k = key.eval(e);
            if (o instanceof Instance i) o = i.fields;
            if (o instanceof Map m) {
                String name = string(k);
                if (!m.containsKey(name)) {
                    check(m.size() < 256, "E_SIZE");
                    e.rt.allocate(16);
                }
                m.put(name, value);
            } else if (o instanceof ArrayList l) {
                int n = index(k, l.size());
                l.set(n, value);
            } else throw fault("E_READONLY");
        }
    }

    private static int index(Object key, int size) {
        long i = integer(key);
        check(i >= 0 && i < size, "E_OOB");
        return (int) i;
    }

    static Object member(Object o, Object k) {
        if (o instanceof Obj obj && k instanceof String key) return obj.get(key);
        if (o instanceof Map<?, ?> map) return map.get(string(k));
        if (o instanceof List<?> l)
            return "length".equals(k) ? (long) l.size() : l.get(index(k, l.size()));
        if (o instanceof String s && "length".equals(k)) return (long) s.length();
        throw fault("E_FIELD " + display(k));
    }

    private interface Stmt {
        void run(Env e);
    }

    private record Body(List<Stmt> lines) implements Stmt {
        public void run(Env env) {
            Env e = env.child();
            for (Stmt s : lines) {
                e.rt.step();
                s.run(e);
            }
        }
    }

    private static final class Flow extends RuntimeException {
        final String kind;
        final Object value;

        Flow(String kind, Object value) {
            super(null, null, false, false);
            this.kind = kind;
            this.value = value;
        }
    }

    private record Function(List<String> params, Stmt body) {
        Native bind(Env captured, Object self) {
            return new Bound(this, captured, self);
        }
    }

    private record Bound(Function function, Env captured, Object self) implements Native {
        public Object call(List<Object> args) {
            var params = function.params;
            check(args.size() == params.size(), "E_ARITY");
            Env e = captured.child();
            e.declare("this", self, true);
            for (int i = 0; i < params.size(); i++) e.declare(params.get(i), args.get(i), false);
            try {
                e.rt.step();
                function.body.run(e);
            } catch (Flow f) {
                if (f.kind.equals("return")) return f.value;
                throw fault("E_LOOP");
            }
            return null;
        }
    }

    static int retained(Collection<Native> roots) {
        var seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        Deque<Object> todo = new LinkedList<>(roots);
        int bytes = 0;
        while (!todo.isEmpty()) {
            Object v = todo.removeFirst();
            if (v == null || !seen.add(v)) continue;
            if (v instanceof Bound b) {
                todo.add(b.captured);
                todo.add(b.self);
            } else if (v instanceof Env e) {
                todo.add(e.parent);
                todo.addAll(e.vars.values());
            } else if (v instanceof Instance i) {
                bytes += 32;
                todo.add(i.fields);
                todo.add(i.type.env);
            } else if (v instanceof Map<?, ?> m) {
                bytes += 16 + 16 * m.size();
                todo.addAll(m.values());
            } else if (v instanceof List<?> l) {
                bytes += 16 + 8 * l.size();
                todo.addAll(l);
            } else if (v instanceof String s) bytes += s.length();
        }
        return bytes;
    }

    private record Klass(Map<String, Function> methods, Env env) {
        Object make(List<Object> args) {
            env.rt.allocate(32);
            Instance obj = new Instance(this, new HashMap<>());
            var ctor = methods.get("constructor");
            if (ctor != null) ctor.bind(env, obj).call(args);
            else check(args.isEmpty(), "E_ARITY");
            return obj;
        }
    }

    private record Instance(Klass type, Map<String, Object> fields) implements Obj {
        public Object get(String s) {
            if (fields.containsKey(s)) return fields.get(s);
            var method = type.methods.get(s);
            if (method == null) throw fault("E_METHOD " + s);
            return method.bind(type.env, this);
        }
    }

    private final Body program;

    public LoomScript(String source) {
        check(source.length() <= 16384, "E_SOURCE_SIZE");
        try {
            Parser p = new Parser(source);
            program = p.body(false);
        } catch (StackOverflowError overflow) {
            throw fault("E_NESTING");
        }
    }

    public void run(Runtime rt, Map<String, Object> globals) {
        Env e = new Env(null, rt);
        globals.forEach((k, v) -> e.declare(k, v, true));
        try {
            program.run(e);
        } catch (Flow f) {
            if (!f.kind.equals("return")) throw fault("E_LOOP");
        }
    }

    public Obj module(Runtime rt, Map<String, Object> globals) {
        Env global = new Env(null, rt);
        globals.forEach((k, v) -> global.declare(k, v, true));
        Env scope = global.child();
        for (Stmt line : program.lines) {
            rt.step();
            line.run(scope);
        }
        return key -> {
            if (!scope.vars.containsKey(key)) throw fault("E_EXPORT " + key);
            return scope.vars.get(key);
        };
    }

    public static List<String> imports(String source) {
        Parser p = new Parser(source);
        Set<String> names = new LinkedHashSet<>();
        while (!p.cur().isEmpty()) {
            if (p.take("import")) names.add(p.literal(p.pop()));
            else p.pop();
        }
        return List.copyOf(names);
    }

    private static Wide wide(String kind, String op, List<String> args, Env e) {
        try {
            String result = WideInteger.evaluate(kind,op,args);
            e.rt.allocate(16 + result.length());
            return new Wide(kind,result);
        } catch (java.io.IOException failure) { throw fault(failure.getMessage()); }
    }

    private static Object binary(String op, Object a, Object b, Env e) {
        if (op.equals("+") && (a instanceof String || b instanceof String)) {
            String x = display(a), y = display(b);
            check(x.length() + y.length() <= 8192, "E_SIZE");
            e.rt.allocate(x.length() + y.length());
            return x + y;
        }
        if (a instanceof Wide || b instanceof Wide) {
            String kind = a instanceof Wide w ? w.type : ((Wide)b).type;
            if (!(a instanceof Wide || a instanceof Long) || !(b instanceof Wide || b instanceof Long)
                    || b instanceof Wide w && !w.type.equals(kind)) throw fault("E_INTEGER");
            var operands = List.of(display(a),display(b));
            if (op.length()==1 && "+-*/%".contains(op)) return wide(kind,op,operands,e);
            int cmp = Integer.parseInt(wide(kind,"cmp",operands,e).value);
            return switch (op) {
                case "==", "===" -> cmp == 0;
                case "!=", "!==" -> cmp != 0;
                case "<" -> cmp < 0;
                case ">" -> cmp > 0;
                case "<=" -> cmp <= 0;
                case ">=" -> cmp >= 0;
                default -> throw fault("E_OPERATOR");
            };
        }
        if (op.equals("==") || op.equals("!=") || op.equals("===") || op.equals("!==")) {
            boolean equal =
                    a == b
                            || (a instanceof String || a instanceof Number || a instanceof Boolean)
                                    && a.equals(b);
            return op.startsWith("!") ? !equal : equal;
        }
        long x = integer(a), y = integer(b);
        return switch (op) {
            case "+", "-", "*", "/", "%" -> calculate(op.charAt(0),x,y);
            case "<" -> x < y;
            case ">" -> x > y;
            case "<=" -> x <= y;
            case ">=" -> x >= y;
            default -> throw fault("E_OPERATOR");
        };
    }

    private static final Pattern TOKEN =
            Pattern.compile(
                    "\\s+|//[^\\r"
                        + "\\n"
                        + "]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|[A-Za-z_$][\\w$]*|[0-9]+|===|!==|==|!=|=>|->|\\+\\+|--|\\+=|-=|<=|>=|&&|\\|\\||.");

    private static final class Parser {
        final List<String> tokens = new ArrayList<>();
        final List<Integer> lines = new ArrayList<>();
        int p;

        Parser(String src) {
            Matcher m = TOKEN.matcher(LoomEncoding.source(src));
            int line = 1;
            while (m.find()) {
                String s = m.group();
                if (!s.isBlank() && !s.startsWith("//") && !s.startsWith("/*")) {
                    tokens.add(s);
                    lines.add(line);
                }
                line += (int) s.chars().filter(c -> c == '\n').count();
            }
            tokens.add("");
            lines.add(line);
        }

        String cur() {
            return tokens.get(p);
        }

        String pop() {
            if (cur().isEmpty()) throw bad("unexpected EOF");
            return tokens.get(p++);
        }

        boolean take(String t) {
            if (!cur().equals(t)) return false;
            p++;
            return true;
        }

        void need(String t) {
            if (!take(t)) throw bad("expected " + t);
        }

        Fault bad(String s) {
            return fault("LoomScript line " + lines.get(p) + " · " + s);
        }

        String name() {
            if (!cur().matches("[A-Za-z_$][\\w$]*")) throw bad("identifier");
            return pop();
        }

        Body body(boolean braces) {
            List<Stmt> result = new ArrayList<>();
            while (!cur().isEmpty() && !(braces && cur().equals("}"))) result.add(statement());
            if (braces) need("}");
            return new Body(result);
        }

        Stmt block() {
            need("{");
            return body(true);
        }

        List<String> params() {
            need("(");
            var names = new ArrayList<String>();
            if (!take(")")) {
                do {
                    names.add(name());
                    if (take(":")) name();
                } while (take(","));
                need(")");
            }
            if (take("->")) name();
            return names;
        }

        Stmt statement() {
            if (take(";")) return e -> {};
            if (cur().equals("{")) return block();
            if (take("import")) {
                String mod = literal(pop());
                String alias =
                        take("as")
                                ? name()
                                : mod.substring(mod.lastIndexOf('/') + 1).split("\\.")[0];
                take(";");
                return e -> e.declare(alias, e.rt.library(mod), true);
            }
            if (take("function") || take("fn")) {
                String id = name();
                Function f = new Function(params(), block());
                return e -> e.declare(id, f.bind(e, null), true);
            }
            if (take("class")) {
                String id = name();
                need("{");
                var methods = new HashMap<String, Function>();
                while (!take("}")) {
                    String n = name();
                    methods.put(n, new Function(params(), block()));
                }
                return e -> e.declare(id, new Klass(methods, e), true);
            }
            if (take("if")) {
                Expr cond = paren();
                Stmt yes = statement(), no = take("else") ? statement() : e -> {};
                return e -> {
                    if (truth(cond.eval(e))) yes.run(e);
                    else no.run(e);
                };
            }
            if (take("while")) {
                Expr cond = paren();
                Stmt body = statement();
                return e -> {
                    while (truth(cond.eval(e))) {
                        e.rt.step();
                        if (!iteration(body, e)) break;
                    }
                };
            }
            if (take("for")) return loop();
            if (take("wait")) {
                need("(");
                Expr condition = expr();
                need(",");
                Expr timeout = expr();
                need(")");
                take(";");
                return e -> {
                    long n = integer(timeout.eval(e));
                    check(n > 0 && n <= 72000, "E_TIMEOUT_RANGE");
                    long deadline = e.rt.tick() + n;
                    while (!truth(condition.eval(e))) {
                        e.rt.step();
                        if (e.rt.tick() >= deadline) throw fault("E_TIMEOUT");
                    }
                };
            }
            if (Set.of("io", "supply", "craft").contains(cur()) && !tokens.get(p+1).equals(".")) {
                String operation = pop();
                Expr first = expr(), dest = null;
                if (operation.equals("io")) {
                    need("to");
                    dest = expr();
                }
                Expr item = first;
                if (!operation.equals("craft")) {
                    need("with");
                    item = expr();
                }
                need("x");
                Expr count = expr();
                Expr timeout = take("timeout") ? expr() : e -> 200L;
                take(";");
                Expr target = dest, material = item;
                return e ->
                        e.rt.wideIo(
                                operation,
                                operation.equals("io") ? first.eval(e) : null,
                                operation.equals("supply")
                                        ? first.eval(e)
                                        : target == null ? null : target.eval(e),
                                string(material.eval(e)),
                                quantity(count.eval(e)),
                                integer(timeout.eval(e)));
            }
            if (take("try")) {
                Stmt action = block();
                String var = null;
                Stmt recover = null;
                if (take("catch")) {
                    need("(");
                    var = name();
                    need(")");
                    recover = block();
                }
                Stmt cleanup = take("finally") ? block() : null;
                if (recover == null && cleanup == null) throw bad("catch/finally");
                String n = var;
                Stmt handler = recover;
                return e -> {
                    try {
                        action.run(e);
                    } catch (Fault ex) {
                        if (handler == null) throw ex;
                        Env h = e.child();
                        h.declare(n, ex.getMessage(), true);
                        handler.run(h);
                    } finally {
                        if (cleanup != null) cleanup.run(e);
                    }
                };
            }
            if (cur().equals("break") || cur().equals("continue")) {
                String k = pop();
                take(";");
                return e -> {
                    throw new Flow(k, null);
                };
            }
            if (take("return")) {
                Expr v = cur().equals(";") || cur().equals("}") ? e -> null : expr();
                take(";");
                return e -> {
                    throw new Flow("return", v.eval(e));
                };
            }
            if (take("print")) {
                Expr v = expr();
                take(";");
                return e -> e.rt.print(display(v.eval(e)));
            }
            if (cur().equals("let") || cur().equals("const")) {
                boolean fixed = pop().equals("const");
                String id = name();
                String kind = take(":") ? name() : null;
                Expr v;
                if (kind != null) { need("="); v = wideValue(kind); }
                else v = take("=") ? expr() : e -> null;
                take(";");
                return e -> e.declare(id, v.eval(e), fixed);
            }
            Expr v = expr();
            take(";");
            return e -> v.eval(e);
        }

        boolean iteration(Stmt body, Env e) {
            try {
                body.run(e);
                return true;
            } catch (Flow f) {
                if (f.kind.equals("return")) throw f;
                return f.kind.equals("continue");
            }
        }

        Stmt loop() {
            need("(");
            boolean fixed = take("const");
            if (!fixed) need("let");
            String id = name();
            if (take("of")) {
                Expr collection = expr();
                need(")");
                Stmt b = statement();
                return e -> {
                    Object v = collection.eval(e);
                    if (!(v instanceof List<?> values)) throw fault("E_ITERABLE");
                    for (Object i : values) {
                        e.rt.step();
                        Env child = e.child();
                        child.declare(id, i, fixed);
                        if (!iteration(b, child)) break;
                    }
                };
            }
            need("=");
            Expr init = expr();
            need(";");
            Expr cond = expr();
            need(";");
            Expr increment = expr();
            need(")");
            Stmt b = statement();
            return e -> {
                Env child = e.child();
                child.declare(id, init.eval(e), fixed);
                while (truth(cond.eval(child))) {
                    e.rt.step();
                    if (!iteration(b, child)) break;
                    increment.eval(child);
                }
            };
        }

        Expr paren() {
            need("(");
            Expr v = expr();
            need(")");
            return v;
        }

        Expr expr() {
            Expr left = op(0);
            if (cur().equals("=") || cur().equals("+=") || cur().equals("-=")) {
                String o = pop();
                String compound = o.length()==2 ? o.substring(0,1) : null;
                Expr r = expr();
                return e -> {
                    Expr ref = left.reference(e);
                    Object before = compound == null ? null : ref.eval(e);
                    Object v = r.eval(e);
                    if (compound != null) v = binary(compound, before, v, e);
                    ref.set(e, v);
                    return v;
                };
            }
            return left;
        }

        static final List<Set<String>> PRE =
                List.of(
                        Set.of("||"),
                        Set.of("&&"),
                        Set.of("==", "!=", "===", "!=="),
                        Set.of("<", ">", "<=", ">="),
                        Set.of("+", "-"),
                        Set.of("*", "/", "%"));

        Expr op(int level) {
            if (level == PRE.size()) return unary();
            Expr left = op(level + 1);
            while (PRE.get(level).contains(cur())) {
                Expr a = left;
                String o = pop();
                Expr b = op(level + 1);
                if (a instanceof Numeric && b instanceof Numeric && "+-*/%".contains(o)) {
                    left = new Arithmetic(a,o.charAt(0),b);
                    continue;
                }
                left =
                        e -> {
                            e.rt.step();
                            Object x = a.eval(e);
                            return switch (o) {
                                case "||" -> truth(x) ? x : b.eval(e);
                                case "&&" -> truth(x) ? b.eval(e) : x;
                                default -> binary(o, x, b.eval(e), e);
                            };
                        };
            }
            return left;
        }

        Expr unary() {
            if (take("!")) {
                Expr a = unary();
                return e -> !truth(a.eval(e));
            }
            if (take("-")) {
                Expr a = unary();
                return e -> -integer(a.eval(e));
            }
            boolean construct = take("new");
            Expr a = atom();
            while (true) {
                if (take(".")) {
                    String k = name();
                    a = new Field(a, e -> k);
                } else if (take("[")) {
                    Expr k = expr();
                    need("]");
                    a = new Field(a, k);
                } else if (take("(")) {
                    Expr callee = a;
                    var args = elements(")");
                    boolean make = construct;
                    construct = false;
                    a =
                            e -> {
                                e.rt.step();
                                Object fn = callee.eval(e);
                                var av = values(args, e);
                                if (make && fn instanceof Klass c) return c.make(av);
                                if (!make && fn instanceof Native f) return f.call(av);
                                throw fault("E_CALL");
                            };
                } else if (cur().equals("++") || cur().equals("--")) {
                    Expr v = a;
                    int d = pop().equals("++") ? 1 : -1;
                    a =
                            e -> {
                                Expr ref = v.reference(e);
                                long old = integer(ref.eval(e));
                                ref.set(e, old + d);
                                return old;
                            };
                } else break;
            }
            if (construct) throw bad("constructor arguments");
            return a;
        }

        List<Expr> elements(String end) {
            List<Expr> list = new ArrayList<>();
            if (!take(end)) {
                do {
                    list.add(expr());
                } while (take(","));
                need(end);
            }
            return list;
        }

        List<Object> values(List<Expr> items, Env e) {
            var list = new ArrayList<>();
            for (var i : items) list.add(i.eval(e));
            return list;
        }

        String literal(String s) {
            if (s.length() < 2 || !s.startsWith("\"") && !s.startsWith("'")) throw bad("string");
            try {
                return s.substring(1, s.length() - 1).translateEscapes();
            } catch (IllegalArgumentException ex) {
                throw bad("escape");
            }
        }

        Expr wideValue(String kind) {
            if (!WideInteger.type(kind)) throw bad("unknown integer type");
            int saved = p;
            boolean negative = take("-");
            Expr value;
            if (cur().matches("[0-9]{19,}") && Set.of(")",";","}","").contains(tokens.get(p+1))) {
                String raw = (negative ? "-" : "") + pop();
                value = e -> raw;
            } else { p = saved; value = expr(); }
            return e -> wide(kind,"cast",List.of(display(value.eval(e))),e);
        }

        Expr atom() {
            if (cur().equals("io") && tokens.get(p+1).equals(".") && WideInteger.type(tokens.get(p+2))) {
                p += 2;
                String kind = name();
                need("(");
                Expr value = wideValue(kind);
                need(")");
                return value;
            }
            if (cur().equals("(")) {
                int saved = p;
                List<String> args = null;
                try {
                    args = params();
                } catch (Fault ignored) {
                }
                if (args != null && take("=>")) return arrow(args);
                p = saved;
                return paren();
            }
            if (take("[")) {
                var items = elements("]");
                return e -> {
                    e.rt.allocate(16 + items.size() * 8);
                    return values(items, e);
                };
            }
            if (take("{")) {
                Map<String, Expr> fields = new LinkedHashMap<>();
                if (!take("}")) {
                    do {
                        String k = cur().matches("[A-Za-z_$][\\w$]*") ? name() : literal(pop());
                        need(":");
                        fields.put(k, expr());
                    } while (take(","));
                    need("}");
                }
                return e -> {
                    e.rt.allocate(16 + fields.size() * 16);
                    Map<String, Object> map = new LinkedHashMap<>();
                    fields.forEach((k, x) -> map.put(k, x.eval(e)));
                    return map;
                };
            }
            if (take("true")) return e -> true;
            if (take("false")) return e -> false;
            if (take("null")) return e -> null;
            if (cur().startsWith("\"") || cur().startsWith("'")) {
                String s = literal(pop());
                return e -> s;
            }
            if (cur().matches("[0-9]+")) {
                try {
                    long v = Long.parseLong(pop());
                    return (Numeric) e -> v;
                } catch (NumberFormatException ex) {
                    throw bad("integer range");
                }
            }
            String n = name();
            if (take("=>")) return arrow(List.of(n));
            return new Name(n);
        }

        Expr arrow(List<String> args) {
            Stmt b;
            if (cur().equals("{")) b = block();
            else {
                Expr v = expr();
                b =
                        e -> {
                            throw new Flow("return", v.eval(e));
                        };
            }
            var f = new Function(args, b);
            return e -> f.bind(e, e.receiver());
        }
    }
}
