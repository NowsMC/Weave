package space.nows.weave.core.fixture.modify;

public class Loop {
    public String run(int limit) {
        long total = 0;
        String label = "sum";
        for (int i = 0; i < limit; i++) {
            total += i;
        }
        return label + total;
    }
}
