package space.nows.weave.core.fixture.invoke;

import space.nows.weave.At;
import space.nows.weave.Weave;
import space.nows.weave.Wrap;
import space.nows.weave.callback.Operation;

@Weave(value = Shop.class, priority = 2)
public class InnerWrap {
    @Wrap(method = "buy", at = @At(value = At.Value.INVOKE, target = "java.lang.Math.max"))
    private int inner(int left, int right, Operation<Integer> original) {
        return original.call(left, right) + 1;
    }

    @Wrap(method = "buy", at = @At(value = At.Value.FIELD, target = "stock:I", ordinal = 0))
    private int discount(Shop shop, Operation<Integer> original) {
        return original.call(shop) + 100;
    }
}
