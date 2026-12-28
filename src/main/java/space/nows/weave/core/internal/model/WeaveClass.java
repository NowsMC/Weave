package space.nows.weave.core.internal.model;

public final class WeaveClass {
    private final String name;
    private final String target;
    private final int priority;
    private final byte[] bytes;

    public WeaveClass(String name, String target, int priority, byte[] bytes) {
        this.name = name;
        this.target = target;
        this.priority = priority;
        this.bytes = bytes;
    }

    public String name() {
        return name;
    }

    public String target() {
        return target;
    }

    public int priority() {
        return priority;
    }

    public byte[] bytes() {
        return bytes.clone();
    }
}
