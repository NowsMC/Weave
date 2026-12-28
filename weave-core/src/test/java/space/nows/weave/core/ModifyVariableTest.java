package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModifyVariableTest {
    @Test
    void modifiesLocalsAtHeadStoreAndLoad() throws Exception {
        Object totals = Harness.weave("modify.Totals", "modify.TotalsWeave").getConstructor().newInstance();
        assertEquals("TOTAL=106", Harness.call(totals, "sum", 3));
    }
}
