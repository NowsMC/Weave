package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Mutable;
import space.nows.weave.Shadow;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfo;

@Weave(Ledger.class)
public class MutableWeave {
    @Shadow
    @Mutable
    private int limit;

    @Inject(method = "reset", at = @At(At.Value.HEAD))
    private void raise(CallbackInfo info) {
        limit = 99;
    }
}
