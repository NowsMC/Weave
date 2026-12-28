package space.nows.weave.core.internal.transform;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.classfile.FieldOrMethod;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.NestMembers;
import space.nows.weave.core.WeaveException;

final class Schema {
    private Schema() {
    }

    static void requireSame(JavaClass before, JavaClass after) {
        Set<String> expected = describe(before);
        Set<String> actual = describe(after);
        if (!expected.equals(actual)) {
            Set<String> changed = new LinkedHashSet<>(actual);
            changed.removeAll(expected);
            Set<String> missing = new LinkedHashSet<>(expected);
            missing.removeAll(actual);
            throw new WeaveException(before.getClassName() + " is already loaded, so its shape cannot change; "
                    + "added: " + changed + ", removed: " + missing);
        }
    }

    private static Set<String> describe(JavaClass clazz) {
        Set<String> result = new LinkedHashSet<>();
        result.add("class " + (clazz.getAccessFlags() & ~Const.ACC_SUPER) + " extends " + clazz.getSuperclassName()
                + " implements " + Arrays.toString(clazz.getInterfaceNames()));
        add(result, "field ", clazz.getFields());
        add(result, "method ", clazz.getMethods());
        for (Attribute attribute : clazz.getAttributes()) {
            if (attribute instanceof NestMembers) {
                result.add("nest members " + Arrays.toString(((NestMembers) attribute).getClassNames()));
            }
        }
        return result;
    }

    private static void add(Set<String> result, String kind, FieldOrMethod[] members) {
        for (FieldOrMethod member : members) {
            result.add(kind + member.getAccessFlags() + " " + member.getName() + " " + member.getSignature());
        }
    }
}
