package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NestedClassTest {
    @Test
    void movesNestedClassesNextToTheTarget() throws Exception {
        Object task = Harness.weave("Task", "NestedWeave").getConstructor().newInstance();
        assertEquals("run107s", Harness.call(task, "run"));
    }
}
