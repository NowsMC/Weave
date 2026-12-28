package space.nows.weave.core.internal.transform;

import java.util.Collections;
import java.util.Map;

public final class WovenClass {
    private final byte[] bytes;
    private final Map<String, byte[]> generated;

    WovenClass(byte[] bytes, Map<String, byte[]> generated) {
        this.bytes = bytes;
        this.generated = Collections.unmodifiableMap(generated);
    }

    public byte[] bytes() {
        return bytes;
    }

    public Map<String, byte[]> generated() {
        return generated;
    }
}
