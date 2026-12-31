package space.nows.weave.core.internal.inject.invoke;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.classfile.ExceptionTable;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ALOAD;
import org.apache.bcel.generic.ArrayType;
import org.apache.bcel.generic.FieldInstruction;
import org.apache.bcel.generic.INVOKEDYNAMIC;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.NEW;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.bytecode.BootstrapMethodTable;
import space.nows.weave.core.internal.bytecode.Boxing;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.bytecode.Pool;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.target.TargetContext;

public final class WrapApplier {
    private static final String OPERATION = "space.nows.weave.callback.Operation";
    private static final String OPERATION_INTERNAL = "space/nows/weave/callback/Operation";
    private static final Type ARRAY = new ArrayType(Type.OBJECT, 1);

    private final TargetContext target;
    private final BootstrapMethodTable bootstraps;
    private final Set<String> dirty;
    private final IntSupplier ids;

    public WrapApplier(TargetContext target, BootstrapMethodTable bootstraps, Set<String> dirty, IntSupplier ids) {
        this.target = target;
        this.bootstraps = bootstraps;
        this.dirty = dirty;
        this.ids = ids;
    }

    public void wrap(Code code, InstructionHandle point, List<Handler> handlers) {
        Handler first = handlers.get(0);
        Instruction allocation = null;
        if (point.getInstruction() instanceof NEW) {
            allocation = point.getInstruction();
            InstructionHandle call = Construction.constructorCall(code, point, target.pool);
            Construction.duplicate(first, point).setInstruction(InstructionConst.NOP);
            point.setInstruction(InstructionConst.NOP);
            point = call;
        }
        Instruction instruction = point.getInstruction();
        Operands operands = Operands.of(target, first, instruction, allocation != null);
        check(first, code, instruction, allocation != null);
        boolean capture = !code.method.isStatic() && !code.method.getName().equals(Const.CONSTRUCTOR_NAME);
        for (Handler handler : handlers) {
            List<Type> expected = new ArrayList<>(operands.consumed);
            expected.add(new ObjectType(OPERATION));
            if (!handler.method.getReturnType().equals(operands.produced)
                    || !Arrays.equals(handler.method.getArgumentTypes(), expected.toArray(new Type[0]))) {
                throw handler.error("handler must be " + operands.produced + " " + expected);
            }
            if (!handler.method.isStatic() && !capture) {
                throw handler.error("handler must be static in a static method or constructor");
            }
        }

        String next = original(allocation, instruction, operands, capture);
        for (int i = handlers.size() - 1; i > 0; i--) {
            next = link(handlers.get(i), operands.consumed, operands.produced, next, capture);
        }

        InstructionList block = new InstructionList();
        int[] slots = new int[operands.consumed.size()];
        for (int i = slots.length - 1; i >= 0; i--) {
            slots[i] = code.newLocal(operands.consumed.get(i));
            block.append(InstructionFactory.createStore(operands.consumed.get(i), slots[i]));
        }
        if (!first.method.isStatic()) {
            block.append(new ALOAD(0));
        }
        for (int i = 0; i < slots.length; i++) {
            block.append(InstructionFactory.createLoad(operands.consumed.get(i), slots[i]));
        }
        operation(block, next, capture);
        target.invokeMerged(block, first.method, first.mergedName);
        code.insertBefore(point, block);
        point.setInstruction(InstructionConst.NOP);
    }

    public void wrapMethod(Method method, List<Handler> handlers) {
        Handler first = handlers.get(0);
        if (method.getName().startsWith("<")) {
            throw first.error("@WrapMethod cannot wrap constructors or static initializers");
        }
        if (target.clazz.getMajor() < Const.MAJOR_1_8) {
            throw first.error("@WrapMethod needs a target compiled for Java 8 or newer");
        }
        boolean capture = !method.isStatic();
        Type produced = Type.getReturnType(method.getSignature());
        List<Type> arguments = Arrays.asList(Type.getArgumentTypes(method.getSignature()));
        List<Type> expected = new ArrayList<>(arguments);
        expected.add(new ObjectType(OPERATION));
        for (Handler handler : handlers) {
            if (!handler.method.getReturnType().equals(produced)
                    || !Arrays.equals(handler.method.getArgumentTypes(), expected.toArray(new Type[0]))) {
                throw handler.error("handler must be " + produced + " " + expected);
            }
            if (!handler.method.isStatic() && !capture) {
                throw handler.error("handler must be static because the target method is");
            }
        }

        String movedName = target.uniqueName(method.getName());
        int nameIndex = target.pool.addUtf8(movedName);
        Method moved = method.copy(target.pool.getConstantPool());
        moved.setNameIndex(nameIndex);
        moved.setAccessFlags(method.getAccessFlags()
                & (Const.ACC_STATIC | Const.ACC_SYNCHRONIZED | Const.ACC_STRICT)
                | Const.ACC_PRIVATE | Const.ACC_SYNTHETIC);
        moved.setAttributes(Arrays.stream(method.getAttributes())
                .filter(attribute -> attribute instanceof org.apache.bcel.classfile.Code
                        || attribute instanceof ExceptionTable)
                .toArray(Attribute[]::new));
        target.clazz.addMethod(moved);
        dirty.add(movedName + method.getSignature());

        InstructionList body = new InstructionList();
        if (capture) {
            body.append(new ALOAD(0));
        }
        unpack(body, arguments, capture ? 1 : 0);
        target.invokeMerged(body, moved, movedName);
        String next = bridge(body, produced, capture);
        for (int i = handlers.size() - 1; i > 0; i--) {
            next = link(handlers.get(i), arguments, produced, next, capture);
        }

        InstructionList code = new InstructionList();
        if (!first.method.isStatic()) {
            code.append(new ALOAD(0));
        }
        int slot = capture ? 1 : 0;
        for (Type argument : arguments) {
            code.append(InstructionFactory.createLoad(argument, slot));
            slot += argument.getSize();
        }
        operation(code, next, capture);
        target.invokeMerged(code, first.method, first.mergedName);
        code.append(InstructionFactory.createReturn(produced));

        MethodGen outer = new MethodGen(method, target.name, target.pool);
        outer.removeLocalVariables();
        outer.removeLineNumbers();
        outer.removeExceptionHandlers();
        outer.removeCodeAttributes();
        outer.setInstructionList(code);
        outer.setAccessFlags(method.getAccessFlags() & ~Const.ACC_SYNCHRONIZED);
        outer.setMaxLocals(slot);
        outer.setMaxStack();
        target.clazz.replaceMethod(method, outer.getMethod());
        dirty.add(method.getName() + method.getSignature());
    }

    private void check(Handler handler, Code code, Instruction instruction, boolean construction) {
        if (target.clazz.getMajor() < Const.MAJOR_1_8) {
            throw handler.error("@Wrap needs a target compiled for Java 8 or newer");
        }
        if (!construction && instruction.getOpcode() == Const.INVOKESPECIAL && !((InvokeInstruction) instruction)
                .getReferenceType(target.pool).toString().equals(target.name)) {
            throw handler.error("super calls cannot be wrapped");
        }
        boolean write = instruction.getOpcode() == Const.PUTFIELD || instruction.getOpcode() == Const.PUTSTATIC;
        if (write && code.method.getName().startsWith("<")) {
            String name = ((FieldInstruction) instruction).getFieldName(target.pool);
            for (org.apache.bcel.classfile.Field field : target.clazz.getFields()) {
                if (field.getName().equals(name) && field.isFinal()) {
                    throw handler.error("final field writes cannot be wrapped");
                }
            }
        }
    }

    private String original(Instruction allocation, Instruction instruction, Operands operands, boolean capture) {
        InstructionList body = new InstructionList();
        if (allocation != null) {
            body.append(allocation.copy());
            body.append(InstructionConst.DUP);
        }
        unpack(body, operands.consumed, capture ? 1 : 0);
        body.append(instruction.copy());
        return bridge(body, operands.produced, capture);
    }

    private String link(Handler handler, List<Type> consumed, Type produced, String next, boolean capture) {
        InstructionList body = new InstructionList();
        if (!handler.method.isStatic()) {
            body.append(new ALOAD(0));
        }
        unpack(body, consumed, capture ? 1 : 0);
        operation(body, next, capture);
        target.invokeMerged(body, handler.method, handler.mergedName);
        return bridge(body, produced, capture);
    }

    private void unpack(InstructionList out, List<Type> types, int arraySlot) {
        for (int i = 0; i < types.size(); i++) {
            out.append(new ALOAD(arraySlot));
            out.append(target.factory.createConstant(i));
            out.append(InstructionConst.AALOAD);
            Boxing.unbox(out, target.factory, types.get(i));
        }
    }

    private String bridge(InstructionList body, Type produced, boolean capture) {
        if (produced.equals(Type.VOID)) {
            body.append(InstructionConst.ACONST_NULL);
        } else {
            Boxing.box(body, target.factory, produced);
        }
        body.append(InstructionConst.ARETURN);
        String name = "weave$operation$" + ids.getAsInt();
        Type[] parameters = capture ? new Type[] {new ObjectType(target.name), ARRAY} : new Type[] {ARRAY};
        MethodGen method = new MethodGen(Const.ACC_PRIVATE | Const.ACC_STATIC | Const.ACC_SYNTHETIC, Type.OBJECT,
                parameters, null, name, target.name, body, target.pool);
        method.setMaxLocals();
        method.setMaxStack();
        Method created = method.getMethod();
        target.clazz.addMethod(created);
        dirty.add(created.getName() + created.getSignature());
        return name;
    }

    private void operation(InstructionList out, String bridge, boolean capture) {
        String owner = target.name.replace('.', '/');
        String erased = "([Ljava/lang/Object;)Ljava/lang/Object;";
        String captured = capture ? "L" + owner + ";" : "";
        int metafactory = Pool.methodHandle(target.pool, Const.REF_invokeStatic, target.pool.addMethodref(
                "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                        + "Ljava/lang/invoke/CallSite;"));
        int shape = Pool.methodType(target.pool, target.pool.addUtf8(erased));
        int implementation = Pool.methodHandle(target.pool, Const.REF_invokeStatic, target.pool.addMethodref(
                owner, bridge, "(" + captured + "[Ljava/lang/Object;)Ljava/lang/Object;"));
        int bootstrap = bootstraps.add(metafactory, new int[] {shape, implementation, shape});
        int site = target.pool.addNameAndType("call", "(" + captured + ")L" + OPERATION_INTERNAL + ";");
        int index = Pool.invokeDynamic(target.pool, bootstrap, site);
        if (capture) {
            out.append(new ALOAD(0));
        }
        out.append(new INVOKEDYNAMIC(index));
    }
}
