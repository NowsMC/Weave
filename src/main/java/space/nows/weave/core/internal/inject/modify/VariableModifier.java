package space.nows.weave.core.internal.inject.modify;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.IINC;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.LoadInstruction;
import org.apache.bcel.generic.LocalVariableInstruction;
import org.apache.bcel.generic.StoreInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.inject.LocalCapture;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class VariableModifier {
    private VariableModifier() {
    }

    public static int apply(TargetContext target, Handler handler, Code code, Method original) {
        Type[] parameters = handler.method.getArgumentTypes();
        if (parameters.length != 1) {
            throw handler.error("handler must take and return the variable");
        }
        Type type = parameters[0];
        Modifiers.checkUnary(handler, code, type);
        Annotations at = handler.at();
        String kind = at.enumName("value", "");
        LocalCapture capture = new LocalCapture(type, handler.annotation);
        boolean store = kind.equals("STORE");
        boolean access = store || kind.equals("LOAD");
        Map<InstructionHandle, Integer> slots = new LinkedHashMap<>();
        if (access) {
            WeaveException rejected = null;
            List<InstructionHandle> range = Points.within(target, code, handler.slice());
            for (int i = 0; i < code.original.length; i++) {
                if (!range.contains(code.original[i])) {
                    continue;
                }
                Instruction instruction = code.instruction(code.original[i]);
                boolean matches = store ? instruction instanceof StoreInstruction || instruction instanceof IINC
                        : instruction instanceof LoadInstruction;
                if (!matches) {
                    continue;
                }
                InstructionHandle state = code.original[store && i + 1 < code.original.length ? i + 1 : i];
                int index = ((LocalVariableInstruction) instruction).getIndex();
                try {
                    if (capture.slot(target, handler, code, original, state) == index) {
                        slots.put(code.original[i], index);
                    }
                } catch (WeaveException e) {
                    rejected = e;
                }
            }
            if (slots.isEmpty() && rejected != null && handler.annotation.integer("require", 1) > 0) {
                throw rejected;
            }
        } else {
            for (InstructionHandle point : Points.find(target, code, at, handler.slice())) {
                slots.put(point, capture.slot(target, handler, code, original, point));
            }
        }
        List<InstructionHandle> points = new ArrayList<>(slots.keySet());
        if (access) {
            points = Modifiers.ordinal(at.integer("ordinal", -1), points);
        }
        for (InstructionHandle point : points) {
            InstructionList block = new InstructionList();
            block.append(InstructionFactory.createLoad(type, slots.get(point)));
            Modifiers.modify(target, handler, code, type, block);
            block.append(InstructionFactory.createStore(type, slots.get(point)));
            if (store) {
                code.appendAfter(point, block);
            } else if (kind.equals("HEAD")) {
                code.instructions.insert(point, block);
            } else {
                code.insertBefore(point, block);
            }
        }
        return points.size();
    }
}
