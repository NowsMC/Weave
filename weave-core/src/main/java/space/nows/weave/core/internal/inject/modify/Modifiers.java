package space.nows.weave.core.internal.inject.modify;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.apache.bcel.Const;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.TargetContext;

final class Modifiers {
    private Modifiers() {
    }

    static List<InstructionHandle> ordinal(Handler handler, List<InstructionHandle> points) {
        return ordinal(handler.annotation.integer("ordinal", -1), points);
    }

    static List<InstructionHandle> ordinal(int ordinal, List<InstructionHandle> points) {
        if (ordinal < 0) {
            return points;
        }
        return ordinal < points.size() ? Collections.singletonList(points.get(ordinal)) : Collections.emptyList();
    }

    static void checkUnary(Handler handler, Code code, Type type) {
        if (!handler.method.getReturnType().equals(type)
                || !Arrays.equals(handler.method.getArgumentTypes(), new Type[] {type})) {
            throw handler.error("handler must be " + type + " (" + type + ")");
        }
        if (!handler.method.isStatic()
                && (code.method.isStatic() || code.method.getName().equals(Const.CONSTRUCTOR_NAME))) {
            throw handler.error("handler must be static in a static method or constructor");
        }
    }

    static void modify(TargetContext target, Handler handler, Code code, Type type, InstructionList out) {
        if (!handler.method.isStatic()) {
            int slot = code.newLocal(type);
            out.append(InstructionFactory.createStore(type, slot));
            out.append(new ALOAD(0));
            out.append(InstructionFactory.createLoad(type, slot));
        }
        target.invokeMerged(out, handler.method, handler.mergedName);
    }
}
