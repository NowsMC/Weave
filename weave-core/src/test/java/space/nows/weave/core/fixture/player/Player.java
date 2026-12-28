package space.nows.weave.core.fixture.player;

import java.util.ArrayList;
import java.util.List;

public class Player {
    public final List<String> log = new ArrayList<>();
    private int health = 20;
    private final String name;

    public Player() {
        this("Steve");
    }

    public Player(String name) {
        this.name = name;
    }

    public int damage(int amount) {
        if (amount < 0) {
            return health;
        }
        health -= amount;
        return health;
    }

    public void greet(String other) {
        log.add("hello " + other);
    }

    public long sum(long first, double second) {
        long total = 0;
        for (int i = 0; i < 3; i++) {
            total += first + (long) second;
        }
        return total;
    }

    public String describe(int kind) {
        String result;
        switch (kind) {
            case 0:
                result = name.toUpperCase();
                break;
            case 1:
                try {
                    result = String.valueOf(10 / (health - 20));
                } catch (ArithmeticException e) {
                    result = "full";
                }
                break;
            default:
                result = new StringBuilder(kind > 5 ? "big" : "small").append(health).toString();
        }
        return result;
    }

    public static int twice(int value) {
        return value * 2;
    }
}
