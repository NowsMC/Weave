package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfo;

@Weave(Ledger.class)
public class MissingWeave {
    @Inject(method = "reset", at = @At(value = At.Value.INVOKE, target = "nothing"))
    private void never(CallbackInfo info) {
    }
}
