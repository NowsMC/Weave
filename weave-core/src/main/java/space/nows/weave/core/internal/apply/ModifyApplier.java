package space.nows.weave.core.internal.apply;

import org.apache.bcel.Const;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.ConstantPushInstruction;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.LDC;
import org.apache.bcel.generic.LDC2_W;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.model.Annotations;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class ModifyApplier {
    private ModifyApplier() {
    }

    static void argument(TargetContext target, Handler handler, Code code) {
        Annotations at = handler.annotation.nested("at");
        if (!at.enumName("value", "").equals("INVOKE")) {
            throw handler.error("@ModifyArg needs @At INVOKE");
        }
        List<InstructionHandle> points = Points.find(code, at, target.pool);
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
            checkUnary(handler, code, arguments[index]);
            InstructionList block = new InstructionList();
            int[] slots = new int[arguments.length];
            for (int i = arguments.length - 1; i > index; i--) {
                slots[i] = code.newLocal(arguments[i]);
                block.append(InstructionFactory.createStore(arguments[i], slots[i]));
            }
            modify(target, handler, code, arguments[index], block);
            for (int i = index + 1; i < arguments.length; i++) {
                block.append(InstructionFactory.createLoad(arguments[i], slots[i]));
            }
            code.insertBefore(point, block);
        }
    }

    static void returnValue(TargetContext target, Handler handler, Code code) {
        Type type = code.method.getReturnType();
        if (type.equals(Type.VOID)) {
            throw handler.error("the target method returns nothing");
        }
        checkUnary(handler, code, type);
        List<InstructionHandle> points = new ArrayList<>();
        for (InstructionHandle handle : code.original) {
            if (handle.getInstruction() instanceof ReturnInstruction) {
                points.add(handle);
            }
        }
        points = ordinal(handler, points);
        handler.checkRequired(points.size());
        for (InstructionHandle point : points) {
            InstructionList block = new InstructionList();
            modify(target, handler, code, type, block);
            code.insertBefore(point, block);
        }
    }

    static void constant(TargetContext target, Handler handler, Code code) {
        List<Object> wanted = wanted(handler);
        Object first = wanted.get(0);
        Type type = first instanceof Integer ? Type.INT : first instanceof Long ? Type.LONG
                : first instanceof Float ? Type.FLOAT : first instanceof Double ? Type.DOUBLE : Type.STRING;
        checkUnary(handler, code, type);
        List<InstructionHandle> points = new ArrayList<>();
        for (InstructionHandle handle : code.original) {
            if (wanted.contains(value(handle.getInstruction(), target.pool))) {
                points.add(handle);
            }
        }
        points = ordinal(handler, points);
        handler.checkRequired(points.size());
        for (InstructionHandle point : points) {
            InstructionList block = new InstructionList();
            modify(target, handler, code, type, block);
            code.appendAfter(point, block);
        }
    }

    private static List<Object> wanted(Handler handler) {
        List<Object> result = new ArrayList<>();
        int kinds = 0;
        for (String key : new String[] {"intValue", "longValue", "floatValue", "doubleValue", "stringValue"}) {
            List<String> values = handler.annotation.strings(key);
            if (values.isEmpty()) {
                continue;
            }
            kinds++;
            for (String value : values) {
                switch (key) {
                    case "intValue": result.add(Integer.valueOf(value)); break;
                    case "longValue": result.add(Long.valueOf(value)); break;
                    case "floatValue": result.add(Float.valueOf(value)); break;
                    case "doubleValue": result.add(Double.valueOf(value)); break;
                    default: result.add(value);
                }
            }
        }
        if (kinds != 1) {
            throw handler.error("set exactly one kind of constant value");
        }
        return result;
    }

    private static Object value(Instruction instruction, ConstantPoolGen pool) {
        if (instruction instanceof LDC) {
            return ((LDC) instruction).getValue(pool);
        }
        if (instruction instanceof LDC2_W) {
            return ((LDC2_W) instruction).getValue(pool);
        }
        if (!(instruction instanceof ConstantPushInstruction)) {
            return null;
        }
        Number number = ((ConstantPushInstruction) instruction).getValue();
        short opcode = instruction.getOpcode();
        if (opcode == Const.LCONST_0 || opcode == Const.LCONST_1) {
            return number.longValue();
        }
        if (opcode >= Const.FCONST_0 && opcode <= Const.FCONST_2) {
            return number.floatValue();
        }
        if (opcode == Const.DCONST_0 || opcode == Const.DCONST_1) {
            return number.doubleValue();
        }
        return number.intValue();
    }

    private static List<InstructionHandle> ordinal(Handler handler, List<InstructionHandle> points) {
        int ordinal = handler.annotation.integer("ordinal", -1);
        if (ordinal < 0) {
            return points;
        }
        return ordinal < points.size() ? Collections.singletonList(points.get(ordinal)) : Collections.emptyList();
    }

    private static void checkUnary(Handler handler, Code code, Type type) {
        if (!handler.method.getReturnType().equals(type)
                || !Arrays.equals(handler.method.getArgumentTypes(), new Type[] {type})) {
            throw handler.error("handler must be " + type + " (" + type + ")");
        }
        if (!handler.method.isStatic()
                && (code.method.isStatic() || code.method.getName().equals(Const.CONSTRUCTOR_NAME))) {
            throw handler.error("handler must be static in a static method or constructor");
        }
    }

    private static void modify(TargetContext target, Handler handler, Code code, Type type, InstructionList out) {
        if (!handler.method.isStatic()) {
            int slot = code.newLocal(type);
            out.append(InstructionFactory.createStore(type, slot));
            out.append(new ALOAD(0));
            out.append(InstructionFactory.createLoad(type, slot));
        }
        target.invokeMerged(out, handler.method, handler.mergedName);
    }
}
