package space.nows.weave.core.fixture.mapping;

import space.nows.weave.At;
import space.nows.weave.ModifyReturnValue;
import space.nows.weave.Redirect;
import space.nows.weave.Shadow;
import space.nows.weave.Weave;

@Weave(Wallet.class)
public abstract class WalletWeave {
    @Shadow
    public int balance;

    @Shadow
    public native int fee(int amount);

    @Redirect(method = "spend", at = @At(value = At.Value.INVOKE, target = "fee"))
    private int doubled(Wallet self, int amount) {
        return amount * 2;
    }

    @ModifyReturnValue(method = "spend(I)")
    private String report(String original) {
        Runnable spendMore = () -> balance -= fee(1);
        spendMore.run();
        return original + " then " + balance;
    }
}
