package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LocalTest {
    @Test
    void passesTargetLocalsToTheHandler() throws Exception {
        Object loop = Harness.weave("modify.Loop", "modify.LocalWeave").getConstructor().newInstance();
        assertEquals("sum:6/4", Harness.call(loop, "run", 4));
    }
}
