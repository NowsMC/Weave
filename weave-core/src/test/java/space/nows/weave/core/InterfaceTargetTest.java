package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InterfaceTargetTest {
    @Test
    void weavesDefaultAndStaticInterfaceMethods() throws Exception {
        ClassSource source = ClassSource.of(Harness.class.getClassLoader());
        Weaver weaver = Weaver.builder().source(source).add(Harness.FIXTURES + "ShapeWeave").build();
        String shape = Harness.FIXTURES + "Shape";
        Class<?> square = Harness.load(weaver, source, Harness.FIXTURES + "Square", shape);
        Class<?> woven = square.getInterfaces()[0];
        Object instance = square.getConstructor().newInstance();
        assertEquals("8-gon4", Harness.call(instance, "describe"));
        assertEquals("not flat", woven.getMethod("origin").invoke(null));
    }
}
