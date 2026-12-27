package space.nows.weave.core.internal.apply;

import org.apache.bcel.Const;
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
import space.nows.weave.core.internal.model.Annotations;

import java.util.Arrays;
import java.util.List;

final class InjectApplier {
    private static final String INFO = "space.nows.weave.callback.CallbackInfo";
    private static final String RETURNABLE = "space.nows.weave.callback.CallbackInfoReturnable";

    private InjectApplier() {
    }

    static void apply(TargetContext target, Handler handler, Code code) {
        Annotations at = handler.annotation.nested("at");
        boolean cancellable = handler.annotation.bool("cancellable");
        Type returnType = code.method.getReturnType();
        String callbackClass = returnType.equals(Type.VOID) ? INFO : RETURNABLE;
        boolean passArguments = checkSignature(handler, code, new ObjectType(callbackClass));

        List<InstructionHandle> points = Points.find(code, at, target.pool);
        handler.checkRequired(points.size(), Points.describe(code, at, target.pool));

        String kind = at.enumName("value", "");
        boolean after = at.enumName("shift", "BEFORE").equals("AFTER");
        for (InstructionHandle point : points) {
            boolean atReturn = point.getInstruction() instanceof ReturnInstruction;
            if (after && atReturn) {
                throw handler.error("cannot shift AFTER a return instruction");
            }
            InstructionList block = block(target, handler, code, callbackClass, cancellable,
                    passArguments, atReturn && !returnType.equals(Type.VOID));
            if (kind.equals("HEAD")) {
                code.instructions.insert(point, block);
            } else if (after) {
                code.instructions.append(point, block);
            } else {
                code.insertBefore(point, block);
            }
        }
    }

    private static boolean checkSignature(Handler handler, Code code, Type callback) {
        Type[] parameters = handler.method.getArgumentTypes();
        Type[] arguments = code.method.getArgumentTypes();
        Type[] full = Arrays.copyOf(arguments, arguments.length + 1);
        full[arguments.length] = callback;
        boolean passArguments = Arrays.equals(parameters, full);
        if (!handler.method.getReturnType().equals(Type.VOID)
                || (!passArguments && !Arrays.equals(parameters, new Type[] {callback}))) {
            throw handler.error("handler must be void and take " + Arrays.toString(full)
                    + " or just [" + callback + "]");
        }
        handler.checkStatic(code.method.isStatic());
        return passArguments;
    }

    private static InstructionList block(TargetContext target, Handler handler, Code code, String callbackClass,
                                         boolean cancellable, boolean passArguments, boolean holdsValue) {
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

        if (!code.method.isStatic()) {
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
