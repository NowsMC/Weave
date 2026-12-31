package space.nows.weave.core.internal.inject.modify;

import java.util.ArrayList;
import java.util.List;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class ReturnValueModifier {
    private ReturnValueModifier() {
    }

    public static int apply(TargetContext target, Handler handler, Code code) {
        Type type = code.method.getReturnType();
        if (type.equals(Type.VOID)) {
            throw handler.error("the target method returns nothing");
        }
        Modifiers.checkUnary(handler, code, type);
        List<InstructionHandle> points = new ArrayList<>();
        for (InstructionHandle handle : Points.within(target, code, handler.slice())) {
            if (code.instruction(handle) instanceof ReturnInstruction) {
                points.add(handle);
            }
        }
        points = Modifiers.ordinal(handler, points);
        for (InstructionHandle point : points) {
            InstructionList block = new InstructionList();
            Modifiers.modify(target, handler, code, type, block);
            code.insertBefore(point, block);
        }
        return points.size();
    }
}
