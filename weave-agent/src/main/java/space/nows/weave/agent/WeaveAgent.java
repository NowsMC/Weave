package space.nows.weave.agent;

import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Weaver;

import java.io.IOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;

public final class WeaveAgent {
    private WeaveAgent() {
    }

    public static void premain(String arguments, Instrumentation instrumentation) throws IOException {
        AgentOptions options = AgentOptions.parse(arguments);
        Weaver weaver = prepare(options, instrumentation);
        instrumentation.addTransformer(
                new Transformer(weaver, new ClassDefiner(instrumentation), options.strict, false));
    }

    public static void agentmain(String arguments, Instrumentation instrumentation)
            throws IOException, UnmodifiableClassException {
        AgentOptions options = AgentOptions.parse(arguments);
        Weaver weaver = prepare(options, instrumentation);
        Transformer transformer = new Transformer(weaver, new ClassDefiner(instrumentation), false, true);
        instrumentation.addTransformer(transformer, true);
        List<Class<?>> loaded = new ArrayList<>();
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if (weaver.targets(type.getName()) && instrumentation.isModifiableClass(type)) {
                loaded.add(type);
            }
        }
        if (!loaded.isEmpty()) {
            instrumentation.retransformClasses(loaded.toArray(new Class<?>[0]));
        }
        if (transformer.failure != null) {
            throw transformer.failure;
        }
    }

    private static Weaver prepare(AgentOptions options, Instrumentation instrumentation) throws IOException {
        for (String path : options.weaves) {
            instrumentation.appendToSystemClassLoaderSearch(new JarFile(path));
        }
        return options.weaver(ClassLoader.getSystemClassLoader());
    }

    private static final class Transformer implements ClassFileTransformer {
        private final Weaver weaver;
        private final ClassDefiner definer;
        private final boolean strict;
        private final boolean attached;
        private volatile RuntimeException failure;

        Transformer(Weaver weaver, ClassDefiner definer, boolean strict, boolean attached) {
            this.weaver = weaver;
            this.definer = definer;
            this.strict = strict;
            this.attached = attached;
        }

        @Override
        public byte[] transform(ClassLoader loader, String internalName, Class<?> classBeingRedefined,
                                ProtectionDomain protectionDomain, byte[] bytes) {
            if (internalName == null) {
                return null;
            }
            String name = internalName.replace('/', '.');
            if (!weaver.targets(name)) {
                return null;
            }
            try {
                if (attached) {
                    return weaver.retransform(name, bytes, ClassSource.of(loader));
                }
                byte[] result = weaver.transform(name, bytes, ClassSource.of(loader));
                definer.define(loader, weaver.generatedClasses(name));
                return result;
            } catch (ReflectiveOperationException e) {
                return fail(new IllegalStateException("Cannot define classes generated for " + name, e));
            } catch (RuntimeException e) {
                return fail(e);
            }
        }

        private byte[] fail(RuntimeException e) {
            System.err.println("[weave] " + e.getMessage());
            if (strict) {
                Runtime.getRuntime().halt(1);
            }
            failure = e;
            return null;
        }
    }
}
