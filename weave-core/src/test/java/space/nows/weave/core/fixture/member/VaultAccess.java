package space.nows.weave.core.fixture.member;

import space.nows.weave.Accessor;
import space.nows.weave.Invoker;
import space.nows.weave.Weave;

@Weave(Vault.class)
public interface VaultAccess {
    @Accessor
    String getSecret();

    @Accessor(value = "secret", mutable = true)
    void replaceSecret(String value);

    @Accessor
    int getOpened();

    @Invoker("reveal")
    String open(String prefix, long times);
}
