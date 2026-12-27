package space.nows.weave.core.fixture;

public class Counter {
    public static final StringBuilder BOOT = new StringBuilder("target");
    private int value;

    public Counter() {
        this(1);
    }

    public Counter(int start) {
        value = start;
    }

    public int value() {
        return value;
    }
}
