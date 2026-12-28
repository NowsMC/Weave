package space.nows.weave.core.fixture.member;

import space.nows.weave.At;
import space.nows.weave.ModifyReturnValue;
import space.nows.weave.Shadow;
import space.nows.weave.Unique;
import space.nows.weave.Weave;
import space.nows.weave.Wrap;
import space.nows.weave.callback.Operation;

import java.util.function.Supplier;

@Weave(Shape.class)
public abstract class ShapeWeave {
    @Shadow
    public native int sides();

    @Unique
    public String label() {
        return suffix();
    }

    @Unique
    private String suffix() {
        return "-gon";
    }

    @ModifyReturnValue(method = "describe")
    private String named(String original) {
        Supplier<String> text = () -> original + label();
        Object helper = new Object() {
            @Override
            public String toString() {
                return text.get() + sides();
            }
        };
        return helper.toString();
    }

    @Wrap(method = "describe", at = @At(value = At.Value.INVOKE, target = "sides"))
    private int doubled(Shape self, Operation<Integer> original) {
        return original.call(self) * 2;
    }

    @ModifyReturnValue(method = "origin")
    private static String raised(String original) {
        return "not " + original;
    }
}
