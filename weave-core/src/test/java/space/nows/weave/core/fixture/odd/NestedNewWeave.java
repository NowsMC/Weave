package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class NestedNewWeave {
    @Inject(method = "nested", at = @At(value = At.Value.INVOKE, target = "java.lang.String.valueOf"), cancellable = true)
    private void stop(String name, CallbackInfoReturnable<String> callback) {
        if (name == null) {
            callback.setReturnValue("nobody");
        }
    }
}
