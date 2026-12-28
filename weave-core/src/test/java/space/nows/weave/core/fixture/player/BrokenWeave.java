package space.nows.weave.core.fixture.player;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfo;

@Weave(Player.class)
public class BrokenWeave {
    @Inject(method = "greet", at = @At(value = At.Value.INVOKE, target = "does.not.Exist.call"))
    private void never(CallbackInfo callback) {
    }
}
