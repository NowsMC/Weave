package space.nows.weave.core.fixture.member;

public class Vault {
    private static int opened = 3;
    private final String secret = String.valueOf(1234);

    private String reveal(String prefix, long times) {
        return prefix + secret + times;
    }
}
