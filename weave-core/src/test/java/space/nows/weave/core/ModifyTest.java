package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModifyTest {
    @Test
    void modifiesConstantsArgumentsAndReturnValues() throws Exception {
        Class<?> type = Harness.weave("modify.Calculator", "modify.ModifyWeave");
        Object calculator = type.getConstructor().newInstance();
        assertEquals(102, Harness.call(calculator, "scaled", 5));
        assertEquals("<42x", Harness.call(calculator, "label", "x"));
        assertEquals(2.0, type.getMethod("half", double.class).invoke(null, 8.0));
    }
}
