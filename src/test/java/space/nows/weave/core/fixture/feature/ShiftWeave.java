package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.Inject;
import space.nows.weave.Weave;
import space.nows.weave.callback.CallbackInfoReturnable;

@Weave(Ledger.class)
public class ShiftWeave {
    @Inject(method = "add", at = @At(value = At.Value.INVOKE, target = "note", ordinal = 0,
            shift = At.Shift.BY, by = 1))
    private void afterFirstNote(int amount, CallbackInfoReturnable<Integer> info) {
        ((Ledger) (Object) this).log.add("shifted");
    }
}
