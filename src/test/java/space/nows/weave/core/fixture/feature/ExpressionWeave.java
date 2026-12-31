package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.ModifyExpressionValue;
import space.nows.weave.Slice;
import space.nows.weave.Weave;

@Weave(Ledger.class)
public class ExpressionWeave {
    @ModifyExpressionValue(method = "sizes", at = @At(value = At.Value.INVOKE, target = "java.lang.String.length"),
            slice = @Slice(from = @At(value = At.Value.CONSTANT, target = "string=yyy")), allow = 1)
    private int longer(int length) {
        return length * 10;
    }

    @ModifyExpressionValue(method = "add", at = @At(value = At.Value.FIELD, target = "total",
            access = At.Access.READ, ordinal = 1))
    private int shown(int total) {
        return total + 1000;
    }
}
