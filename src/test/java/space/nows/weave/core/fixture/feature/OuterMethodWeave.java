package space.nows.weave.core.fixture.feature;

import space.nows.weave.Weave;
import space.nows.weave.WrapMethod;
import space.nows.weave.callback.Operation;

@Weave(value = Ledger.class, priority = 500)
public class OuterMethodWeave {
    @WrapMethod(method = "square")
    private static long outer(long value, Operation<Long> original) {
        return original.call(value) * 100;
    }
}
