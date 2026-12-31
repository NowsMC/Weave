package space.nows.weave.core.fixture.feature;

import space.nows.weave.Weave;
import space.nows.weave.WrapMethod;
import space.nows.weave.callback.Operation;

@Weave(Ledger.class)
public class WrapMethodWeave {
    @WrapMethod(method = "add")
    private int twice(int amount, Operation<Integer> original) {
        original.call(amount);
        return original.call(amount);
    }

    @WrapMethod(method = "square")
    private static long plus(long value, Operation<Long> original) {
        return original.call(value + 1) + 1;
    }
}
