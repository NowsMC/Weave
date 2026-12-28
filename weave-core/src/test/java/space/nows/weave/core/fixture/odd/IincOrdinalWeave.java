package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class IincOrdinalWeave {
    @ModifyVariable(method = "ticks", at = @At(value = At.Value.STORE, ordinal = 1), name = "count")
    private int hundred(int value) {
        return value + 100;
    }
}
