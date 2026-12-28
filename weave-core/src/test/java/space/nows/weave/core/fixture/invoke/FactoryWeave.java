package space.nows.weave.core.fixture.invoke;

import space.nows.weave.At;
import space.nows.weave.Redirect;
import space.nows.weave.Weave;
import space.nows.weave.Wrap;
import space.nows.weave.callback.Operation;

@Weave(Factory.class)
public class FactoryWeave {
    @Redirect(method = "plain", at = @At(value = At.Value.NEW, target = "java.lang.StringBuilder"))
    private StringBuilder replaced(String seed) {
        return new StringBuilder("new ").append(seed);
    }

    @Wrap(method = "wrapped", at = @At(value = At.Value.NEW, target = "java.lang.StringBuilder(Ljava/lang/String;)"))
    private StringBuilder around(String seed, Operation<StringBuilder> original) {
        return original.call("<" + seed + ">");
    }
}
