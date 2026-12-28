package space.nows.weave.core.internal.apply;

import org.apache.bcel.Const;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.frame.TypeResolver;

final class TargetContext {
    final String name;
    final ClassGen clazz;
    final ConstantPoolGen pool;
    final InstructionFactory factory;

    final TypeResolver types;
    Selectors selectors = new Selectors(null);

    TargetContext(String name, ClassGen clazz, TypeResolver types) {
        this.types = types;
        this.name = name;
        this.clazz = clazz;
        this.pool = clazz.getConstantPool();
        this.factory = new InstructionFactory(clazz, pool);
    }

    void invokeMerged(InstructionList out, Method method, String mergedName) {
        String descriptor = method.getSignature();
        out.append(factory.createInvoke(name, mergedName,
                Type.getReturnType(descriptor),
                Type.getArgumentTypes(descriptor),
                method.isStatic() ? Const.INVOKESTATIC : Const.INVOKESPECIAL));
    }
}
