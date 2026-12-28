package space.nows.weave.core.internal.bytecode;

import org.apache.bcel.classfile.Constant;
import org.apache.bcel.classfile.ConstantInvokeDynamic;
import org.apache.bcel.classfile.ConstantMethodHandle;
import org.apache.bcel.classfile.ConstantMethodType;
import org.apache.bcel.generic.ConstantPoolGen;

public final class Pool {
    private Pool() {
    }

    public static int methodType(ConstantPoolGen pool, int descriptorIndex) {
        return append(pool, new ConstantMethodType(descriptorIndex));
    }

    public static int methodHandle(ConstantPoolGen pool, int kind, int referenceIndex) {
        return append(pool, new ConstantMethodHandle(kind, referenceIndex));
    }

    public static int invokeDynamic(ConstantPoolGen pool, int bootstrapIndex, int nameAndTypeIndex) {
        return append(pool, new ConstantInvokeDynamic(bootstrapIndex, nameAndTypeIndex));
    }

    private static int append(ConstantPoolGen pool, Constant constant) {
        int index = pool.addUtf8("weave:slot:" + pool.getSize());
        pool.setConstant(index, constant);
        return index;
    }
}
