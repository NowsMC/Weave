package space.nows.weave.core.internal.inject.modify;

import java.util.List;
import org.apache.bcel.Const;
import org.apache.bcel.generic.DUP;
import org.apache.bcel.generic.FieldInstruction;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.NEW;
import org.apache.bcel.generic.ReferenceType;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.inject.invoke.Construction;
import space.nows.weave.core.internal.target.Constants;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class ExpressionModifier {
    private ExpressionModifier() {
    }

    public static int apply(TargetContext target, Handler handler, Code code) {
        List<InstructionHandle> points = Points.find(target, code, handler.at(), handler.slice());
        for (InstructionHandle point : points) {
            Instruction instruction = code.instruction(point);
            InstructionHandle after = point;
            Type type;
            if (instruction instanceof NEW) {
                if (point.getNext() == null || !(point.getNext().getInstruction() instanceof DUP)) {
                    throw handler.error("the new object is discarded, so there is no value to modify");
                }
                type = ((NEW) instruction).getLoadClassType(target.pool);
                after = Construction.constructorCall(code, point, target.pool);
            } else if (instruction instanceof InvokeInstruction) {
                type = ((InvokeInstruction) instruction).getReturnType(target.pool);
            } else if (instruction.getOpcode() == Const.GETFIELD || instruction.getOpcode() == Const.GETSTATIC) {
                type = ((FieldInstruction) instruction).getFieldType(target.pool);
            } else {
                Object value = Constants.value(instruction, target.pool);
                if (value == null) {
                    throw handler.error("@ModifyExpressionValue needs a call, field read, NEW or CONSTANT"
                            + " (for FIELD, add access = At.Access.READ)");
                }
                type = Constants.type(value);
                Type declared = handler.method.getReturnType();
                if (type == null && declared instanceof ReferenceType) {
                    type = declared;
                }
            }
            if (type == null || type.equals(Type.VOID)) {
                throw handler.error("the expression has no value to modify");
            }
            Modifiers.checkUnary(handler, code, type);
            InstructionList block = new InstructionList();
            Modifiers.modify(target, handler, code, type, block);
            code.appendAfter(after, block);
        }
        return points.size();
    }
}
