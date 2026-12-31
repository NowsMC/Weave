package space.nows.weave.core.internal.inject.invoke;

import java.util.ArrayList;
import java.util.List;
import org.apache.bcel.Const;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.BranchHandle;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class ConditionApplier {
    private ConditionApplier() {
    }

    public static int apply(TargetContext target, Handler handler, Code code) {
        List<InstructionHandle> points = Points.find(target, code, handler.at(), handler.slice());
        for (InstructionHandle point : points) {
            Instruction instruction = code.instruction(point);
            boolean call = instruction instanceof InvokeInstruction
                    && !((InvokeInstruction) instruction).getMethodName(target.pool).equals(Const.CONSTRUCTOR_NAME)
                    && ((InvokeInstruction) instruction).getReturnType(target.pool).equals(Type.VOID);
            boolean write = instruction.getOpcode() == Const.PUTFIELD || instruction.getOpcode() == Const.PUTSTATIC;
            if (!call && !write) {
                throw handler.error("@WrapWithCondition needs a void method call or a field write");
            }
            apply(target, handler, code, point, Operands.of(target, handler, instruction, false).consumed);
        }
        return points.size();
    }

    private static void apply(TargetContext target, Handler handler, Code code, InstructionHandle point,
                              List<Type> consumed) {
        if (!handler.method.getReturnType().equals(Type.BOOLEAN)
                || !new ArrayList<>(java.util.Arrays.asList(handler.method.getArgumentTypes())).equals(consumed)) {
            throw handler.error("handler must be boolean " + consumed);
        }
        if (!handler.method.isStatic()
                && (code.method.isStatic() || code.method.getName().equals(Const.CONSTRUCTOR_NAME))) {
            throw handler.error("handler must be static in a static method or constructor");
        }
        InstructionList before = new InstructionList();
        int[] slots = new int[consumed.size()];
        for (int i = slots.length - 1; i >= 0; i--) {
            slots[i] = code.newLocal(consumed.get(i));
            before.append(InstructionFactory.createStore(consumed.get(i), slots[i]));
        }
        if (!handler.method.isStatic()) {
            before.append(new ALOAD(0));
        }
        load(before, consumed, slots);
        target.invokeMerged(before, handler.method, handler.mergedName);
        BranchHandle skip = before.append(InstructionFactory.createBranchInstruction(Const.IFEQ, null));
        load(before, consumed, slots);
        skip.setTarget(code.instructions.append(point, InstructionConst.NOP));
        code.insertBefore(point, before);
    }

    private static void load(InstructionList out, List<Type> types, int[] slots) {
        for (int i = 0; i < slots.length; i++) {
            out.append(InstructionFactory.createLoad(types.get(i), slots[i]));
        }
    }
}
