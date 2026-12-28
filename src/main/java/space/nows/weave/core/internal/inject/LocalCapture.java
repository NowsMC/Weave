package space.nows.weave.core.internal.inject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.bcel.classfile.AnnotationEntry;
import org.apache.bcel.classfile.LocalVariable;
import org.apache.bcel.classfile.LocalVariableTable;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.classfile.ParameterAnnotationEntry;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.frame.FrameComputer;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.target.TargetContext;

public final class LocalCapture {
    final Type type;
    private final Annotations annotation;

    public LocalCapture(Type type, Annotations annotation) {
        this.type = type;
        this.annotation = annotation;
    }

    static List<LocalCapture> of(Method handler) {
        Type[] parameters = Type.getArgumentTypes(handler.getSignature());
        ParameterAnnotationEntry[] entries = handler.getParameterAnnotationEntries();
        List<LocalCapture> result = new ArrayList<>();
        for (int i = 0; i < entries.length && i < parameters.length; i++) {
            AnnotationEntry[] annotations = entries[i].getAnnotationEntries();
            Annotations local = Annotations.find(annotations, "Local");
            if (local != null) {
                result.add(new LocalCapture(parameters[i], local));
            }
        }
        return result;
    }

    public int slot(TargetContext target, Handler handler, Code code, Method original, InstructionHandle point) {
        String[] locals = FrameComputer.localsBefore(code.method, target.clazz, target.types, point);
        if (locals == null) {
            throw handler.error("cannot capture a local in unreachable code");
        }
        String name = annotation.string("name", "");
        if (!name.isEmpty()) {
            return named(handler, code, original, point, name, locals);
        }
        String wanted = FrameComputer.frameType(type);
        List<Integer> candidates = new ArrayList<>();
        for (int i = code.method.isStatic() ? 0 : 1; i < original.getCode().getMaxLocals(); i++) {
            if (i < locals.length && compatible(wanted, locals[i])) {
                candidates.add(i);
            }
        }
        int index = annotation.integer("index", -1);
        if (index >= 0) {
            if (index < locals.length && compatible(wanted, locals[index])) {
                return index;
            }
            throw handler.error("local slot " + index + " does not hold " + type + " here");
        }
        int ordinal = annotation.integer("ordinal", -1);
        if (ordinal >= 0 && ordinal < candidates.size()) {
            return candidates.get(ordinal);
        }
        if (ordinal < 0 && candidates.size() == 1) {
            return candidates.get(0);
        }
        throw handler.error("cannot pick a local of type " + type + "; matching slots: " + candidates
                + ", types by slot: " + Arrays.toString(locals));
    }

    private int named(Handler handler, Code code, Method original, InstructionHandle point, String name,
                      String[] locals) {
        LocalVariableTable table = original.getLocalVariableTable();
        if (table == null) {
            throw handler.error("the target has no local variable names; use index or ordinal");
        }
        int offset = code.offsetOf(point);
        for (LocalVariable variable : table.getLocalVariableTable()) {
            if (variable.getName().equals(name) && offset >= variable.getStartPC()
                    && offset < variable.getStartPC() + variable.getLength()) {
                int slot = variable.getIndex();
                boolean exact = type.equals(Type.OBJECT) && variable.getSignature().startsWith("L")
                        || variable.getSignature().equals(type.getSignature());
                if (!exact || slot >= locals.length) {
                    throw handler.error("local " + name + " has type " + variable.getSignature());
                }
                return slot;
            }
        }
        throw handler.error("no local named " + name + " is in scope here");
    }

    private static boolean compatible(String wanted, String actual) {
        return wanted.equals(actual) || wanted.equals("Ljava/lang/Object") && actual.startsWith("L");
    }
}
