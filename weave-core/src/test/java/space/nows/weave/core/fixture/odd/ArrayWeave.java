package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class ArrayWeave {
    @Inject(method = "numbers", at = @At(At.Value.HEAD), cancellable = true)
    private void replace(CallbackInfoReturnable<int[]> callback) {
        callback.setReturnValue(new int[] {9});
    }
}
