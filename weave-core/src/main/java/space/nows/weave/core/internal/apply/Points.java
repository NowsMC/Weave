package space.nows.weave.core.internal.apply;

import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.INVOKESPECIAL;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.NEW;
import org.apache.bcel.generic.ReturnInstruction;
import space.nows.weave.core.internal.model.Annotations;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Points {
    private Points() {
    }

    static List<InstructionHandle> find(Code code, Annotations at, ConstantPoolGen pool) {
        String kind = at.enumName("value", "");
        List<InstructionHandle> found = new ArrayList<>();
        switch (kind) {
            case "HEAD":
                return Collections.singletonList(head(code, pool));
            case "RETURN":
            case "TAIL":
                for (InstructionHandle handle : code.original) {
                    if (handle.getInstruction() instanceof ReturnInstruction) {
                        found.add(handle);
                    }
                }
                if (kind.equals("TAIL") && found.size() > 1) {
                    found = Collections.singletonList(found.get(found.size() - 1));
                }
                break;
            default:
                throw new WeaveException("Unsupported injection point " + kind);
        }
        int ordinal = at.integer("ordinal", -1);
        if (ordinal < 0) {
            return found;
        }
        return ordinal < found.size() ? Collections.singletonList(found.get(ordinal)) : Collections.emptyList();
    }

    private static InstructionHandle head(Code code, ConstantPoolGen pool) {
        if (!code.method.getName().equals("<init>")) {
            return code.original[0];
        }
        int pending = 0;
        for (InstructionHandle handle : code.original) {
            Instruction instruction = handle.getInstruction();
            if (instruction instanceof NEW) {
                pending++;
            } else if (instruction instanceof INVOKESPECIAL
                    && ((INVOKESPECIAL) instruction).getMethodName(pool).equals("<init>")) {
                if (pending == 0 && handle.getNext() != null) {
                    return handle.getNext();
                }
                pending--;
            }
        }
        return code.original[0];
    }
}
