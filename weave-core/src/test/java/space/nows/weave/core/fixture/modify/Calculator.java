package space.nows.weave.core.fixture.modify;

public class Calculator {
    public static final class Sink {
        public static String join(String left, long middle, String right) {
            return left + middle + right;
        }
    }

    public int scaled(int value) {
        return value * 1000;
    }

    public String label(String name) {
        return Sink.join("<", 7L, name);
    }

    public static double half(double value) {
        return value * 0.5;
    }
}
