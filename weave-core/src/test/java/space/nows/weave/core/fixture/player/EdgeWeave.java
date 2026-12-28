package space.nows.weave.core.fixture.player;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Redirect;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfo;
import space.nows.weave.callback.CallbackInfoReturnable;

@Weave(value = Player.class, priority = 500)
public class EdgeWeave {
    @Inject(method = "<init>(Ljava/lang/String;)V", at = @At(At.Value.HEAD))
    private void early(CallbackInfo callback) {
    }

    @Inject(method = "twice", at = @At(At.Value.HEAD), cancellable = true)
    private static void zero(int value, CallbackInfoReturnable<Integer> callback) {
        if (value == 0) {
            callback.setReturnValue(-1);
        }
    }

    @Inject(method = "twice", at = @At(At.Value.HEAD), cancellable = true)
    private static void one(int value, CallbackInfoReturnable<Integer> callback) {
        if (value == 1) {
            callback.setReturnValue(-2);
        }
    }

    @Inject(method = "describe", at = @At(value = At.Value.INVOKE, target = "java.lang.StringBuilder.append"),
            require = 1)
    private void beforeAppend(CallbackInfoReturnable<String> callback) {
    }

    @Redirect(method = "describe", at = @At(value = At.Value.INVOKE,
            target = "java.lang.String.valueOf(I)"))
    private String number(int value) {
        return "n=" + value;
    }
}
