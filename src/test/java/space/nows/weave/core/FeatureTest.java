package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FeatureTest {
    private static Object ledger(String... weaves) throws Exception {
        for (int i = 0; i < weaves.length; i++) {
            weaves[i] = "feature." + weaves[i];
        }
        return Harness.weave("feature.Ledger", weaves).getConstructor().newInstance();
    }

    private static List<?> log(Object ledger) throws Exception {
        return (List<?>) ledger.getClass().getField("log").get(ledger);
    }

    @Test
    void makesShadowedFinalFieldsWritable() throws Exception {
        Object ledger = ledger("MutableWeave");
        Harness.call(ledger, "reset");
        java.lang.reflect.Field limit = ledger.getClass().getDeclaredField("limit");
        limit.setAccessible(true);
        assertEquals(99, limit.get(ledger));
    }
}
