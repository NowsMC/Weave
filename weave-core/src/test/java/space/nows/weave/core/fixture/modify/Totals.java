package space.nows.weave.core.fixture.modify;

public class Totals {
    public String sum(int limit) {
        int total = 0;
        for (int i = 0; i < limit; i++) {
            total = total + i;
        }
        String label = "total";
        return label + "=" + total;
    }
}
