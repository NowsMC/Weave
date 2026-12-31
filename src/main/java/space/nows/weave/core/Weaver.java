package space.nows.weave.core;

import space.nows.weave.core.internal.model.WeaveIndex;
import space.nows.weave.core.internal.transform.ClassWeaver;
import space.nows.weave.core.internal.transform.WovenClass;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.model.WeaveReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

public final class Weaver {
    public static final String INDEX_RESOURCE = "META-INF/weaves";

    private final Map<String, List<WeaveClass>> byTarget;
    private final ClassSource source;
    private final Path export;
    private final Mappings mappings;
    private final Map<String, Map<String, byte[]>> generated = new ConcurrentHashMap<>();
    private final Map<String, byte[]> generatedByName = new ConcurrentHashMap<>();

    private Weaver(Map<String, List<WeaveClass>> byTarget, ClassSource source, Path export, Mappings mappings) {
        this.mappings = mappings;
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

    public Map<String, byte[]> generatedClasses(String targetName) {
        return generated.getOrDefault(targetName, Collections.emptyMap());
    }

    public byte[] generatedClass(String name) {
        byte[] bytes = generatedByName.get(name);
        return bytes == null ? null : bytes.clone();
    }

    public boolean targets(String className) {
        return byTarget.containsKey(className);
    }

    public List<String> check(ClassSource classes) {
        List<String> problems = new ArrayList<>();
        for (String target : byTarget.keySet()) {
            try {
                byte[] bytes = classes.find(target);
                if (bytes == null) {
                    problems.add(target + ": class not found, needed by " + byTarget.get(target).stream()
                            .map(WeaveClass::name).collect(Collectors.joining(", ")));
                } else {
                    transform(target, bytes, classes);
                }
            } catch (IOException | WeaveException e) {
                problems.add(e.getMessage());
            }
        }
        return problems;
    }

    public byte[] transform(String className, byte[] classBytes) {
        return transform(className, classBytes, source);
    }

    public byte[] transform(String className, byte[] classBytes, ClassSource hierarchy) {
        return weave(className, classBytes, hierarchy, false);
    }

    public byte[] retransform(String className, byte[] classBytes, ClassSource hierarchy) {
        return weave(className, classBytes, hierarchy, true);
    }

    private byte[] weave(String className, byte[] classBytes, ClassSource hierarchy, boolean loaded) {
        List<WeaveClass> weaves = byTarget.get(className);
        if (weaves == null) {
            return classBytes;
        }
        try {
            WovenClass woven = ClassWeaver.weave(className, classBytes, weaves, hierarchy, mappings, loaded);
            byte[] result = woven.bytes();
            generated.put(className, woven.generated());
            generatedByName.putAll(woven.generated());
            if (export != null) {
                write(className, result);
                for (Map.Entry<String, byte[]> entry : woven.generated().entrySet()) {
                    write(entry.getKey(), entry.getValue());
                }
            }
            return result;
        } catch (WeaveException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new WeaveException("Failed to weave " + className + ": " + e.getMessage(), e);
        }
    }

    private void write(String className, byte[] bytes) throws IOException {
        Path file = export.resolve(className.replace('.', '/') + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
    }

    public static final class Builder {
        private final Set<String> names = new LinkedHashSet<>();
        private ClassSource source = ClassSource.of(Thread.currentThread().getContextClassLoader());

        private Path export;
        private Mappings mappings;
        private BiPredicate<String, String> filter = (target, weave) -> true;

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

        public Builder mappings(Mappings names) {
            mappings = Objects.requireNonNull(names, "names");
            return this;
        }

        public Builder filter(BiPredicate<String, String> applies) {
            filter = Objects.requireNonNull(applies, "applies");
            return this;
        }

        public Builder add(String weaveClassName) {
            names.add(Objects.requireNonNull(weaveClassName, "weaveClassName"));
            return this;
        }

        public Builder discover(ClassLoader loader) {
            names.addAll(WeaveIndex.read(loader, INDEX_RESOURCE));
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
                    for (WeaveClass weave : WeaveReader.read(name, bytes)) {
                        if (mappings != null) {
                            weave = new WeaveClass(name, mappings.runtimeClass(weave.target().replace('.', '/'))
                                    .replace('/', '.'), weave.priority(), bytes);
                        }
                        if (filter.test(weave.target(), name)) {
                            byTarget.computeIfAbsent(weave.target(), key -> new ArrayList<>()).add(weave);
                        }
                    }
                } catch (IOException e) {
                    throw new WeaveException("Cannot read weave class " + name, e);
                }
            }
            for (List<WeaveClass> weaves : byTarget.values()) {
                weaves.sort(Comparator.comparingInt(WeaveClass::priority).thenComparing(WeaveClass::name));
            }
            return new Weaver(byTarget, source, export, mappings);
        }
    }
}
