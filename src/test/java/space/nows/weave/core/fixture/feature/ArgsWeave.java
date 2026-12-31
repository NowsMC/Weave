package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.ModifyArgs;
import space.nows.weave.Weave;
import space.nows.weave.callback.Args;

@Weave(Ledger.class)
public class ArgsWeave {
    @ModifyArgs(method = "label", at = @At(value = At.Value.INVOKE, target = "join"))
    private void change(Args args) {
        args.set(0, "z");
        args.set(1, args.<Integer>get(1) + 1);
        args.set(2, 7L);
    }
}
