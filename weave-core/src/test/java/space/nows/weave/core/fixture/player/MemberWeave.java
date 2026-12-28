package space.nows.weave.core.fixture.player;

import space.nows.weave.At;
import space.nows.weave.Overwrite;
import space.nows.weave.Redirect;
import space.nows.weave.Shadow;
import space.nows.weave.Unique;
import space.nows.weave.Weave;

import java.util.List;
import java.util.function.Supplier;

@Weave(target = "space.nows.weave.core.fixture.player.Player", priority = 2000)
public class MemberWeave implements Greeter {
    @Shadow
    private String name;

    @Unique
    private int greetings;

    @Override
    public String greeting() {
        greetings++;
        Supplier<String> lazy = () -> "I am " + name + " #" + greetings;
        return lazy.get();
    }

    @Overwrite
    public static int twice(int value) {
        return value * 2 + 1;
    }

    @Redirect(method = "describe", at = @At(value = At.Value.INVOKE, target = "java.lang.String.toUpperCase()"))
    private String shout(String text) {
        return text.toUpperCase() + "! " + name;
    }

    @Redirect(method = "describe", at = @At(value = At.Value.FIELD, target = "health:I", ordinal = 1))
    private int displayedHealth(Player self) {
        return 99;
    }

    @Redirect(method = "greet", at = @At(value = At.Value.INVOKE, target = "java.util.List.add"))
    private static boolean louder(List<Object> list, Object entry) {
        return list.add(entry + "!");
    }
}
