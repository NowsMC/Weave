package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class IincWeave {
    @ModifyVariable(method = "ticks", at = @At(At.Value.STORE), name = "count")
    private int tenfold(int value) {
        return value * 10;
    }
}
