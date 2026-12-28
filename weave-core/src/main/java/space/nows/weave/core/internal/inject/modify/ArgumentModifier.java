package space.nows.weave.core.internal.inject.modify;

import java.util.Arrays;
import java.util.List;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class ArgumentModifier {
    private ArgumentModifier() {
    }

    public static void apply(TargetContext target, Handler handler, Code code) {
        Annotations at = handler.annotation.nested("at");
        if (!at.enumName("value", "").equals("INVOKE")) {
            throw handler.error("@ModifyArg needs @At INVOKE");
        }
        List<InstructionHandle> points = Points.find(target, code, at);
        handler.checkRequired(points.size(), Points.describe(code, at, target.pool));
        for (InstructionHandle point : points) {
            InvokeInstruction invoke = (InvokeInstruction) point.getInstruction();
            Type[] arguments = invoke.getArgumentTypes(target.pool);
            int index = handler.annotation.integer("index", -1);
            if (index < 0 && arguments.length == 1) {
                index = 0;
            }
            if (index < 0 || index >= arguments.length) {
                throw handler.error("set index to one of the arguments " + Arrays.toString(arguments));
            }
            Modifiers.checkUnary(handler, code, arguments[index]);
            InstructionList block = new InstructionList();
            int[] slots = new int[arguments.length];
            for (int i = arguments.length - 1; i > index; i--) {
                slots[i] = code.newLocal(arguments[i]);
                block.append(InstructionFactory.createStore(arguments[i], slots[i]));
            }
            Modifiers.modify(target, handler, code, arguments[index], block);
            for (int i = index + 1; i < arguments.length; i++) {
                block.append(InstructionFactory.createLoad(arguments[i], slots[i]));
            }
            code.insertBefore(point, block);
        }
    }
}
