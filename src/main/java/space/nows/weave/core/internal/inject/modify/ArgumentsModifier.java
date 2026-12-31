package space.nows.weave.core.internal.inject.modify;

import java.util.Arrays;
import java.util.List;
import org.apache.bcel.Const;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.ANEWARRAY;
import org.apache.bcel.generic.ASTORE;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Boxing;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class ArgumentsModifier {
    private static final String ARGS = "space.nows.weave.callback.Args";

    private ArgumentsModifier() {
    }

    public static int apply(TargetContext target, Handler handler, Code code) {
        if (!handler.at().enumName("value", "").equals("INVOKE")) {
            throw handler.error("@ModifyArgs needs @At INVOKE");
        }
        if (!handler.method.getReturnType().equals(Type.VOID)
                || !Arrays.equals(handler.method.getArgumentTypes(), new Type[] {new ObjectType(ARGS)})) {
            throw handler.error("handler must be void and take " + ARGS);
        }
        if (!handler.method.isStatic()
                && (code.method.isStatic() || code.method.getName().equals(Const.CONSTRUCTOR_NAME))) {
            throw handler.error("handler must be static in a static method or constructor");
        }
        List<InstructionHandle> points = Points.find(target, code, handler.at(), handler.slice());
        for (InstructionHandle point : points) {
            Type[] types = ((InvokeInstruction) code.instruction(point)).getArgumentTypes(target.pool);
            if (types.length == 0) {
                throw handler.error("the call has no arguments");
            }
            code.insertBefore(point, block(target, handler, code, types));
        }
        return points.size();
    }

    private static InstructionList block(TargetContext target, Handler handler, Code code, Type[] types) {
        InstructionFactory factory = target.factory;
        InstructionList out = new InstructionList();
        int[] slots = new int[types.length];
        for (int i = types.length - 1; i >= 0; i--) {
            slots[i] = code.newLocal(types[i]);
            out.append(InstructionFactory.createStore(types[i], slots[i]));
        }
        int array = code.newLocal(Type.OBJECT);
        out.append(factory.createConstant(types.length));
        out.append(new ANEWARRAY(target.pool.addClass(Type.OBJECT)));
        out.append(new ASTORE(array));
        for (int i = 0; i < types.length; i++) {
            out.append(new ALOAD(array));
            out.append(factory.createConstant(i));
            out.append(InstructionFactory.createLoad(types[i], slots[i]));
            Boxing.box(out, factory, types[i]);
            out.append(InstructionConst.AASTORE);
        }
        if (!handler.method.isStatic()) {
            out.append(new ALOAD(0));
        }
        out.append(factory.createNew(ARGS));
        out.append(InstructionConst.DUP);
        out.append(new ALOAD(array));
        out.append(factory.createInvoke(ARGS, Const.CONSTRUCTOR_NAME, Type.VOID,
                new Type[] {Type.getType(Object[].class)}, Const.INVOKESPECIAL));
        target.invokeMerged(out, handler.method, handler.mergedName);
        for (int i = 0; i < types.length; i++) {
            out.append(new ALOAD(array));
            out.append(factory.createConstant(i));
            out.append(InstructionConst.AALOAD);
            Boxing.unbox(out, factory, types[i]);
        }
        return out;
    }
}
