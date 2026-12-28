package space.nows.weave.core;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;

final class Harness {
    static final String FIXTURES = "space.nows.weave.core.fixture.";

    private Harness() {
    }

    static Class<?> weave(String target, String... weaves) throws ClassNotFoundException {
        ClassSource source = ClassSource.of(Harness.class.getClassLoader());
        Weaver.Builder builder = Weaver.builder().source(source);
        for (String weave : weaves) {
            builder.add(FIXTURES + weave);
        }
        return load(builder.build(), source, FIXTURES + target);
    }

    static Class<?> load(Weaver weaver, ClassSource source, String woven, String... alongside)
            throws ClassNotFoundException {
        ClassLoader loader = new ClassLoader(Harness.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                byte[] generated = weaver.generatedClass(name);
                if (!name.equals(woven) && generated == null && !Arrays.asList(alongside).contains(name)) {
                    return super.loadClass(name, resolve);
                }
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null) {
                    return loaded;
                }
                try {
                    byte[] bytes = generated != null ? generated : weaver.transform(name, source.find(name));
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        };
        return Class.forName(woven, true, loader);
    }

    static Object call(Object target, String name, Object... arguments) throws Exception {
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
}
