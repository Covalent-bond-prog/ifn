import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ScriptProgram {
    enum Op {
        PUSH, LOAD, STORE, POP, DUP, NEG, NOT, ADD, SUB, MUL, DIV, REM, LT, GT, LE, GE, EQ, NE,
        JUMP, JZ, JNZ, PRINT, PRINT_TEXT, ECHO, INPUT, YIELD, EXIT, CALL, RETURN, MATH, NUMBER, STRING, LENGTH
    }
    record Ins(Op op, int arg, Object value) {}
    static final class Function {
        final int entry, arity;
        int locals;
        Function(int entry, int arity) { this.entry = entry; this.arity = arity; }
    }
    private enum Kind { INT, BOOL, DYNAMIC }
    private record Variable(int index, boolean fixed, Kind kind) {}
    private record Loop(int next, List<Integer> breaks) {}
    private static final Set<String> RESERVED = Set.of("if", "else", "for", "while", "function", "fn", "return",
            "let", "const", "var", "true", "false", "break", "continue", "null", "undefined", "new", "class",
            "import", "this", "throw", "try", "catch", "finally", "console", "Math", "print", "yield", "exit", "readLine",
            "Number", "String", "NaN", "Infinity");
    private static final Map<String, Op> BINARY = Map.ofEntries(
            Map.entry("+", Op.ADD), Map.entry("-", Op.SUB), Map.entry("*", Op.MUL), Map.entry("/", Op.DIV),
            Map.entry("%", Op.REM), Map.entry("<", Op.LT), Map.entry(">", Op.GT), Map.entry("<=", Op.LE),
            Map.entry(">=", Op.GE), Map.entry("===", Op.EQ), Map.entry("!==", Op.NE), Map.entry("==", Op.EQ), Map.entry("!=", Op.NE));
    private final GuestSyntax in;
    private final boolean js;
    private final ArrayDeque<Map<String, Variable>> scopes = new ArrayDeque<>();
    private final Map<String, Function> functions = new HashMap<>();
    private final ArrayList<Ins> code = new ArrayList<>();
    private Function function;
    private Loop loop;
    private int globals;
    int globals() { return globals; }
    List<Ins> instructions() { return List.copyOf(code); }

    ScriptProgram(String source, boolean js) {
        this.js = js;
        in = new GuestSyntax(source, js ? GuestSyntax.Language.JS : GuestSyntax.Language.LS);
        scopes.push(new HashMap<>());
        while (!in.ended()) statement();
        emit(Op.EXIT, 0);
    }

    private int emit(Op op, int arg, Object value) {
        if (code.size() >= 2048) throw in.bad("program limit");
        code.add(new Ins(op, arg, value));
        return code.size() - 1;
    }
    private int emit(Op op, int arg) { return emit(op, arg, null); }
    private int emit(Op op) { return emit(op, 0); }
    private void patch(int index) { code.set(index, new Ins(code.get(index).op, code.size(), null)); }
    private void semi() {
        if (!in.take(";") && !in.ended() && !in.text().equals("}") && !in.newline()) throw in.bad("expected ;");
    }
    private String name() {
        if (RESERVED.contains(in.text()) || functions.containsKey(in.text())) throw in.bad("reserved name");
        return in.identifier();
    }
    private Variable resolve(String id) {
        for (var scope : scopes) {
            Variable variable = scope.get(id);
            if (variable != null) return variable;
        }
        throw in.bad("unknown name");
    }
    private Variable declare(String id, boolean fixed, Kind type) {
        int index = function == null ? globals++ : -(++function.locals);
        var variable = new Variable(index, fixed, type);
        if (scopes.peek().putIfAbsent(id, variable) != null) throw in.bad("duplicate name");
        return variable;
    }
    private void declaration() {
        boolean fixed = in.take("const");
        if (!fixed) in.need("let");
        String id = name();
        Kind type;
        if (js && !fixed && !in.text().equals("=")) {
            emit(Op.PUSH, 0, GuestJs.UNDEFINED);
            type = Kind.DYNAMIC;
        } else {
            in.need("=");
            type = expr();
        }
        emit(Op.STORE, declare(id, fixed, type).index);
    }
    private void assignment() {
        Variable variable = resolve(in.identifier());
        if (variable.fixed) throw in.bad("const assignment");
        String op = in.text();
        if (in.take("=")) {
            if (expr() != variable.kind) throw in.bad("type change");
        } else {
            if (!Set.of("+=", "-=", "++", "--").contains(op) && !(js && Set.of("*=", "/=").contains(op)))
                throw in.bad("expected assignment");
            in.pop();
            emit(Op.LOAD, variable.index);
            if (op.endsWith("=")) integer(expr());
            else {
                if (js) emit(Op.NUMBER);
                emit(Op.PUSH, 0, 1L);
            }
            integer(variable.kind);
            emit(BINARY.get(op.substring(0, 1)));
        }
        emit(Op.STORE, variable.index);
    }
    private void statement() {
        in.enter();
        if (in.take("{")) {
            scopes.push(new HashMap<>());
            while (!in.take("}")) statement();
            scopes.pop();
        } else if (in.take("if")) {
            condition();
            int no = emit(Op.JZ);
            branch();
            if (in.take("else")) {
                int end = emit(Op.JUMP);
                patch(no);
                branch();
                patch(end);
            } else patch(no);
        } else if (in.take("while")) {
            int start = code.size();
            condition();
            loop(start, emit(Op.JZ));
        } else if (in.take("for")) {
            in.need("(");
            scopes.push(new HashMap<>());
            if (!in.take(";")) {
                if (in.text().equals("let") || in.text().equals("const")) declaration();
                else assignment();
                in.need(";");
            }
            int start = code.size();
            if (!in.text().equals(";")) expr();
            else emit(Op.PUSH, 0, true);
            in.need(";");
            int stop = emit(Op.JZ), body = emit(Op.JUMP), increment = code.size();
            if (!in.text().equals(")")) assignment();
            in.need(")");
            emit(Op.JUMP, start);
            patch(body);
            loop(increment, stop);
            scopes.pop();
        } else if (js && in.take("function")) {
            function();
        } else if (!in.take(";")) {
            simple();
            semi();
        }
        in.leave();
    }
    private void condition() { in.need("("); expr(); in.need(")"); }
    private void branch() {
        scopes.push(new HashMap<>());
        statement();
        scopes.pop();
    }
    private void loop(int next, int stop) {
        Loop outer = loop;
        loop = new Loop(next, new ArrayList<>());
        branch();
        emit(Op.JUMP, next);
        patch(stop);
        loop.breaks.forEach(this::patch);
        loop = outer;
    }
    private void function() {
        if (scopes.size() != 1) throw in.bad("top-level functions only");
        String id = name();
        if (scopes.peek().containsKey(id)) throw in.bad("duplicate name");
        in.need("(");
        var params = new ArrayList<String>();
        if (!in.take(")")) {
            do { params.add(name()); } while (in.take(","));
            in.need(")");
        }
        int skip = emit(Op.JUMP);
        function = new Function(code.size(), params.size());
        functions.put(id, function);
        scopes.push(new HashMap<>());
        for (String param : params) {
            if (param.equals(id)) throw in.bad("parameter shadows function");
            declare(param, false, Kind.DYNAMIC);
        }
        in.need("{");
        while (!in.take("}")) statement();
        emit(Op.PUSH, 0, GuestJs.UNDEFINED);
        emit(Op.RETURN);
        scopes.pop();
        function = null;
        patch(skip);
    }
    private void simple() {
        if (in.text().equals("const") || in.text().equals("let")) declaration();
        else if (in.take("break")) {
            if (loop == null) throw in.bad("break outside loop");
            loop.breaks.add(emit(Op.JUMP));
        } else if (in.take("continue")) {
            if (loop == null) throw in.bad("continue outside loop");
            emit(Op.JUMP, loop.next);
        } else if (in.take("return")) {
            if (js && function == null) throw in.bad("return outside function");
            boolean empty = in.ended() || in.text().equals(";") || in.text().equals("}") || js && in.newline();
            if (js) {
                if (empty) emit(Op.PUSH, 0, GuestJs.UNDEFINED);
                else expr();
                emit(Op.RETURN);
            } else {
                if (!empty) integer(expr());
                emit(Op.EXIT, empty ? 0 : 1);
            }
        } else if (in.take("exit")) {
            in.need("("); integer(expr()); in.need(")"); emit(Op.EXIT, 1);
        } else if (in.take("yield")) {
            in.need("("); in.need(")"); emit(Op.YIELD);
        } else if (!js && in.take("print")) {
            if (in.quoted()) emit(Op.PRINT_TEXT, 0, in.string());
            else if (in.quotedInParens()) {
                in.need("("); emit(Op.PRINT_TEXT, 0, in.string()); in.need(")");
            }
            else if (in.take("readLine")) { in.need("("); in.need(")"); emit(Op.ECHO); }
            else emit(Op.PRINT, expr() == Kind.BOOL ? 1 : 0);
        } else if (js && in.take("console")) {
            in.need("."); in.need("log"); emit(Op.PRINT, arguments());
        } else if (js && functions.containsKey(in.text())) {
            expr(); emit(Op.POP);
        } else assignment();
    }

    private int arguments() {
        in.need("(");
        int count = 0;
        if (!in.take(")")) {
            do { expr(); count++; } while (in.take(","));
            in.need(")");
        }
        return count;
    }
    private void integer(Kind type) {
        if (type == Kind.BOOL) throw in.bad("integer required");
    }
    private Kind kind(Kind ls) { return js ? Kind.DYNAMIC : ls; }
    private static int priority(String op) {
        return switch (op) {
            case "||" -> 1;
            case "&&" -> 2;
            case "==", "!=", "===", "!==" -> 3;
            case "<", ">", "<=", ">=" -> 4;
            case "+", "-" -> 5;
            case "*", "/", "%" -> 6;
            default -> 0;
        };
    }
    private Kind expr() { return expr(1); }
    private Kind expr(int min) {
        in.enter();
        Kind left = primary();
        if (js && in.take(".")) { in.need("length"); emit(Op.LENGTH); }
        while (priority(in.text()) >= min) {
            String op = in.pop();
            int level = priority(op);
            if (level <= 2) {
                emit(Op.DUP);
                int skip = emit(level == 1 ? Op.JNZ : Op.JZ);
                emit(Op.POP);
                if (left != expr(level + 1)) throw in.bad("different operand types");
                patch(skip);
            } else {
                if (js && (op.equals("==") || op.equals("!="))) throw in.bad("use === or !==");
                Kind right = expr(level + 1);
                if (level == 3) {
                    if (left != right) throw in.bad("different operand types");
                } else { integer(left); integer(right); }
                emit(BINARY.get(op));
                left = kind(level < 5 ? Kind.BOOL : Kind.INT);
            }
        }
        in.leave();
        return left;
    }
    private Kind primary() {
        if (in.take("-")) { integer(expr(7)); emit(Op.NEG); return kind(Kind.INT); }
        if (in.take("!")) { expr(7); emit(Op.NOT); return kind(Kind.BOOL); }
        if (in.take("(")) {
            Kind type = expr();
            in.need(")");
            return type;
        }
        if (in.number()) {
            try {
                if (js) emit(Op.PUSH, 0, Double.parseDouble(in.text()));
                else emit(Op.PUSH, 0, Long.parseLong(in.text()));
            } catch (NumberFormatException invalid) { throw in.bad("number out of range"); }
            in.pop();
            return kind(Kind.INT);
        }
        if (in.text().equals("true") || in.text().equals("false")) {
            emit(Op.PUSH, 0, in.pop().equals("true"));
            return kind(Kind.BOOL);
        }
        if (js && in.quoted()) emit(Op.PUSH, 0, in.string());
        else if (js && in.take("null")) emit(Op.PUSH, 0, null);
        else if (js && in.take("undefined")) emit(Op.PUSH, 0, GuestJs.UNDEFINED);
        else if (js && in.take("NaN")) emit(Op.PUSH, 0, Double.NaN);
        else if (js && in.take("Infinity")) emit(Op.PUSH, 0, Double.POSITIVE_INFINITY);
        else if (js && (in.text().equals("Number") || in.text().equals("String"))) {
            String cast = in.pop();
            if (arguments() != 1) throw in.bad("conversion argument count");
            emit(cast.equals("Number") ? Op.NUMBER : Op.STRING);
        }
        else if (js && in.take("readLine")) { in.need("("); in.need(")"); emit(Op.INPUT); }
        else if (js && in.take("Math")) {
            in.need(".");
            String method = in.identifier();
            int arity = switch (method) {
                case "floor", "ceil", "abs", "sqrt" -> 1;
                case "min", "max", "pow" -> 2;
                default -> throw in.bad("unknown Math method");
            };
            if (arguments() != arity) throw in.bad("Math argument count");
            emit(Op.MATH, arity, method);
        } else if (functions.containsKey(in.text())) {
            Function target = functions.get(in.pop());
            if (arguments() != target.arity) throw in.bad("argument count");
            emit(Op.CALL, 0, target);
        } else {
            Variable variable = resolve(in.identifier());
            emit(Op.LOAD, variable.index);
            return variable.kind;
        }
        return Kind.DYNAMIC;
    }
}
