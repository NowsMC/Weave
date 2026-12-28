package space.nows.weave.core.internal.inject.invoke;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.bcel.Const;
import org.apache.bcel.generic.FieldInstruction;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.TargetContext;

final class Operands {
    final List<Type> consumed = new ArrayList<>();
    final Type produced;

    private Operands(TargetContext target, Handler handler, Instruction instruction, boolean construction) {
        if (construction) {
            InvokeInstruction call = (InvokeInstruction) instruction;
            consumed.addAll(Arrays.asList(call.getArgumentTypes(target.pool)));
            produced = (Type) call.getReferenceType(target.pool);
        } else if (instruction instanceof InvokeInstruction) {
            InvokeInstruction invoke = (InvokeInstruction) instruction;
            if (invoke.getMethodName(target.pool).equals(Const.CONSTRUCTOR_NAME)) {
                throw handler.error("replacing constructor calls is not supported");
            }
            if (invoke.getOpcode() != Const.INVOKESTATIC) {
                consumed.add((Type) invoke.getReferenceType(target.pool));
            }
            consumed.addAll(Arrays.asList(invoke.getArgumentTypes(target.pool)));
            produced = invoke.getReturnType(target.pool);
        } else {
            FieldInstruction field = (FieldInstruction) instruction;
            short opcode = field.getOpcode();
            if (opcode == Const.GETFIELD || opcode == Const.PUTFIELD) {
                consumed.add((Type) field.getReferenceType(target.pool));
            }
            boolean write = opcode == Const.PUTFIELD || opcode == Const.PUTSTATIC;
            if (write) {
                consumed.add(field.getFieldType(target.pool));
            }
            produced = write ? Type.VOID : field.getFieldType(target.pool);
        }
    }

    static Operands of(TargetContext target, Handler handler, Instruction instruction, boolean construction) {
        return new Operands(target, handler, instruction, construction);
    }
}
