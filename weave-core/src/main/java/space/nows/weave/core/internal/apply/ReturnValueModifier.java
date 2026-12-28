package space.nows.weave.core.internal.apply;

import java.util.ArrayList;
import java.util.List;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.Type;

final class ReturnValueModifier {
    private ReturnValueModifier() {
    }

    static void apply(TargetContext target, Handler handler, Code code) {
        Type type = code.method.getReturnType();
        if (type.equals(Type.VOID)) {
            throw handler.error("the target method returns nothing");
        }
        Modifiers.checkUnary(handler, code, type);
        List<InstructionHandle> points = new ArrayList<>();
        for (InstructionHandle handle : code.original) {
            if (handle.getInstruction() instanceof ReturnInstruction) {
                points.add(handle);
            }
        }
        points = Modifiers.ordinal(handler, points);
        handler.checkRequired(points.size());
        for (InstructionHandle point : points) {
            InstructionList block = new InstructionList();
            Modifiers.modify(target, handler, code, type, block);
            code.insertBefore(point, block);
        }
    }
}
