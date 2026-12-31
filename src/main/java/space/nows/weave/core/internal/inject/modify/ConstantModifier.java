package space.nows.weave.core.internal.inject.modify;

import java.util.ArrayList;
import java.util.List;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.Constants;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class ConstantModifier {
    private ConstantModifier() {
    }

    public static int apply(TargetContext target, Handler handler, Code code) {
        List<Object> wanted = wanted(handler);
        Object first = wanted.get(0);
        Type type = first instanceof Integer ? Type.INT : first instanceof Long ? Type.LONG
                : first instanceof Float ? Type.FLOAT : first instanceof Double ? Type.DOUBLE : Type.STRING;
        Modifiers.checkUnary(handler, code, type);
        List<InstructionHandle> points = new ArrayList<>();
        for (InstructionHandle handle : Points.within(target, code, handler.slice())) {
            if (wanted.contains(Constants.value(code.instruction(handle), target.pool))) {
                points.add(handle);
            }
        }
        points = Modifiers.ordinal(handler, points);
        for (InstructionHandle point : points) {
            InstructionList block = new InstructionList();
            Modifiers.modify(target, handler, code, type, block);
            code.appendAfter(point, block);
        }
        return points.size();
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
}
