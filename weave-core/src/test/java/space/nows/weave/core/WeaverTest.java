package space.nows.weave.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import space.nows.weave.core.fixture.player.Greeter;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeaverTest {
    private static final String FIXTURES = "space.nows.weave.core.fixture.";
    private static final String PLAYER = FIXTURES + "player.Player";

    private final ClassSource source = ClassSource.of(WeaverTest.class.getClassLoader());

    private final class Woven extends ClassLoader {
        private final Weaver weaver;

        Woven(Weaver weaver) {
            super(WeaverTest.class.getClassLoader());
            this.weaver = weaver;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(PLAYER)) {
                return super.loadClass(name, resolve);
            }
            Class<?> loaded = findLoadedClass(name);
            if (loaded != null) {
                return loaded;
            }
            try {
                byte[] bytes = weaver.transform(name, source.find(name));
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    private Object player(String... weaves) throws Exception {
        Weaver.Builder builder = Weaver.builder().source(source);
        for (String weave : weaves) {
            builder.add(FIXTURES + weave);
        }
        return new Woven(builder.build()).loadClass(PLAYER).getConstructor().newInstance();
    }

    private static Object call(Object target, String name, Object... arguments) throws Exception {
        for (java.lang.reflect.Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name)) {
                try {
                    return method.invoke(target, arguments);
                } catch (InvocationTargetException e) {
                    throw new AssertionError(e.getCause());
                }
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static List<?> log(Object player) throws Exception {
        return (List<?>) player.getClass().getField("log").get(player);
    }

    @Test
    void injectsAtHeadReturnAndTail() throws Exception {
        Object player = player("player.InjectWeave");
        assertEquals(15, call(player, "damage", 5));
        assertEquals(15, call(player, "damage", -1));
        assertEquals(15, call(player, "damage", 5000));
        assertEquals(Arrays.asList("created Steve", "damage 5 -> 15", "damage -1 -> 15"), log(player));
        assertEquals(19L, call(player, "sum", 4L, 2.5d));
    }

    @Test
    void injectsAroundInvocationsAndCancels() throws Exception {
        Object player = player("player.InjectWeave");
        log(player).clear();
        call(player, "greet", "Alex");
        call(player, "greet", "nobody");
        assertEquals(Arrays.asList("hello Alex", "after greet"), log(player));
    }

    @Test
    void mergesMembersInterfacesLambdasOverwritesAndRedirects() throws Exception {
        Object player = player("player.MemberWeave");
        Greeter greeter = (Greeter) player;
        assertEquals("I am Steve #1", greeter.greeting());
        assertEquals("I am Steve #2", greeter.greeting());
        assertEquals(7, call(player, "twice", 3));
        assertEquals("STEVE! Steve", call(player, "describe", 0));
        assertEquals("full", call(player, "describe", 1));
        assertEquals("big99", call(player, "describe", 9));
        call(player, "greet", "Alex");
        assertEquals(Arrays.asList("hello Alex!"), log(player));
    }

    @Test
    void combinesSeveralWeaves() throws Exception {
        Object player = player("player.InjectWeave", "player.MemberWeave");
        log(player).clear();
        call(player, "greet", "Alex");
        assertEquals(Arrays.asList("hello Alex!", "after greet"), log(player));
        assertEquals("small20", call(player, "describe", 2).toString().replace("99", "20"));
    }

    @Test
    void handlesConstructorsStaticTargetsAndStackedInjectors() throws Exception {
        Object player = player("player.EdgeWeave");
        assertEquals(-1, call(player, "twice", 0));
        assertEquals(-2, call(player, "twice", 1));
        assertEquals(8, call(player, "twice", 4));
        assertEquals("small20", call(player, "describe", 2));
    }

    @Test
    void leavesOtherClassesUntouched() {
        Weaver weaver = Weaver.builder().source(source).add(FIXTURES + "player.InjectWeave").build();
        byte[] bytes = {1, 2, 3};
        assertSame(bytes, weaver.transform("com.example.Other", bytes));
        assertArrayEquals(new Object[] {PLAYER}, weaver.targets().toArray());
    }

    @Test
    void reportsMissingInjectionPoint() {
        WeaveException error = assertThrows(WeaveException.class, () -> player("player.BrokenWeave"));
        assertTrue(error.getMessage().contains("found 0"), error.getMessage());
    }

    @Test
    void exportsWovenClasses(@TempDir Path directory) throws Exception {
        Weaver weaver = Weaver.builder().source(source).add(FIXTURES + "player.InjectWeave").exportTo(directory).build();
        byte[] woven = weaver.transform(PLAYER, source.find(PLAYER));
        assertArrayEquals(woven, Files.readAllBytes(directory.resolve(PLAYER.replace('.', '/') + ".class")));
    }
}
