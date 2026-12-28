package space.nows.weave.core.fixture.member;

import space.nows.weave.ModifyReturnValue;
import space.nows.weave.Shadow;
import space.nows.weave.Unique;
import space.nows.weave.Weave;

import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

@Weave(Task.class)
public abstract class NestedWeave {
    @Shadow
    private int runs;

    @Shadow
    private native int bonus();

    @Unique
    private int extra = 1;

    private static final class Box {
        private final String text;

        private Box(String text) {
            this.text = text;
        }
    }

    @ModifyReturnValue(method = "run")
    private String describe(String original) {
        Callable<Integer> counter = new Callable<Integer>() {
            @Override
            public Integer call() {
                runs++;
                return runs + extra + bonus();
            }
        };
        TimeUnit unit = TimeUnit.SECONDS;
        String kind;
        switch (unit) {
            case SECONDS:
                kind = "s";
                break;
            default:
                kind = "other";
        }
        try {
            return new Box(original).text + counter.call() + kind;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
