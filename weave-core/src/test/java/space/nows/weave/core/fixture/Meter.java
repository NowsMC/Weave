package space.nows.weave.core.fixture;

public class Meter {
    private int reading = 40;

    public String read(int extra) {
        return "value " + (reading + extra);
    }
}
