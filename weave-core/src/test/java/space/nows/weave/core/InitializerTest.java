package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InitializerTest {
    @Test
    void runsWeaveInitializersOncePerObject() throws Exception {
        Class<?> type = Harness.weave("member.Counter", "member.StateWeave");
        Object counter = type.getConstructor().newInstance();
        assertEquals("full[3]", Harness.call(counter, "state"));
        assertEquals("full[3, 3]", Harness.call(counter, "state"));
        assertEquals(1, Harness.call(counter, "value"));
        assertEquals("target", type.getField("BOOT").get(null).toString());
    }
}
