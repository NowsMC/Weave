package space.nows.weave.core.internal.target;

import org.apache.bcel.Const;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.frame.TypeResolver;

public final class TargetContext {
    public final String name;
    public final ClassGen clazz;
    public final ConstantPoolGen pool;
    public final InstructionFactory factory;

    public final TypeResolver types;
    public Selectors selectors = new Selectors(null);
    private int counter;

    public TargetContext(String name, ClassGen clazz, TypeResolver types) {
        this.types = types;
        this.name = name;
        this.clazz = clazz;
        this.pool = clazz.getConstantPool();
        this.factory = new InstructionFactory(clazz, pool);
    }

    public void invokeMerged(InstructionList out, Method method, String mergedName) {
        String descriptor = method.getSignature();
        out.append(factory.createInvoke(name, mergedName,
                Type.getReturnType(descriptor),
                Type.getArgumentTypes(descriptor),
                method.isStatic() ? Const.INVOKESTATIC : Const.INVOKESPECIAL));
    }

    public int nextId() {
        return counter++;
    }

    public String uniqueName(String name) {
        String candidate;
        do {
            candidate = "weave$" + nextId() + "$" + name.replace("weave$", "");
        } while (clazz.containsField(candidate) != null || hasMethodNamed(candidate));
        return candidate;
    }

    private boolean hasMethodNamed(String name) {
        for (Method method : clazz.getMethods()) {
            if (method.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    public Method findMethod(String name, String descriptor) {
        for (Method method : clazz.getMethods()) {
            if (method.getName().equals(name) && method.getSignature().equals(descriptor)) {
                return method;
            }
        }
        return null;
    }
}
