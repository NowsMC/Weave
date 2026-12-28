package space.nows.weave.core.fixture.member;

public interface Shape {
    int sides();

    static String origin() {
        return "flat";
    }

    default String describe() {
        return String.valueOf(sides());
    }
}
