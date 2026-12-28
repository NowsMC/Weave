package space.nows.weave.core.fixture.member;

import space.nows.weave.Unique;
import space.nows.weave.Weave;

import java.util.ArrayList;
import java.util.List;

@Weave(Counter.class)
public class StateWeave {
    @Unique
    private static final List<String> NAMES = new ArrayList<>();

    static {
        for (int i = 0; i < 3; i++) {
            NAMES.add("n" + i);
        }
    }

    @Unique
    private final List<Integer> history = new ArrayList<>();

    @Unique
    private String mode = NAMES.size() > 2 ? "full" : "empty";

    @Unique
    public String state() {
        history.add(NAMES.size());
        return mode + history;
    }
}
