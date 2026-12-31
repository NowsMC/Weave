package space.nows.weave.core.fixture.feature;

import space.nows.weave.At;
import space.nows.weave.ModifyExpressionValue;
import space.nows.weave.Weave;
import space.nows.weave.WrapMethod;
import space.nows.weave.callback.Operation;

@Weave(Speaker.class)
public class SpeakerWeave {
    @WrapMethod(method = "speak")
    private String loud(String name, Operation<String> original) {
        return original.call(name) + "!";
    }

    @ModifyExpressionValue(method = "speak", at = @At(value = At.Value.NEW, target = "java.lang.StringBuilder"))
    private StringBuilder prefix(StringBuilder builder) {
        return builder.insert(0, "> ");
    }

    @ModifyExpressionValue(method = "speak", at = @At(value = At.Value.CONSTANT, target = "null"))
    private Object replaceNull(Object nothing) {
        return "?";
    }
}
