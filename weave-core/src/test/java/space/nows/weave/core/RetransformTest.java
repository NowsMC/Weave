package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RetransformTest {
    private final ClassSource source = ClassSource.of(Harness.class.getClassLoader());

    @Test
    void keepsTheShapeOfALoadedClass() throws Exception {
        Weaver weaver = Weaver.builder().source(source).add(Harness.FIXTURES + "retransform.MeterWeave").build();
        String name = Harness.FIXTURES + "retransform.Meter";
        byte[] original = source.find(name);
        byte[] woven = weaver.retransform(name, original, source);
        Class<?> type = new ClassLoader(Harness.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(name, woven, 0, woven.length);
            }
        }.define();
        Object meter = type.getConstructor().newInstance();
        assertEquals("value 42/80", Harness.call(meter, "read", 2));
        assertEquals("refused 40", Harness.call(meter, "read", -1));
        assertEquals(Class.forName(name).getDeclaredMethods().length, type.getDeclaredMethods().length);
    }

    @Test
    void refusesWeavesThatAddMembers() throws Exception {
        Weaver weaver = Weaver.builder().source(source).add(Harness.FIXTURES + "member.StateWeave").build();
        String name = Harness.FIXTURES + "member.Counter";
        byte[] original = source.find(name);
        assertThrows(WeaveException.class, () -> weaver.retransform(name, original, source));
    }
}
