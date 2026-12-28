package space.nows.weave.core.fixture;

public class Factory {
    public String plain() {
        return new StringBuilder("plain").toString();
    }

    public String wrapped() {
        return new StringBuilder(new String("in")).append('!').toString();
    }
}
