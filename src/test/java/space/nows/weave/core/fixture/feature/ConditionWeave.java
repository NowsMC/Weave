package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.Redirect;
import space.nows.weave.Slice;
import space.nows.weave.Weave;
import space.nows.weave.WrapWithCondition;

@Weave(Ledger.class)
public class ConditionWeave {
    @WrapWithCondition(method = "add", at = @At(value = At.Value.INVOKE, target = "note"))
    private boolean onlyBefore(Ledger self, String text) {
        return text.equals("before");
    }

    @Redirect(method = "add", at = @At(value = At.Value.INVOKE, target = "note"),
            slice = @Slice(to = @At(value = At.Value.CONSTANT, target = "string=before")), require = 0)
    private void unused(Ledger self, String text) {
        self.log.add("redirected");
    }

    @WrapWithCondition(method = "reset", at = @At(value = At.Value.FIELD, target = "total"))
    private boolean keep(Ledger self, int value) {
        return false;
    }
}
