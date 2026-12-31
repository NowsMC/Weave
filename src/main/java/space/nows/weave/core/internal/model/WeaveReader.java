package space.nows.weave.core.internal.model;

import org.apache.bcel.classfile.ClassParser;
import org.apache.bcel.classfile.JavaClass;
import space.nows.weave.core.WeaveException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class WeaveReader {
    private WeaveReader() {
    }

    public static JavaClass parse(String name, byte[] bytes) throws IOException {
        return new ClassParser(new ByteArrayInputStream(bytes), name).parse();
    }

    public static List<WeaveClass> read(String name, byte[] bytes) throws IOException {
        JavaClass parsed = parse(name, bytes);
        Annotations weave = Annotations.find(parsed.getAnnotationEntries(), "Weave");
        if (weave == null) {
            throw new WeaveException(name + " is not annotated with @Weave");
        }
        Set<String> targets = new LinkedHashSet<>(weave.classNames("value"));
        targets.addAll(weave.strings("target"));
        if (targets.isEmpty()) {
            throw new WeaveException(name + ": @Weave needs a value or a target");
        }
        List<WeaveClass> result = new ArrayList<>();
        for (String target : targets) {
            result.add(new WeaveClass(name, target.replace('/', '.'), weave.integer("priority", 1000), bytes));
        }
        return result;
    }
}
