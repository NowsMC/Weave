package space.nows.weave.core.fixture.odd;

public class Oddity {
    public int ticks() {
        int count = 0;
        count++;
        count += 5;
        return count;
    }

    public int loop(int times) {
        int total = 0;
        for (int i = 0; i < times; i++) {
            total = total + 1;
        }
        return total;
    }

    public String nested(String name) {
        return new StringBuilder(String.valueOf(name)).append('!').toString();
    }

    public int[] numbers() {
        return new int[] {1, 2};
    }

    public int cleanup(int value) {
        int result = 0;
        try {
            result = Math.abs(value);
            return result;
        } finally {
            result = Math.max(result, 1);
        }
    }

    public double wide(long a, double b) {
        long big = a * 2;
        double small = b / 2;
        return big + small;
    }
}
