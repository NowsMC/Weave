package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void injectsIntoSeveralMethodsWithWildcards() throws Exception {
        Object ledger = ledger("WildcardWeave");
        assertEquals(1, Harness.call(ledger, "getOne"));
        assertEquals(2, Harness.call(ledger, "getTwo"));
        Harness.call(ledger, "reset");
        assertEquals(Arrays.asList("getOne", "getTwo", "reset"), log(ledger));
    }

    @Test
    void appliesOneWeaveToSeveralTargets() throws Exception {
        assertEquals(2, Harness.call(ledger("MultiTargetWeave"), "getOne"));
        Class<?> other = Harness.weave("feature.Other", "feature.MultiTargetWeave");
        assertEquals(101, Harness.call(other.getConstructor().newInstance(), "getOne"));
    }

    @Test
    void modifiesAllArgumentsAtOnce() throws Exception {
        assertEquals("item-z472.5", Harness.call(ledger("ArgsWeave"), "label", 3));
    }

    @Test
    void modifiesExpressionValuesWithinASlice() throws Exception {
        Object ledger = ledger("ExpressionWeave");
        assertEquals(32, Harness.call(ledger, "sizes"));
        assertEquals(1005, Harness.call(ledger, "add", 5));
    }

    @Test
    void skipsCallsAndWritesWhenTheConditionIsFalse() throws Exception {
        Object ledger = ledger("ConditionWeave");
        assertEquals(5, Harness.call(ledger, "add", 5));
        Harness.call(ledger, "reset");
        assertEquals(10, Harness.call(ledger, "add", 5));
        assertEquals(Arrays.asList("before", "before"), log(ledger));
    }

    @Test
    void shiftsAnInjectionByInstructions() throws Exception {
        Object ledger = ledger("ShiftWeave");
        Harness.call(ledger, "add", 1);
        assertEquals(Arrays.asList("before", "shifted", "after"), log(ledger));
    }

    @Test
    void wrapsWholeMethods() throws Exception {
        Object ledger = ledger("WrapMethodWeave", "OuterMethodWeave");
        assertEquals(10, Harness.call(ledger, "add", 5));
        assertEquals(Arrays.asList("before", "after", "before", "after"), log(ledger));
        assertEquals(1700L, Harness.call(ledger, "square", 3L));
    }

    @Test
    void wrapsAndModifiesInterfaceDefaultMethods() throws Exception {
        ClassSource source = ClassSource.of(FeatureTest.class.getClassLoader());
        String speaker = Harness.FIXTURES + "feature.Speaker";
        Weaver weaver = Weaver.builder().source(source).add(Harness.FIXTURES + "feature.SpeakerWeave").build();
        Class<?> impl = Harness.load(weaver, source, speaker + "$Impl", speaker);
        Object woven = impl.getConstructor().newInstance();
        assertEquals("> hi Bob?!", impl.getMethod("speak", String.class).invoke(woven, "Bob"));
    }

    @Test
    void makesShadowedFinalFieldsWritable() throws Exception {
        Object ledger = ledger("MutableWeave");
        Harness.call(ledger, "reset");
        java.lang.reflect.Field limit = ledger.getClass().getDeclaredField("limit");
        limit.setAccessible(true);
        assertEquals(99, limit.get(ledger));
    }

    @Test
    void checksWeavesWithoutLoadingAndCanFilterThem() {
        ClassSource source = ClassSource.of(FeatureTest.class.getClassLoader());
        String weave = Harness.FIXTURES + "feature.MissingWeave";
        List<String> problems = Weaver.builder().source(source).add(weave).build().check(source);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).contains("found 0"), problems.get(0));
        assertTrue(Weaver.builder().source(source).filter((target, name) -> false).add(weave).build()
                .targets().isEmpty());
    }
}
