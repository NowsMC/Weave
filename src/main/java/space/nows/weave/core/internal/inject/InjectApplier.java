package space.nows.weave.core.internal.inject;

import java.util.Arrays;
import java.util.List;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.BranchHandle;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.Boxing;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

final class InjectApplier {
    private static final String INFO = "space.nows.weave.callback.CallbackInfo";
    private static final String RETURNABLE = "space.nows.weave.callback.CallbackInfoReturnable";

    private InjectApplier() {
    }

    static int apply(TargetContext target, Handler handler, Code code, Method original) {
        Annotations at = handler.at();
        boolean cancellable = handler.annotation.bool("cancellable");
        Type returnType = code.method.getReturnType();
        String callbackClass = returnType.equals(Type.VOID) ? INFO : RETURNABLE;
        List<LocalCapture> captures = LocalCapture.of(handler.method);
        boolean passArguments = checkSignature(handler, code, new ObjectType(callbackClass), captures.size());

        List<InstructionHandle> points = Points.find(target, code, at, handler.slice());

        String kind = at.enumName("value", "");
        boolean after = at.enumName("shift", "BEFORE").equals("AFTER");
        boolean by = at.enumName("shift", "BEFORE").equals("BY");
        for (InstructionHandle found : points) {
            InstructionHandle point = by ? shift(handler, code, found, at.integer("by", 0)) : found;
            boolean atReturn = point.getInstruction() instanceof ReturnInstruction;
            if (after && atReturn) {
                throw handler.error("cannot shift AFTER a return instruction");
            }
            InstructionHandle state = point;
            if (after) {
                int next = Arrays.asList(code.original).indexOf(point) + 1;
                state = code.original[Math.min(next, code.original.length - 1)];
            }
            int[] slots = new int[captures.size()];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = captures.get(i).slot(target, handler, code, original, state);
            }
            InstructionList block = block(target, handler, code, callbackClass, cancellable,
                    passArguments, atReturn && !returnType.equals(Type.VOID), captures, slots);
            if (kind.equals("HEAD") && !by) {
                code.instructions.insert(point, block);
            } else if (after) {
                code.appendAfter(point, block);
            } else {
                code.insertBefore(point, block);
            }
        }
        return points.size();
    }

    private static InstructionHandle shift(Handler handler, Code code, InstructionHandle point, int by) {
        int index = Arrays.asList(code.original).indexOf(point) + by;
        if (index < 0 || index >= code.original.length) {
            throw handler.error("shifting by " + by + " leaves the method");
        }
        return code.original[index];
    }

    private static boolean checkSignature(Handler handler, Code code, Type callback, int captured) {
        Type[] declared = handler.method.getArgumentTypes();
        Type[] parameters = Arrays.copyOf(declared, declared.length - captured);
        Type[] arguments = code.method.getArgumentTypes();
        Type[] full = Arrays.copyOf(arguments, arguments.length + 1);
        full[arguments.length] = callback;
        if (parameters.length > 0 && parameters[parameters.length - 1].equals(new ObjectType(INFO))) {
            full[arguments.length] = parameters[parameters.length - 1];
        }
        boolean passArguments = Arrays.equals(parameters, full);
        if (!handler.method.getReturnType().equals(Type.VOID)
                || (!passArguments && !Arrays.equals(parameters, new Type[] {full[arguments.length]}))) {
            throw handler.error("handler must be void and take " + Arrays.toString(full)
                    + " or just [" + callback + "]");
        }
        if (code.method.isStatic()) {
            handler.checkStatic(true);
        }
        return passArguments;
    }

    private static InstructionList block(TargetContext target, Handler handler, Code code, String callbackClass,
                                         boolean cancellable, boolean passArguments, boolean holdsValue,
                                         List<LocalCapture> captures, int[] slots) {
        InstructionFactory factory = target.factory;
        Type returnType = code.method.getReturnType();
        InstructionList out = new InstructionList();

        int value = -1;
        if (holdsValue) {
            value = code.newLocal(returnType);
            out.append(InstructionFactory.createStore(returnType, value));
        }

        out.append(factory.createNew(callbackClass));
        out.append(InstructionConst.DUP);
        out.append(factory.createConstant(code.method.getName()));
        out.append(factory.createConstant(cancellable ? 1 : 0));
        Type[] constructor = {Type.STRING, Type.BOOLEAN};
        if (holdsValue) {
            out.append(InstructionFactory.createLoad(returnType, value));
            Boxing.box(out, factory, returnType);
            constructor = new Type[] {Type.STRING, Type.BOOLEAN, Type.OBJECT};
        }
        out.append(factory.createInvoke(callbackClass, Const.CONSTRUCTOR_NAME, Type.VOID, constructor,
                Const.INVOKESPECIAL));
        int callback = code.newLocal(Type.OBJECT);
        out.append(InstructionFactory.createStore(Type.OBJECT, callback));

        if (!handler.method.isStatic()) {
            out.append(new ALOAD(0));
        }
        if (passArguments) {
            int slot = code.method.isStatic() ? 0 : 1;
            for (Type argument : code.method.getArgumentTypes()) {
                out.append(InstructionFactory.createLoad(argument, slot));
                slot += argument.getSize();
            }
        }
        out.append(new ALOAD(callback));
        for (int i = 0; i < slots.length; i++) {
            out.append(InstructionFactory.createLoad(captures.get(i).type, slots[i]));
        }
        target.invokeMerged(out, handler.method, handler.mergedName);

        if (cancellable) {
            out.append(new ALOAD(callback));
            out.append(factory.createInvoke(callbackClass, "isCancelled", Type.BOOLEAN, Type.NO_ARGS,
                    Const.INVOKEVIRTUAL));
            BranchHandle skip = out.append(InstructionFactory.createBranchInstruction(Const.IFEQ, null));
            if (!returnType.equals(Type.VOID)) {
                out.append(new ALOAD(callback));
                out.append(factory.createInvoke(callbackClass, "getReturnValue", Type.OBJECT, Type.NO_ARGS,
                        Const.INVOKEVIRTUAL));
                Boxing.unbox(out, factory, returnType);
            }
            out.append(InstructionFactory.createReturn(returnType));

            skip.setTarget(out.append(InstructionConst.NOP));
        }
        if (holdsValue) {
            out.append(InstructionFactory.createLoad(returnType, value));
        }
        if (target.pool.getSize() > 0xFFFF) {
            throw new WeaveException("Constant pool overflow in " + target.name);
        }
        return out;
    }
}
