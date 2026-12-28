package space.nows.weave.core.internal.merge;

import java.util.Arrays;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Field;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.FieldGen;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.target.TargetContext;

final class Accessors {
    private Accessors() {
    }

    static void apply(TargetContext target, WeaveClass weave, JavaClass source, Set<String> dirty) {
        for (Method method : source.getMethods()) {
            Annotations accessor = Annotations.find(method.getAnnotationEntries(), "Accessor");
            Annotations invoker = Annotations.find(method.getAnnotationEntries(), "Invoker");
            String where = weave.name() + "." + method.getName();
            if (!method.isAbstract() || (accessor == null) == (invoker == null)) {
                throw new WeaveException(where + ": every method of an interface weave must be abstract "
                        + "and have exactly one of @Accessor or @Invoker");
            }
            for (Method existing : target.clazz.getMethods()) {
                if (existing.getName().equals(method.getName())
                        && existing.getSignature().equals(method.getSignature())) {
                    throw new WeaveException(where + " already exists in " + target.name);
                }
            }
            InstructionList code = new InstructionList();
            Type[] parameters = Type.getArgumentTypes(method.getSignature());
            Type result = Type.getReturnType(method.getSignature());
            if (accessor != null) {
                field(target, accessor, where, method.getName(), parameters, result, code);
            } else {
                invoke(target, invoker, where, method, parameters, result, code);
            }
            code.append(InstructionFactory.createReturn(result));
            MethodGen generated = new MethodGen(Const.ACC_PUBLIC | Const.ACC_SYNTHETIC, result, parameters, null,
                    method.getName(), target.name, code, target.pool);
            generated.setMaxLocals();
            generated.setMaxStack();
            Method created = generated.getMethod();
            target.clazz.addMethod(created);
            dirty.add(created.getName() + created.getSignature());
        }
        target.clazz.addInterface(weave.name());
    }

    private static void field(TargetContext target, Annotations accessor, String where, String method,
                              Type[] parameters, Type result, InstructionList code) {
        boolean setter = parameters.length == 1 && result.equals(Type.VOID);
        if (!setter && (parameters.length != 0 || result.equals(Type.VOID))) {
            throw new WeaveException(where + ": @Accessor must be a getter or a single-argument setter");
        }
        String name = accessor.string("value", "");
        if (name.isEmpty()) {
            name = derive(where, method, "get", "set", "is");
        }
        Type type = setter ? parameters[0] : result;
        name = target.selectors.memberName(name, type.getSignature());
        Field field = null;
        for (Field candidate : target.clazz.getFields()) {
            if (candidate.getName().equals(name) && candidate.getSignature().equals(type.getSignature())) {
                field = candidate;
            }
        }
        if (field == null) {
            throw new WeaveException(where + ": " + target.name + " has no field " + name + ":" + type.getSignature()
                    + "; fields: " + Arrays.toString(target.clazz.getFields()));
        }
        boolean isStatic = field.isStatic();
        if (setter && field.isFinal()) {
            if (!accessor.bool("mutable")) {
                throw new WeaveException(where + ": field " + name + " is final; set mutable = true");
            }
            FieldGen changed = new FieldGen(field, target.pool);
            changed.setAccessFlags(field.getAccessFlags() & ~Const.ACC_FINAL);
            target.clazz.replaceField(field, changed.getField());
        }
        if (!isStatic) {
            code.append(new ALOAD(0));
        }
        if (setter) {
            code.append(InstructionFactory.createLoad(type, 1));
        }
        short opcode = setter ? (isStatic ? Const.PUTSTATIC : Const.PUTFIELD)
                : (isStatic ? Const.GETSTATIC : Const.GETFIELD);
        code.append(target.factory.createFieldAccess(target.name, name, type, opcode));
    }

    private static void invoke(TargetContext target, Annotations invoker, String where, Method method,
                               Type[] parameters, Type result, InstructionList code) {
        String name = invoker.string("value", "");
        if (name.isEmpty()) {
            name = derive(where, method.getName(), "call", "invoke");
        }
        name = target.selectors.memberName(name, method.getSignature());
        Method found = null;
        for (Method candidate : target.clazz.getMethods()) {
            if (candidate.getName().equals(name) && candidate.getSignature().equals(method.getSignature())) {
                found = candidate;
            }
        }
        if (found == null || name.startsWith("<")) {
            throw new WeaveException(where + ": " + target.name + " has no method " + name + method.getSignature());
        }
        short opcode = Const.INVOKESTATIC;
        if (!found.isStatic()) {
            code.append(new ALOAD(0));
            opcode = found.isPrivate() ? Const.INVOKESPECIAL : Const.INVOKEVIRTUAL;
        }
        int slot = 1;
        for (Type parameter : parameters) {
            code.append(InstructionFactory.createLoad(parameter, slot));
            slot += parameter.getSize();
        }
        code.append(target.factory.createInvoke(target.name, name, result, parameters, opcode));
    }

    private static String derive(String where, String method, String... prefixes) {
        for (String prefix : prefixes) {
            if (method.length() > prefix.length() && method.startsWith(prefix)) {
                return Character.toLowerCase(method.charAt(prefix.length())) + method.substring(prefix.length() + 1);
            }
        }
        throw new WeaveException(where + ": name the target member in the annotation value");
    }
}
