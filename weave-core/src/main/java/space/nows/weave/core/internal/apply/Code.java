package space.nows.weave.core.internal.apply;

import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.generic.BranchInstruction;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InstructionTargeter;
import org.apache.bcel.generic.LineNumberGen;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.Type;

import java.util.HashMap;
import java.util.Map;

final class Code {
    final MethodGen method;
    final InstructionList instructions;

    final InstructionHandle[] original;
    private final Map<InstructionHandle, InstructionHandle> tails = new HashMap<>();
    private final Map<InstructionHandle, Integer> offsets = new HashMap<>();
    private int nextLocal;

    Code(MethodGen method) {
        this.method = method;
        this.instructions = method.getInstructionList();
        this.original = instructions.getInstructionHandles();
        this.nextLocal = method.getMaxLocals();
        instructions.setPositions();
        for (InstructionHandle handle : original) {
            offsets.put(handle, handle.getPosition());
        }
    }

    int offsetOf(InstructionHandle handle) {
        return offsets.get(handle);
    }

    int newLocal(Type type) {
        int slot = nextLocal;
        nextLocal += type.getSize();
        method.setMaxLocals(nextLocal);
        return slot;
    }

    void appendAfter(InstructionHandle point, InstructionList block) {
        InstructionHandle last = tails.getOrDefault(point, point);
        InstructionHandle end = block.getEnd();
        InstructionTargeter[] targeters = last.hasTargeters() ? last.getTargeters().clone() : new InstructionTargeter[0];
        instructions.append(last, block);
        for (InstructionTargeter targeter : targeters) {
            if (targeter instanceof CodeExceptionGen && ((CodeExceptionGen) targeter).getEndPC() == last) {
                ((CodeExceptionGen) targeter).setEndPC(end);
            }
        }
        tails.put(point, end);
    }

    void insertBefore(InstructionHandle at, InstructionList block) {
        InstructionTargeter[] targeters = at.hasTargeters() ? at.getTargeters().clone() : new InstructionTargeter[0];
        InstructionHandle start = instructions.insert(at, block);
        for (InstructionTargeter targeter : targeters) {
            if (targeter instanceof BranchInstruction || targeter instanceof LineNumberGen) {
                targeter.updateTarget(at, start);
            } else if (targeter instanceof CodeExceptionGen) {
                CodeExceptionGen handler = (CodeExceptionGen) targeter;
                if (handler.getHandlerPC() == at) {
                    handler.setHandlerPC(start);
                }
            }
        }
    }

    static void removeDebugTables(MethodGen method) {
        method.removeLocalVariables();
        for (Attribute attribute : method.getCodeAttributes()) {
            method.removeCodeAttribute(attribute);
        }
    }
}
