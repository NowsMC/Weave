package space.nows.weave.core.internal.inject.invoke;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class RedirectApplier {
    private RedirectApplier() {
    }

    public static void apply(TargetContext target, Handler handler, Code code, Set<InstructionHandle> taken) {
        Annotations at = handler.annotation.nested("at");
        String kind = at.enumName("value", "");
        if (!kind.equals("INVOKE") && !kind.equals("FIELD") && !kind.equals("NEW")) {
            throw handler.error("@Redirect needs @At INVOKE, FIELD or NEW");
        }
        List<InstructionHandle> points = Points.find(target, code, at);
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
            if (kind.equals("NEW")) {
                InstructionHandle call = Construction.constructorCall(code, point, target.pool);
                Construction.duplicate(handler, point).setInstruction(InstructionConst.NOP);
                point.setInstruction(InstructionConst.NOP);
                redirect(target, handler, code, call, true);
            } else {
                redirect(target, handler, code, point, false);
            }
        }
    }

    private static void redirect(TargetContext target, Handler handler, Code code, InstructionHandle point,
                                 boolean construction) {
        Operands operands = Operands.of(target, handler, point.getInstruction(), construction);
        List<Type> consumed = operands.consumed;
        Type produced = operands.produced;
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
