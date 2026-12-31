package space.nows.weave.core.fixture.feature;

import java.util.ArrayList;
import java.util.List;

public class Ledger {
    public final List<String> log = new ArrayList<>();
    private final int limit = 10;
    private int total;

    public int getOne() {
        return 1;
    }

    public int getTwo() {
        return 2;
    }

    public String label(int id) {
        return "item-" + join("a", id, 5L, 2.5d);
    }

    private static String join(String a, int b, long c, double d) {
        return a + b + c + d;
    }

    public int add(int amount) {
        note("before");
        total += amount;
        note("after");
        return total;
    }

    public void note(String text) {
        log.add(text);
    }

    public int limit() {
        return limit;
    }

    public int sizes() {
        String first = "xx";
        int a = first.length();
        String second = "yyy";
        return a + second.length();
    }

    public static long square(long value) {
        return value * value;
    }

    public void reset() {
        total = 0;
    }
}
