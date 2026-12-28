package space.nows.weave.core.fixture.invoke;

public class Factory {
    public String plain() {
        return new StringBuilder("plain").toString();
    }

    public String wrapped() {
        return new StringBuilder(new String("in")).append('!').toString();
    }
}
