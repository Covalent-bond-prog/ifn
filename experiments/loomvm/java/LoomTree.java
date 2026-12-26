import java.util.List;
import java.util.Map;

interface LoomTree {
    interface Statement {}
    record Block(List<Statement> body) implements Statement {}
    record Import(int line, String path, String name) implements Statement {}
    record Declaration(boolean fixed, String name, Expr value) implements Statement {}
    record Branch(Expr test, Statement yes, Statement no) implements Statement {}
    record Loop(Statement init, Expr test, Expr update, Statement body) implements Statement {}
    record Each(boolean fixed, String name, Expr array, Statement body) implements Statement {}
    record Wait(int line, Expr test, Expr timeout) implements Statement {}
    record Industrial(int line, Expr from, Expr to, Expr item, Expr quantity, Expr timeout) implements Statement {}
    record Attempt(Block body, String name, Block handler, Block cleanup) implements Statement {}
    record Action(int line, String op, Expr value) implements Statement {}
    record Function(String name, List<String> params, Block body) implements Statement {}
    record Klass(String name, Map<String, Function> methods) implements Statement {}

    interface Expr { int line(); }
    record Literal(int line, Object value) implements Expr {}
    record Name(int line, String id) implements Expr {}
    record Unary(int line, String op, Expr value) implements Expr {}
    record Binary(int line, String op, Expr left, Expr right) implements Expr {}
    record Field(int line, Expr base, String name) implements Expr {}
    record Index(int line, Expr base, Expr index) implements Expr {}
    record Call(int line, boolean construct, Expr target, List<Expr> arguments) implements Expr {}
    record ArrayLiteral(int line, List<Expr> items) implements Expr {}
    record ObjectLiteral(int line, Map<String, Expr> fields) implements Expr {}

    static IllegalArgumentException error(int line, String message) {
        return new IllegalArgumentException("E_LS line " + line + " " + message);
    }
}
