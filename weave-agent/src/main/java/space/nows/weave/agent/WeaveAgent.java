package space.nows.weave.agent;

import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Weaver;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Paths;
import java.security.ProtectionDomain;

public final class WeaveAgent {
    private WeaveAgent() {
    }

    public static void premain(String arguments, Instrumentation instrumentation) {
        boolean strict = false;
        String export = null;
        for (String option : (arguments == null ? "" : arguments).split(",")) {
            if (option.equals("strict")) {
                strict = true;
            } else if (option.startsWith("export=")) {
                export = option.substring("export=".length());
            } else if (!option.isEmpty()) {
                throw new IllegalArgumentException("Unknown Weave agent option: " + option);
            }
        }
        ClassLoader system = ClassLoader.getSystemClassLoader();
        Weaver.Builder builder = Weaver.builder().source(ClassSource.of(system)).discover(system);
        if (export != null) {
            builder.exportTo(Paths.get(export));
        }
        Weaver weaver = builder.build();
        if (!weaver.targets().isEmpty()) {
            instrumentation.addTransformer(new Transformer(weaver, new ClassDefiner(instrumentation), strict));
        }
    }

    private static final class Transformer implements ClassFileTransformer {
        private final Weaver weaver;
        private final ClassDefiner definer;
        private final boolean strict;

        Transformer(Weaver weaver, ClassDefiner definer, boolean strict) {
            this.definer = definer;
            this.weaver = weaver;
            this.strict = strict;
        }

        @Override
        public byte[] transform(ClassLoader loader, String internalName, Class<?> redefined,
                                ProtectionDomain domain, byte[] bytes) {
            if (internalName == null || redefined != null) {
                return null;
            }
            String name = internalName.replace('/', '.');
            if (!weaver.targets().contains(name)) {
                return null;
            }
            try {
                byte[] result = weaver.transform(name, bytes, ClassSource.of(loader));
                definer.define(loader, weaver.generatedClasses(name));
                return result;
            } catch (Throwable failure) {
                System.err.println("[weave] " + failure.getMessage());
                failure.printStackTrace();
                if (strict) {
                    Runtime.getRuntime().halt(70);
                }
                return null;
            }
        }
    }
}
