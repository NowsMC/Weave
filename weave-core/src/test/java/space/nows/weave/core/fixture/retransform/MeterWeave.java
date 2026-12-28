package space.nows.weave.core.fixture.retransform;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.ModifyReturnValue;
import space.nows.weave.Shadow;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfoReturnable;

@Weave(Meter.class)
public abstract class MeterWeave {
    @Shadow
    private int reading;

    @Inject(method = "read", at = @At(At.Value.HEAD), cancellable = true)
    private void negative(int extra, CallbackInfoReturnable<String> callback) {
        if (extra < 0) {
            callback.setReturnValue("refused " + reading);
        }
    }

    @ModifyReturnValue(method = "read")
    private String marked(String original) {
        long twice = reading * 2L;
        return original + "/" + twice;
    }
}
