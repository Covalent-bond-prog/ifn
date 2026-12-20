import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Base64;

final class L100Image {
    static final int MAX_CODE = 12_272;
    private static final int MAX_TEXT = 16_384;
    private static final int HEADER = 16;
    private static final int MAGIC = 0x314d564c;

    private final byte[] code;
    private final int entry;

    private L100Image(byte[] code, int entry) {
        this.code = code;
        this.entry = entry;
    }

    byte[] code() { return code.clone(); }
    int entry() { return entry; }

    private static void check(int size, int entry) {
        if (size < 4 || size > MAX_CODE || (size & 3) != 0)
            throw new IllegalArgumentException("Invalid LVM1 code length");
        if (entry < 0 || entry >= size || (entry & 3) != 0)
            throw new IllegalArgumentException("Invalid LVM1 entry PC");
    }

    static String encode(byte[] code, boolean kernel, int entry) {
        if (code == null) throw new IllegalArgumentException("Missing LVM1 code");
        check(code.length, entry);
        var image = ByteBuffer.allocate(HEADER + code.length).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(MAGIC).put((byte) 1).put((byte) (kernel ? 1 : 0)).putShort((short) 0);
        image.putInt(code.length).putInt(entry).put(code);
        return Base64.getEncoder().encodeToString(image.array());
    }

    static L100Image decode(String base64, boolean kernel) {
        if (base64 == null || base64.length() > MAX_TEXT || (base64.length() & 3) != 0)
            throw new IllegalArgumentException("Invalid LVM1 text length");
        byte[] bytes = Base64.getDecoder().decode(base64);
        if (bytes.length < HEADER || !Base64.getEncoder().encodeToString(bytes).equals(base64))
            throw new IllegalArgumentException("Invalid LVM1 envelope");
        var image = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (image.getInt() != MAGIC || image.get() != 1 || image.get() != (kernel ? 1 : 0)
                || image.getShort() != 0)
            throw new IllegalArgumentException("Invalid LVM1 header or role");
        int size = image.getInt(), entry = image.getInt();
        check(size, entry);
        if (size != image.remaining()) throw new IllegalArgumentException("LVM1 length mismatch");
        return new L100Image(Arrays.copyOfRange(bytes, HEADER, bytes.length), entry);
    }
}
