package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AllocationTest {
    @Test
    void redirectsAndWrapsAllocations() throws Exception {
        Object factory = Harness.weave("invoke.Factory", "invoke.FactoryWeave").getConstructor().newInstance();
        assertEquals("new plain", Harness.call(factory, "plain"));
        assertEquals("<in>!", Harness.call(factory, "wrapped"));
    }
}
