package space.nows.weave.core;

import org.junit.jupiter.api.Test;
import space.nows.weave.core.fixture.member.VaultAccess;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AccessorTest {
    @Test
    void exposesPrivateMembersThroughAnInterface() throws Exception {
        VaultAccess vault = (VaultAccess) Harness.weave("member.Vault", "member.VaultAccess").getConstructor().newInstance();
        assertEquals("1234", vault.getSecret());
        assertEquals(3, vault.getOpened());
        vault.replaceSecret("new");
        assertEquals("<new2", vault.open("<", 2L));
    }
}
