package space.nows.weave.core.internal.frame;

import org.apache.bcel.classfile.ClassParser;
import org.apache.bcel.classfile.JavaClass;
import space.nows.weave.core.ClassSource;
import space.nows.weave.core.WeaveException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class TypeResolver {
    private static final String OBJECT = "java/lang/Object";

    private final ClassSource source;

    private final Map<String, String> parents = new HashMap<>();

    public TypeResolver(ClassSource source, String targetName, String targetSuperName) {
        this.source = source;

        parents.put(targetName.replace('.', '/'), targetSuperName.replace('.', '/'));
    }

    String commonSuperclass(String a, String b) {
        if (a.equals(b)) {
            return a;
        }
        if (a.startsWith("[") || b.startsWith("[")) {
            return commonArray(a, b);
        }
        Set<String> chain = new LinkedHashSet<>();
        for (String type = a; type != null; type = parent(type)) {
            chain.add(type);
        }
        for (String type = b; type != null; type = parent(type)) {
            if (chain.contains(type)) {
                return type;
            }
        }
        return OBJECT;
    }

    private String commonArray(String a, String b) {
        if (!a.startsWith("[") || !b.startsWith("[")) {
            return OBJECT;
        }
        String first = a.substring(1);
        String second = b.substring(1);
        if (isReference(first) && isReference(second)) {
            String common = commonSuperclass(internal(first), internal(second));
            return common.startsWith("[") ? "[" + common : "[L" + common + ";";
        }
        return OBJECT;
    }

    private static boolean isReference(String descriptor) {
        return descriptor.startsWith("L") || descriptor.startsWith("[");
    }

    private static String internal(String descriptor) {
        return descriptor.startsWith("L") ? descriptor.substring(1, descriptor.length() - 1) : descriptor;
    }

    private String parent(String type) {
        if (type.equals(OBJECT)) {
            return null;
        }
        String parent = parents.get(type);
        if (parent == null) {
            parent = read(type.replace('/', '.'));
            parents.put(type, parent);
        }
        return parent;
    }

    private String read(String className) {
        try {
            byte[] bytes = source.find(className);
            if (bytes == null) {
                System.err.println("[weave] " + className + " not found while computing stack frames; "
                        + "treating it as a direct subclass of java.lang.Object");
                return OBJECT;
            }
            JavaClass parsed = new ClassParser(new ByteArrayInputStream(bytes), className).parse();
            return parsed.isInterface() ? OBJECT : parsed.getSuperclassName().replace('.', '/');
        } catch (IOException e) {
            throw new WeaveException("Cannot read class " + className, e);
        }
    }
}
