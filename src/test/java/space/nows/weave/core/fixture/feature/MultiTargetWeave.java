package space.nows.weave.core.fixture.feature;

import space.nows.weave.ModifyReturnValue;
import space.nows.weave.Weave;

@Weave({Ledger.class, Other.class})
public class MultiTargetWeave {
    @ModifyReturnValue(method = "getOne")
    private int bump(int value) {
        return value + 1;
    }
}
