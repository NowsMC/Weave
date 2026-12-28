package space.nows.weave.core.fixture.modify;

import space.nows.weave.At;
import space.nows.weave.ModifyArg;
import space.nows.weave.ModifyConstant;
import space.nows.weave.ModifyReturnValue;
import space.nows.weave.Weave;

@Weave(Calculator.class)
public class ModifyWeave {
    @ModifyConstant(method = "scaled", intValue = 1000)
    private int scale(int original) {
        return original / 100;
    }

    @ModifyReturnValue(method = "scaled")
    private int plusOne(int value) {
        return value + 1;
    }

    @ModifyReturnValue(method = "scaled")
    private int doubled(int value) {
        return value * 2;
    }

    @ModifyArg(method = "label", at = @At(value = At.Value.INVOKE, target = "join"), index = 1)
    private long middle(long original) {
        return original * 6;
    }

    @ModifyConstant(method = "half", doubleValue = 0.5)
    private static double quarter(double original) {
        return original / 2;
    }
}
