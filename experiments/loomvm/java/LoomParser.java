import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

final class LoomParser implements LoomTree {
    private static final Set<String> RESERVED = Set.of("if", "else", "for", "while", "function", "fn", "return",
            "let", "const", "var", "true", "false", "break", "continue", "null", "undefined", "new", "class",
            "import", "this", "throw", "try", "catch", "finally", "print", "yield", "exit", "readLine", "vm");
    private final GuestSyntax in;

    LoomParser(String source, boolean development) {
        in = new GuestSyntax(source, GuestSyntax.Language.LS, development);
    }

    Block program() {
        var body = new ArrayList<Statement>();
        while (!in.ended()) body.add(statement(true));
        return new Block(body);
    }

    private String name() {
        if (RESERVED.contains(in.text())) throw in.bad("reserved name");
        return in.identifier();
    }

    private Block block() {
        in.need("{");
        var body = new ArrayList<Statement>();
        while (!in.take("}")) body.add(statement(false));
        return new Block(body);
    }

    private void semi() {
        if (!in.take(";") && !in.ended() && !in.text().equals("}") && !in.newline()) throw in.bad("expected ;");
    }

    private Statement statement(boolean top) {
        in.enter();
        Statement result = parseStatement(top);
        in.leave();
        return result;
    }

    private Statement parseStatement(boolean top) {
        int line = in.line();
        if (in.take(";")) return new Block(List.of());
        if (in.take("import")) {
            if (!top) throw in.bad("top-level imports only");
            String path = in.string();
            String file = path.substring(path.lastIndexOf('/') + 1);
            String alias = in.take("as") ? name() : file.split("[.]", 2)[0];
            if (alias.isEmpty() || RESERVED.contains(alias)) throw in.bad("invalid module alias");
            semi();
            return new Import(line, path, alias);
        }
        if (in.text().equals("{")) return block();
        if (in.take("if")) {
            Expr test = parens();
            Statement yes = statement(false);
            return new Branch(test, yes, in.take("else") ? statement(false) : null);
        }
        if (in.take("while")) return new Loop(null, parens(), null, statement(false));
        if (in.take("for")) return loop();
        if (in.take("try")) {
            Block body = block();
            String id = null;
            Block handler = null;
            if (in.take("catch")) {
                in.need("(");
                id = name();
                in.need(")");
                handler = block();
            }
            Block cleanup = in.take("finally") ? block() : null;
            if (handler == null && cleanup == null) throw in.bad("expected catch or finally");
            return new Attempt(body, id, handler, cleanup);
        }
        if (in.take("function") || in.take("fn")) {
            if (!top) throw in.bad("top-level functions only");
            return new Function(name(), params(), block());
        }
        if (in.take("class")) {
            if (!top) throw in.bad("top-level classes only");
            String id = name();
            in.need("{");
            var methods = new LinkedHashMap<String, Function>();
            while (!in.take("}")) {
                String method = name();
                if (methods.containsKey(method)) throw in.bad("duplicate method");
                methods.put(method, new Function(method, params(), block()));
            }
            return new Klass(id, methods);
        }

        Statement result;
        if (in.take("wait")) {
            in.need("(");
            Expr test = expr();
            in.need(",");
            result = new Wait(line, test, expr());
            in.need(")");
        } else if (Set.of("io", "supply", "craft").contains(in.text()) && !in.ahead(1).equals(".")) {
            String op = in.pop();
            Expr from = null, to = null;
            if (op.equals("io")) {
                from = expr();
                in.need("to");
            } else if (op.equals("supply")) from = new Name(line, "me");
            if (from != null) {
                to = expr();
                in.need("with");
            }
            Expr item = expr();
            in.need("x");
            Expr count = expr();
            result = new Industrial(line, from, to, item, count, in.take("timeout") ? expr() : new Literal(line, 200L));
        } else if (in.text().equals("let") || in.text().equals("const")) {
            boolean fixed = in.pop().equals("const");
            String id = name();
            String type = in.take(":") ? in.identifier() : null;
            in.need("=");
            if (type != null) {
                if (!WideInteger.type(type)) throw in.bad("unknown integer type");
                result = new Declaration(fixed, id, new Call(line,false,new Field(line,new Name(line,"io"),type),List.of(wideValue(";"))));
            } else if (fixed && top && arrow()) {
                List<String> args = in.text().equals("(") ? params() : List.of(name());
                in.need("=>");
                if (in.text().equals("{")) {
                    result = new Function(id, args, block());
                    in.take(";");
                    return result;
                }
                result = new Function(id, args, new Block(List.of(new Action(in.line(), "return", expr()))));
            } else result = new Declaration(fixed, id, expr());
        } else if (in.take("return")) {
            boolean empty = in.ended() || in.text().equals(";") || in.text().equals("}");
            result = new Action(line, "return", empty ? null : expr());
        } else if (in.take("yield")) {
            in.need("(");
            in.need(")");
            result = new Action(line, "yield", null);
        } else if (in.take("exit")) result = new Action(line, "exit", parens());
        else if (in.take("print")) result = new Action(line, "print", expr());
        else if (in.text().equals("throw")) throw in.bad("unsupported throw");
        else if (in.text().equals("break") || in.text().equals("continue")) result = new Action(line, in.pop(), null);
        else result = new Action(line, "eval", expr());
        semi();
        return result;
    }

    private boolean arrow() {
        if (!in.text().equals("(")) return in.ahead(1).equals("=>");
        int i = 1;
        while (!in.ahead(i).isEmpty() && !in.ahead(i).equals(")")) i++;
        return in.ahead(i + 1).equals("=>");
    }

    private List<String> params() {
        in.need("(");
        var params = new ArrayList<String>();
        if (!in.take(")")) {
            do {
                String param = name();
                if (params.contains(param)) throw in.bad("duplicate parameter");
                params.add(param);
                if (params.size() > 9) throw in.bad("parameter limit");
                if (in.take(":")) in.identifier();
            } while (in.take(","));
            in.need(")");
        }
        if (in.take("->")) in.identifier();
        return params;
    }

    private Statement loop() {
        in.need("(");
        Statement init = null;
        if (in.text().equals("let") || in.text().equals("const")) {
            boolean fixed = in.pop().equals("const");
            String id = name();
            if (in.take("of")) {
                Expr array = expr();
                in.need(")");
                return new Each(fixed, id, array, statement(false));
            }
            in.need("=");
            init = new Declaration(fixed, id, expr());
        } else if (!in.text().equals(";")) init = new Action(in.line(), "eval", expr());
        in.need(";");
        Expr test = in.text().equals(";") ? null : expr();
        in.need(";");
        Expr update = in.text().equals(")") ? null : expr();
        in.need(")");
        return new Loop(init, test, update, statement(false));
    }

    private Expr parens() {
        in.need("(");
        Expr value = expr();
        in.need(")");
        return value;
    }

    private static int priority(String op) {
        return switch (op) {
            case "=", "+=", "-=", "*=", "/=" -> 1;
            case "||" -> 2;
            case "&&" -> 3;
            case "|" -> 4;
            case "^" -> 5;
            case "&" -> 6;
            case "==", "!=", "===", "!==" -> 7;
            case "<", ">", "<=", ">=" -> 8;
            case "<<", ">>", ">>>" -> 9;
            case "+", "-" -> 10;
            case "*", "/", "%" -> 11;
            default -> 0;
        };
    }

    private Expr expr() { return expr(1); }
    private Expr expr(int min) {
        in.enter();
        Expr left = unary();
        while (priority(in.text()) >= min) {
            int line = in.line();
            String op = in.pop();
            int level = priority(op);
            left = new Binary(line, op, left, expr(level == 1 ? level : level + 1));
        }
        in.leave();
        return left;
    }

    private Expr unary() {
        int line = in.line();
        if (in.text().equals("-") || in.text().equals("!") || in.text().equals("~")) return new Unary(line, in.pop(), expr(12));
        boolean construct = in.take("new");
        Expr value = atom();
        while (true) {
            line = in.line();
            if (in.take(".")) value = new Field(line, value, in.identifier());
            else if (in.take("[")) {
                value = new Index(line, value, expr());
                in.need("]");
            } else if (in.take("(")) {
                if (!construct && value instanceof Field f && f.base() instanceof Name n && n.id().equals("io") && WideInteger.type(f.name())) {
                    value = new Call(line, false, value, List.of(wideValue(")")));
                    in.need(")");
                } else value = new Call(line, construct, value, elements(")"));
                construct = false;
            } else if (in.text().equals("++") || in.text().equals("--")) value = new Unary(line, in.pop(), value);
            else break;
        }
        if (construct) throw in.bad("constructor arguments");
        return value;
    }

    private List<Expr> elements(String end) {
        var items = new ArrayList<Expr>();
        if (!in.take(end)) {
            do { items.add(expr()); } while (in.take(","));
            in.need(end);
        }
        return items;
    }

    private Expr wideValue(String end) {
        int sign = in.text().equals("-") ? 1 : 0;
        String raw = sign == 0 ? in.text() : in.ahead(1);
        if (raw.matches("[0-9]+") && (in.ahead(sign + 1).equals(end) || raw.length() > 18)) {
            int line = in.line();
            if (sign == 1) in.pop();
            return new Literal(line, (sign == 1 ? "-" : "") + in.pop());
        }
        return expr();
    }

    private Expr atom() {
        int line = in.line();
        if (in.take("[")) return new ArrayLiteral(line, elements("]"));
        if (in.take("{")) {
            var fields = new LinkedHashMap<String, Expr>();
            if (!in.take("}")) {
                do {
                    String field = in.quoted() ? in.string() : in.identifier();
                    if (fields.containsKey(field)) throw in.bad("duplicate field");
                    in.need(":");
                    fields.put(field, expr());
                } while (in.take(","));
                in.need("}");
            }
            return new ObjectLiteral(line, fields);
        }
        if (in.text().equals("(")) return parens();
        if (in.quoted()) return new Literal(line, in.string());
        if (in.take("true")) return new Literal(line, true);
        if (in.take("false")) return new Literal(line, false);
        if (in.number()) {
            try { return new Literal(line, Long.parseLong(in.pop())); }
            catch (NumberFormatException e) { throw LoomTree.error(line, "number out of range"); }
        }
        return new Name(line, in.identifier());
    }
}
