package space.nows.weave.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OddityTest {
    private static Object run(String weave, String method, Object... arguments) throws Exception {
        Class<?> woven = Harness.weave("odd.Oddity", "odd." + weave);
        return Harness.call(woven.getConstructor().newInstance(), method, arguments);
    }

    @Test
    void storeSeesIncrementInstructions() throws Exception {
        assertEquals(150, run("IincWeave", "ticks"));
    }

    @Test
    void storeOrdinalCountsIncrementInstructions() throws Exception {
        assertEquals(106, run("IincOrdinalWeave", "ticks"));
    }

    @Test
    void modifiesALoopCounter() throws Exception {
        assertEquals(3, run("CounterWeave", "loop", 4));
    }

    @Test
    void cancelsWhileAnUninitializedObjectIsOnTheStack() throws Exception {
        assertEquals("nobody", run("NestedNewWeave", "nested", new Object[] {null}));
        assertEquals("Alex!", run("NestedNewWeave", "nested", "Alex"));
    }

    @Test
    void cancelsWithAnArray() throws Exception {
        assertArrayEquals(new int[] {9}, (int[]) run("ArrayWeave", "numbers"));
    }

    @Test
    void modifiesReturnsThatPassThroughFinally() throws Exception {
        assertEquals(-7, run("FinallyWeave", "cleanup", -7));
    }

    @Test
    void capturesTwoSlotLocals() throws Exception {
        assertEquals(6002.0, run("WideWeave", "wide", 3L, 4.0));
    }
}
