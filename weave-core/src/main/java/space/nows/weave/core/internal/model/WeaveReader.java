package space.nows.weave.core.internal.model;

import org.apache.bcel.classfile.ClassParser;
import org.apache.bcel.classfile.JavaClass;
import space.nows.weave.core.WeaveException;

import java.io.ByteArrayInputStream;
import java.io.IOException;

public final class WeaveReader {
    private WeaveReader() {
    }

    public static JavaClass parse(String name, byte[] bytes) throws IOException {
        return new ClassParser(new ByteArrayInputStream(bytes), name).parse();
    }

    public static WeaveClass read(String name, byte[] bytes) throws IOException {
        JavaClass parsed = parse(name, bytes);
        Annotations weave = Annotations.find(parsed.getAnnotationEntries(), "Weave");
        if (weave == null) {
            throw new WeaveException(name + " is not annotated with @Weave");
        }
        if (parsed.isInterface()) {
            throw new WeaveException(name + ": a weave must be a class, not an interface");
        }
        String byClass = weave.className("value");
        String byName = weave.string("target", "");
        if ((byClass == null) == byName.isEmpty()) {
            throw new WeaveException(name + ": set exactly one of @Weave value or target");
        }
        return new WeaveClass(name, byClass != null ? byClass : byName,
                weave.integer("priority", 1000), bytes);
    }
}
