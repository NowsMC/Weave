package space.nows.weave.core.fixture.invoke;

public class Shop {
    private int stock = 10;
    public final StringBuilder log = new StringBuilder();

    public int buy(int amount) {
        record("buy", amount);
        stock = stock - amount;
        return Math.max(stock, 0);
    }

    private void record(String what, long amount) {
        log.append(what).append(amount).append(';');
    }
}
