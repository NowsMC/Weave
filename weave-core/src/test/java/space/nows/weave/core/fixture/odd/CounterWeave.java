package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class CounterWeave {
    @ModifyVariable(method = "loop", at = @At(At.Value.STORE), name = "i")
    private int skip(int i) {
        return i == 1 ? i + 1 : i;
    }
}
