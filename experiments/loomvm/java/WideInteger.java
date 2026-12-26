import java.io.IOException;
import java.math.BigInteger;
import java.util.List;

public final class WideInteger {
    private static final int DIGITS = 1024;
    private WideInteger() {}
    public static BigInteger parse(String text) throws IOException {
        int start = text.startsWith("-") || text.startsWith("+") ? 1 : 0;
        if (text.length() <= start || text.length() - start > DIGITS) throw new IOException("E_RANGE");
        for (int i=start; i<text.length(); i++) if (text.charAt(i) < '0' || text.charAt(i) > '9') throw new IOException("E_RANGE");
        return new BigInteger(text);
    }
    public static boolean type(String name) {
        return switch (name) { case "bigint", "ubigint", "i128", "u128" -> true; default -> false; };
    }
    private static BigInteger check(String type, BigInteger value) throws IOException {
        if (type.startsWith("u") && value.signum() < 0 || type.equals("u128") && value.bitLength()>128
                || type.equals("i128") && value.bitLength()>127 || value.abs().toString().length()>DIGITS)
            throw new IOException("E_RANGE");
        return value;
    }
    static GuestMpm.Call request(String name, List<String> args) {
        if (!name.startsWith("std/io.")) return null;
        int dot = name.indexOf('.',7);
        String kind = name.substring(7,dot < 0 ? name.length() : dot);
        if (!type(kind)) return null;
        String op = dot < 0 ? "cast" : name.substring(dot+1);
        int len = args.stream().mapToInt(String::length).sum();
        return new GuestMpm.Call(4 + len/16, disk -> evaluate(kind,op,args));
    }
    public static String evaluate(String kind, String op, List<String> args) throws IOException {
        if (!type(kind)) throw new IOException("E_INTEGER");
        if (args.size() != (op.equals("cast") ? 1 : 2)) throw new IOException("E_ARITY");
        BigInteger a = check(kind,parse(args.getFirst()));
        if (op.equals("cast")) return a.toString();
        BigInteger b = check(kind,parse(args.get(1)));
        if (op.equals("cmp")) return Integer.toString(a.compareTo(b));
        if (b.signum()==0 && (op.equals("/") || op.equals("%"))) throw new IOException("E_DIV_ZERO");
        var result = switch (op) {
            case "+" -> a.add(b);
            case "-" -> a.subtract(b);
            case "*" -> a.multiply(b);
            case "/" -> a.divide(b);
            case "%" -> a.remainder(b);
            default -> throw new IOException("E_MPM_FUNCTION");
        };
        return check(kind,result).toString();
    }
}
