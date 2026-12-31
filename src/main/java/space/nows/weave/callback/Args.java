package space.nows.weave.callback;

public final class Args {
    private final Object[] values;

    public Args(Object[] values) {
        this.values = values;
    }

    public int size() {
        return values.length;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(int index) {
        return (T) values[index];
    }

    public <T> void set(int index, T value) {
        values[index] = value;
    }
}
