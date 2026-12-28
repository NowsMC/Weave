package space.nows.weave.core.fixture.odd;

import space.nows.weave.*;
import space.nows.weave.callback.*;

@Weave(Oddity.class)
public abstract class FinallyWeave {
    @ModifyReturnValue(method = "cleanup", require = 1)
    private int negate(int value) {
        return -value;
    }
}
