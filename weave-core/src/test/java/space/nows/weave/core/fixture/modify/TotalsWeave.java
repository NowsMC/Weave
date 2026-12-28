package space.nows.weave.core.fixture.modify;

import space.nows.weave.At;
import space.nows.weave.ModifyVariable;
import space.nows.weave.Weave;

@Weave(Totals.class)
public class TotalsWeave {
    @ModifyVariable(method = "sum", at = @At(At.Value.HEAD), index = 1)
    private int more(int limit) {
        return limit + 1;
    }

    @ModifyVariable(method = "sum", at = @At(value = At.Value.STORE, ordinal = 0), name = "total")
    private int seeded(int total) {
        return total + 100;
    }

    @ModifyVariable(method = "sum", at = @At(value = At.Value.LOAD, ordinal = 0), name = "label")
    private String upper(String label) {
        return label.toUpperCase(java.util.Locale.ROOT);
    }
}
