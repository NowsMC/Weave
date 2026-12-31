package space.nows.weave.core.internal.bytecode;

import java.util.HashMap;
import java.util.Map;
import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.generic.BranchInstruction;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InstructionTargeter;
import org.apache.bcel.generic.LineNumberGen;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.Type;

public final class Code {
    public final MethodGen method;
    public final InstructionList instructions;

    public final InstructionHandle[] original;
    private final Map<InstructionHandle, InstructionHandle> tails = new HashMap<>();
    private final Map<InstructionHandle, Integer> offsets = new HashMap<>();
    private final Map<InstructionHandle, Instruction> before = new HashMap<>();
    private int nextLocal;

    public Code(MethodGen method) {
        this.method = method;
        this.instructions = method.getInstructionList();
        this.original = instructions.getInstructionHandles();
        this.nextLocal = method.getMaxLocals();
        instructions.setPositions();
        for (InstructionHandle handle : original) {
            offsets.put(handle, handle.getPosition());
            before.put(handle, handle.getInstruction());
        }
    }

    public Instruction instruction(InstructionHandle handle) {
        return before.get(handle);
    }

    public int offsetOf(InstructionHandle handle) {
        return offsets.get(handle);
    }

    public int newLocal(Type type) {
        int slot = nextLocal;
        nextLocal += type.getSize();
        method.setMaxLocals(nextLocal);
        return slot;
    }

    public void appendAfter(InstructionHandle point, InstructionList block) {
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

    public void insertBefore(InstructionHandle at, InstructionList block) {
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

    public static void removeDebugTables(MethodGen method) {
        method.removeLocalVariables();
        for (Attribute attribute : method.getCodeAttributes()) {
            method.removeCodeAttribute(attribute);
        }
    }
}
