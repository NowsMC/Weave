package space.nows.weave.agent;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

final class ClassDefiner {
    private final Method define;

    ClassDefiner(Instrumentation instrumentation) {
        try {
            open(instrumentation);
            define = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class,
                    int.class);
            define.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot define generated classes on this JVM", e);
        }
    }

    private static void open(Instrumentation instrumentation) throws ReflectiveOperationException {
        Method getModule;
        try {
            getModule = Class.class.getMethod("getModule");
        } catch (NoSuchMethodException e) {
            return;
        }
        Class<?> module = Class.forName("java.lang.Module");
        Method redefine = Instrumentation.class.getMethod("redefineModule", module, Set.class, Map.class, Map.class,
                Set.class, Map.class);
        redefine.invoke(instrumentation, getModule.invoke(ClassLoader.class), Collections.emptySet(),
                Collections.emptyMap(),
                Collections.singletonMap("java.lang", Collections.singleton(getModule.invoke(ClassDefiner.class))),
                Collections.emptySet(), Collections.emptyMap());
    }

    void define(ClassLoader loader, Map<String, byte[]> classes) throws ReflectiveOperationException {
        for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
            ClassLoader owner = loader == null ? ClassLoader.getSystemClassLoader() : loader;
            byte[] bytes = entry.getValue();
            define.invoke(owner, entry.getKey(), bytes, 0, bytes.length);
        }
    }
}
