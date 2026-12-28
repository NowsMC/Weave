package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WrapTest {
    @Test
    void stacksWrappersFromSeveralWeaves() throws Exception {
        Class<?> type = Harness.weave("invoke.Shop", "invoke.InnerWrap", "invoke.OuterWrap");
        Object shop = type.getConstructor().newInstance();
        assertEquals(1080, Harness.call(shop, "buy", 3));
        assertEquals("audited-buy3;", type.getField("log").get(shop).toString());
    }
}
