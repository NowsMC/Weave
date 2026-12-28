package space.nows.weave.core.internal.bytecode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.classfile.BootstrapMethod;
import org.apache.bcel.classfile.BootstrapMethods;
import org.apache.bcel.generic.ClassGen;

public final class BootstrapMethodTable {
    private final List<BootstrapMethod> methods = new ArrayList<>();
    private BootstrapMethods original;
    private boolean changed;

    public BootstrapMethodTable(ClassGen target) {
        for (Attribute attribute : target.getAttributes()) {
            if (attribute instanceof BootstrapMethods) {
                original = (BootstrapMethods) attribute;
                methods.addAll(Arrays.asList(original.getBootstrapMethods()));
            }
        }
    }

    public static BootstrapMethod[] of(Attribute[] attributes) {
        for (Attribute attribute : attributes) {
            if (attribute instanceof BootstrapMethods) {
                return ((BootstrapMethods) attribute).getBootstrapMethods();
            }
        }
        return new BootstrapMethod[0];
    }

    public int add(int methodRef, int[] arguments) {
        methods.add(new BootstrapMethod(methodRef, arguments));
        changed = true;
        return methods.size() - 1;
    }

    public void writeTo(ClassGen target) {
        if (!changed) {
            return;
        }
        int length = 2;
        for (BootstrapMethod method : methods) {
            length += 4 + 2 * method.getNumBootstrapArguments();
        }
        if (original != null) {
            target.removeAttribute(original);
        }
        int nameIndex = target.getConstantPool().addUtf8("BootstrapMethods");
        target.addAttribute(new BootstrapMethods(nameIndex, length,
                methods.toArray(new BootstrapMethod[0]), target.getConstantPool().getConstantPool()));
    }
}
