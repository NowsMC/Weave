package space.nows.weave.core.fixture.invoke;

import space.nows.weave.At;
import space.nows.weave.Weave;
import space.nows.weave.Wrap;
import space.nows.weave.callback.Operation;

@Weave(value = Shop.class, priority = 1)
public class OuterWrap {
    @Wrap(method = "buy", at = @At(value = At.Value.INVOKE, target = "java.lang.Math.max"))
    private static int outer(int left, int right, Operation<Integer> original) {
        return original.call(left, right) * 10;
    }

    @Wrap(method = "buy", at = @At(value = At.Value.INVOKE, target = "record"))
    private void audit(Shop shop, String what, long amount, Operation<Void> original) {
        original.call(shop, "audited-" + what, amount);
    }
}
