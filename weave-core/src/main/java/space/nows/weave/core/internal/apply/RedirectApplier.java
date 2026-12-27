package space.nows.weave.core.internal.apply;

import org.apache.bcel.Const;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.FieldInstruction;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.model.Annotations;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

final class RedirectApplier {
    private RedirectApplier() {
    }

    static void apply(TargetContext target, Handler handler, Code code, Set<InstructionHandle> taken) {
        Annotations at = handler.annotation.nested("at");
        String kind = at.enumName("value", "");
        if (!kind.equals("INVOKE") && !kind.equals("FIELD")) {
            throw handler.error("@Redirect needs @At INVOKE or FIELD");
        }
        List<InstructionHandle> points = Points.find(code, at, target.pool);
        handler.checkRequired(points.size(), Points.describe(code, at, target.pool));

        if (code.method.isStatic() && !handler.method.isStatic()) {
            throw handler.error("handler must be static because the target method is");
        }
        if (!handler.method.isStatic() && code.method.getName().equals(Const.CONSTRUCTOR_NAME)) {
            throw handler.error("use a static handler when redirecting inside a constructor");
        }

        for (InstructionHandle point : points) {
            if (!taken.add(point)) {
                throw handler.error("another @Redirect already replaced this instruction");
            }
            redirect(target, handler, code, point);
        }
    }

    private static void redirect(TargetContext target, Handler handler, Code code, InstructionHandle point) {
        Instruction instruction = point.getInstruction();
        List<Type> consumed = new ArrayList<>();
        Type produced;
        if (instruction instanceof InvokeInstruction) {
            InvokeInstruction invoke = (InvokeInstruction) instruction;
            if (invoke.getMethodName(target.pool).equals(Const.CONSTRUCTOR_NAME)) {
                throw handler.error("redirecting constructor calls is not supported");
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

        if (!Arrays.equals(handler.method.getArgumentTypes(), consumed.toArray(new Type[0]))
                || !handler.method.getReturnType().equals(produced)) {
            throw handler.error("handler must be " + produced + " (" + consumed + ")");
        }

        InstructionList call = new InstructionList();
        target.invokeMerged(call, handler.method, handler.mergedName);
        if (handler.method.isStatic()) {
            point.setInstruction(call.getStart().getInstruction());
            return;
        }

        InstructionList before = new InstructionList();
        int[] slots = new int[consumed.size()];
        for (int i = consumed.size() - 1; i >= 0; i--) {
            slots[i] = code.newLocal(consumed.get(i));
            before.append(InstructionFactory.createStore(consumed.get(i), slots[i]));
        }
        before.append(new ALOAD(0));
        for (int i = 0; i < slots.length; i++) {
            before.append(InstructionFactory.createLoad(consumed.get(i), slots[i]));
        }
        point.setInstruction(call.getStart().getInstruction());
        code.insertBefore(point, before);
    }
}
