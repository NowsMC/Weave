package space.nows.weave.core;

import space.nows.weave.core.internal.apply.ClassWeaver;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.model.WeaveReader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class Weaver {
    public static final String INDEX_RESOURCE = "META-INF/weaves";

    private final Map<String, List<WeaveClass>> byTarget;
    private final ClassSource source;
    private final Path export;

    private Weaver(Map<String, List<WeaveClass>> byTarget, ClassSource source, Path export) {
        this.byTarget = byTarget;
        this.source = source;
        this.export = export;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Set<String> targets() {
        return Collections.unmodifiableSet(byTarget.keySet());
    }

    public byte[] transform(String className, byte[] classBytes) {
        return transform(className, classBytes, source);
    }

    public byte[] transform(String className, byte[] classBytes, ClassSource hierarchy) {
        List<WeaveClass> weaves = byTarget.get(className);
        if (weaves == null) {
            return classBytes;
        }
        try {
            byte[] result = ClassWeaver.weave(className, classBytes, weaves, hierarchy);
            if (export != null) {
                Path file = export.resolve(className.replace('.', '/') + ".class");
                Files.createDirectories(file.getParent());
                Files.write(file, result);
            }
            return result;
        } catch (WeaveException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new WeaveException("Failed to weave " + className + ": " + e.getMessage(), e);
        }
    }

    public static final class Builder {
        private final Set<String> names = new LinkedHashSet<>();
        private ClassSource source = ClassSource.of(Thread.currentThread().getContextClassLoader());

        private Path export;

        private Builder() {
        }

        public Builder source(ClassSource classSource) {
            source = Objects.requireNonNull(classSource, "classSource");
            return this;
        }

        public Builder exportTo(Path directory) {
            export = Objects.requireNonNull(directory, "directory");
            return this;
        }

        public Builder add(String weaveClassName) {
            names.add(Objects.requireNonNull(weaveClassName, "weaveClassName"));
            return this;
        }

        public Builder discover(ClassLoader loader) {
            try {
                Enumeration<URL> indexes = loader.getResources(INDEX_RESOURCE);
                while (indexes.hasMoreElements()) {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                            indexes.nextElement().openStream(), StandardCharsets.UTF_8))) {
                        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                            String name = line.split("#", 2)[0].trim();
                            if (!name.isEmpty()) {
                                names.add(name);
                            }
                        }
                    }
                }
            } catch (IOException e) {
                throw new WeaveException("Cannot read " + INDEX_RESOURCE, e);
            }
            return this;
        }

        public Weaver build() {
            Map<String, List<WeaveClass>> byTarget = new LinkedHashMap<>();
            for (String name : names) {
                try {
                    byte[] bytes = source.find(name);
                    if (bytes == null) {
                        throw new WeaveException("Weave class not found: " + name);
                    }
                    WeaveClass weave = WeaveReader.read(name, bytes);
                    byTarget.computeIfAbsent(weave.target(), key -> new ArrayList<>()).add(weave);
                } catch (IOException e) {
                    throw new WeaveException("Cannot read weave class " + name, e);
                }
            }
            for (List<WeaveClass> weaves : byTarget.values()) {
                weaves.sort(Comparator.comparingInt(WeaveClass::priority).thenComparing(WeaveClass::name));
            }
            return new Weaver(byTarget, source, export);
        }
    }
}
