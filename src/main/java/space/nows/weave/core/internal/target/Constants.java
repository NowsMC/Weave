package space.nows.weave.core.internal.target;

import org.apache.bcel.Const;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.ConstantPushInstruction;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.LDC;
import org.apache.bcel.generic.LDC2_W;
import org.apache.bcel.generic.Type;

public final class Constants {
    static final Object NULL = new Object();

    private Constants() {
    }

    public static Object value(Instruction instruction, ConstantPoolGen pool) {
        if (instruction instanceof LDC) {
            return ((LDC) instruction).getValue(pool);
        }
        if (instruction instanceof LDC2_W) {
            return ((LDC2_W) instruction).getValue(pool);
        }
        short opcode = instruction.getOpcode();
        if (opcode == Const.ACONST_NULL) {
            return NULL;
        }
        if (!(instruction instanceof ConstantPushInstruction)) {
            return null;
        }
        Number number = ((ConstantPushInstruction) instruction).getValue();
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

    public static Type type(Object value) {
        if (value == NULL) {
            return null;
        }
        if (value instanceof Integer) {
            return Type.INT;
        }
        if (value instanceof Long) {
            return Type.LONG;
        }
        if (value instanceof Float) {
            return Type.FLOAT;
        }
        if (value instanceof Double) {
            return Type.DOUBLE;
        }
        return value instanceof String ? Type.STRING : Type.CLASS;
    }

    static boolean matches(Object value, String target, Selectors selectors) {
        if (value == null) {
            return false;
        }
        if (target.isEmpty()) {
            return true;
        }
        if (target.equals("null")) {
            return value == NULL;
        }
        int equals = target.indexOf('=');
        String kind = equals < 0 ? "" : target.substring(0, equals);
        String text = target.substring(equals + 1);
        switch (kind) {
            case "int":
                return value.equals(Integer.valueOf(text));
            case "long":
                return value.equals(Long.valueOf(text));
            case "float":
                return value.equals(Float.valueOf(text));
            case "double":
                return value.equals(Double.valueOf(text));
            case "string":
                return value.equals(text);
            case "class":
                return value instanceof Type && value.toString().equals(selectors.className(text));
            default:
                throw new space.nows.weave.core.WeaveException("Unknown CONSTANT target '" + target
                        + "'; use int=, long=, float=, double=, string=, class= or null");
        }
    }
}
