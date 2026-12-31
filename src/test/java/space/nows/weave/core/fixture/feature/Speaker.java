package space.nows.weave.core.fixture.feature;

public interface Speaker {
    default String speak(String name) {
        Object nothing = null;
        return new StringBuilder("hi ").append(name).append(nothing).toString();
    }

    class Impl implements Speaker {
    }
}
