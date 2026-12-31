package space.nows.weave.core.internal.target;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.FieldInstruction;
import org.apache.bcel.generic.INVOKESPECIAL;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.NEW;
import org.apache.bcel.generic.ReturnInstruction;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.invoke.Construction;
import space.nows.weave.core.internal.model.Annotations;

public final class Points {
    private Points() {
    }

    public static List<InstructionHandle> within(TargetContext target, Code code, Annotations slice) {
        List<InstructionHandle> all = Arrays.asList(code.original);
        if (slice == null) {
            return all;
        }
        int from = 0;
        int to = all.size() - 1;
        Annotations bound = slice.nested("from");
        if (bound != null) {
            from = all.indexOf(bound(target, code, bound, "from"));
        }
        bound = slice.nested("to");
        if (bound != null) {
            to = all.indexOf(bound(target, code, bound, "to"));
        }
        if (from > to) {
            throw new WeaveException("@Slice of " + code.method.getName() + " ends before it starts");
        }
        return all.subList(from, to + 1);
    }

    private static InstructionHandle bound(TargetContext target, Code code, Annotations at, String side) {
        List<InstructionHandle> found = find(target, code, at, null);
        if (found.isEmpty()) {
            throw new WeaveException("@Slice " + side + " matches nothing in " + target.name + "."
                    + code.method.getName() + describe(target, code, at));
        }
        return found.get(0);
    }

    public static List<InstructionHandle> find(TargetContext target, Code code, Annotations at, Annotations slice) {
        ConstantPoolGen pool = target.pool;
        String kind = at.enumName("value", "");
        List<InstructionHandle> found = new ArrayList<>();
        switch (kind) {
            case "HEAD":
                return Collections.singletonList(head(code, pool));
            case "RETURN":
            case "TAIL":
                for (InstructionHandle handle : within(target, code, slice)) {
                    if (code.instruction(handle) instanceof ReturnInstruction) {
                        found.add(handle);
                    }
                }
                if (kind.equals("TAIL") && found.size() > 1) {
                    found = Collections.singletonList(found.get(found.size() - 1));
                }
                break;
            case "NEW":
                found = allocations(target, code, within(target, code, slice), at.string("target", ""));
                break;
            case "CONSTANT":
                for (InstructionHandle handle : within(target, code, slice)) {
                    if (Constants.matches(Constants.value(code.instruction(handle), pool),
                            at.string("target", ""), target.selectors)) {
                        found.add(handle);
                    }
                }
                break;
            default:
                List<MemberSelector> selectors = target.selectors.parse(at.string("target", ""));
                String access = at.enumName("access", "ANY");
                for (InstructionHandle handle : within(target, code, slice)) {
                    if (accesses(code.instruction(handle), access) && selectors.stream()
                            .anyMatch(selector -> matches(code.instruction(handle), kind, selector, pool))) {
                        found.add(handle);
                    }
                }
        }
        int ordinal = at.integer("ordinal", -1);
        if (ordinal < 0) {
            return found;
        }
        return ordinal < found.size() ? Collections.singletonList(found.get(ordinal)) : Collections.emptyList();
    }

    private static List<InstructionHandle> allocations(TargetContext target, Code code,
                                                      List<InstructionHandle> range, String text) {
        int paren = text.indexOf('(');
        String type = target.selectors.className(paren < 0 ? text : text.substring(0, paren));
        String descriptor = paren < 0 ? null : target.selectors.descriptor(text.substring(paren));
        List<InstructionHandle> found = new ArrayList<>();
        for (InstructionHandle handle : range) {
            Instruction instruction = code.instruction(handle);
            if (!(instruction instanceof NEW)
                    || !((NEW) instruction).getLoadClassType(target.pool).getClassName().equals(type)) {
                continue;
            }
            if (descriptor != null) {
                InstructionHandle call = Construction.constructorCall(code, handle, target.pool);
                String actual = ((INVOKESPECIAL) call.getInstruction()).getSignature(target.pool);
                if (!actual.startsWith(descriptor)) {
                    continue;
                }
            }
            found.add(handle);
        }
        return found;
    }

    public static String describe(TargetContext target, Code code, Annotations at) {
        ConstantPoolGen pool = target.pool;
        String kind = at.enumName("value", "");
        Set<String> found = new LinkedHashSet<>();
        for (InstructionHandle handle : code.original) {
            Instruction instruction = code.instruction(handle);
            if (kind.equals("CONSTANT") && Constants.value(instruction, pool) != null) {
                Object value = Constants.value(instruction, pool);
                found.add(value == Constants.NULL ? "null" : String.valueOf(value));
            } else if (kind.equals("NEW") && instruction instanceof NEW) {
                found.add(((NEW) instruction).getLoadClassType(pool).getClassName());
            } else if (kind.equals("INVOKE") && instruction instanceof InvokeInstruction
                    && instruction.getOpcode() != Const.INVOKEDYNAMIC) {
                InvokeInstruction invoke = (InvokeInstruction) instruction;
                found.add(invoke.getReferenceType(pool) + "." + invoke.getMethodName(pool) + invoke.getSignature(pool));
            } else if (kind.equals("FIELD") && instruction instanceof FieldInstruction) {
                FieldInstruction field = (FieldInstruction) instruction;
                found.add(field.getReferenceType(pool) + "." + field.getFieldName(pool) + ":"
                        + field.getSignature(pool));
            }
        }
        return found.isEmpty() ? "" : "; " + kind + " candidates: " + String.join(", ", found);
    }

    private static boolean matches(Instruction instruction, String kind, MemberSelector selector,
                                   ConstantPoolGen pool) {
        if (kind.equals("INVOKE") && instruction instanceof InvokeInstruction
                && instruction.getOpcode() != Const.INVOKEDYNAMIC) {
            InvokeInstruction invoke = (InvokeInstruction) instruction;
            return selector.matches(invoke.getReferenceType(pool).toString(),
                    invoke.getMethodName(pool), invoke.getSignature(pool));
        }
        if (kind.equals("FIELD") && instruction instanceof FieldInstruction) {
            FieldInstruction field = (FieldInstruction) instruction;
            return selector.matches(field.getReferenceType(pool).toString(),
                    field.getFieldName(pool), field.getSignature(pool));
        }
        return false;
    }

    private static boolean accesses(Instruction instruction, String access) {
        if (access.equals("ANY")) {
            return true;
        }
        short opcode = instruction.getOpcode();
        return access.equals("READ") ? opcode == Const.GETFIELD || opcode == Const.GETSTATIC
                : opcode == Const.PUTFIELD || opcode == Const.PUTSTATIC;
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
