package space.nows.weave.core.internal.inject.invoke;

import java.util.Arrays;
import org.apache.bcel.Const;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.DUP;
import org.apache.bcel.generic.INVOKESPECIAL;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.NEW;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;

public final class Construction {
    private Construction() {
    }

    public static InstructionHandle constructorCall(Code code, InstructionHandle allocation, ConstantPoolGen pool) {
        int pending = 0;
        for (int i = Arrays.asList(code.original).indexOf(allocation) + 1; i < code.original.length; i++) {
            Instruction instruction = code.original[i].getInstruction();
            if (instruction instanceof NEW) {
                pending++;
            } else if (instruction instanceof INVOKESPECIAL
                    && ((INVOKESPECIAL) instruction).getMethodName(pool).equals(Const.CONSTRUCTOR_NAME)) {
                if (pending == 0) {
                    return code.original[i];
                }
                pending--;
            }
        }
        throw new WeaveException("No constructor call follows an allocation in " + code.method.getName());
    }

    static InstructionHandle duplicate(Handler handler, InstructionHandle allocation) {
        InstructionHandle next = allocation.getNext();
        if (next == null || !(next.getInstruction() instanceof DUP)) {
            throw handler.error("unsupported allocation shape");
        }
        return next;
    }
}
