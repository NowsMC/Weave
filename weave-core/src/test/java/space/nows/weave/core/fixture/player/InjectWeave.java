package space.nows.weave.core.fixture.player;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Shadow;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfo;
import space.nows.weave.callback.CallbackInfoReturnable;

import java.util.List;

@Weave(Player.class)
public abstract class InjectWeave {
    @Shadow
    public List<String> log;

    @Shadow
    private int health;

    @Inject(method = "damage", at = @At(At.Value.HEAD), cancellable = true)
    private void immortal(int amount, CallbackInfoReturnable<Integer> callback) {
        if (amount > 1000) {
            callback.setReturnValue(health);
        }
    }

    @Inject(method = "damage", at = @At(At.Value.RETURN))
    private void afterDamage(int amount, CallbackInfoReturnable<Integer> callback) {
        log.add("damage " + amount + " -> " + callback.getReturnValue());
    }

    @Inject(method = "sum", at = @At(At.Value.TAIL), cancellable = true)
    private void boost(long first, double second, CallbackInfoReturnable<Long> callback) {
        callback.setReturnValue(callback.getReturnValue() + 1);
    }

    @Inject(method = "greet", at = @At(value = At.Value.INVOKE, target = "java.util.List.add"), cancellable = true)
    private void filter(String other, CallbackInfo callback) {
        if (other.equals("nobody")) {
            callback.cancel();
        }
    }

    @Inject(method = "greet", at = @At(value = At.Value.INVOKE, target = "java.util.List.add",
            shift = At.Shift.AFTER))
    private void afterGreet(CallbackInfo callback) {
        log.add("after " + callback.getName());
    }

    @Inject(method = "<init>(Ljava/lang/String;)V", at = @At(At.Value.TAIL))
    private void created(String name, CallbackInfo callback) {
        log.add("created " + name);
    }

    @Inject(method = "describe", at = @At(At.Value.HEAD))
    private void trace(CallbackInfoReturnable<String> callback) {
    }

    @Inject(method = "describe", at = @At(At.Value.HEAD))
    private void unused(int kind, CallbackInfoReturnable<String> callback) {
    }
}
