package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfo;

@Weave(Ledger.class)
public class WildcardWeave {
    @Inject(method = {"get*", "reset"}, at = @At(At.Value.HEAD), require = 3, allow = 3)
    private void trace(CallbackInfo info) {
        ((Ledger) (Object) this).log.add(info.getName());
    }
}
