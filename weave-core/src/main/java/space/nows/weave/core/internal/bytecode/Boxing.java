package space.nows.weave.core.internal.bytecode;

import org.apache.bcel.Const;
import org.apache.bcel.generic.BasicType;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.ReferenceType;
import org.apache.bcel.generic.Type;

public final class Boxing {
    private Boxing() {
    }

    private static String wrapper(BasicType type) {
        switch (type.getType()) {
            case Const.T_BOOLEAN: return "java.lang.Boolean";
            case Const.T_BYTE: return "java.lang.Byte";
            case Const.T_CHAR: return "java.lang.Character";
            case Const.T_SHORT: return "java.lang.Short";
            case Const.T_INT: return "java.lang.Integer";
            case Const.T_LONG: return "java.lang.Long";
            case Const.T_FLOAT: return "java.lang.Float";
            default: return "java.lang.Double";
        }
    }

    public static void box(InstructionList out, InstructionFactory factory, Type type) {
        if (type instanceof BasicType) {
            String wrapper = wrapper((BasicType) type);
            out.append(factory.createInvoke(wrapper, "valueOf", new ObjectType(wrapper),
                    new Type[] {type}, Const.INVOKESTATIC));
        }
    }

    public static void unbox(InstructionList out, InstructionFactory factory, Type type) {
        if (type instanceof BasicType) {
            String wrapper = wrapper((BasicType) type);
            out.append(factory.createCheckCast(new ObjectType(wrapper)));
            out.append(factory.createInvoke(wrapper, type + "Value", type, Type.NO_ARGS, Const.INVOKEVIRTUAL));
        } else if (!type.equals(Type.OBJECT)) {
            out.append(factory.createCheckCast((ReferenceType) type));
        }
    }
}
