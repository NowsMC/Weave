package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class WideWeave {
    @Inject(method = "wide", at = @At(At.Value.TAIL), cancellable = true)
    private void add(long a, double b, CallbackInfoReturnable<Double> callback,
            @Local(name = "big") long big, @Local(name = "small") double small) {
        callback.setReturnValue(big * 1000 + small);
    }
}
