package space.nows.weave.core.fixture.modify;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Local;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfoReturnable;

@Weave(Loop.class)
public class LocalWeave {
    @Inject(method = "run", at = @At(At.Value.TAIL), cancellable = true)
    private void report(CallbackInfoReturnable<String> callback, @Local long total,
                        @Local(name = "label") String label, @Local(index = 1) int limit) {
        callback.setReturnValue(label + ":" + total + "/" + limit);
    }
}
