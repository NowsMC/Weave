package space.nows.weave.core.internal.merge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.BranchInstruction;
import org.apache.bcel.generic.GOTO;
import org.apache.bcel.generic.INVOKESPECIAL;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InstructionTargeter;
import org.apache.bcel.generic.LocalVariableInstruction;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.NEW;
import org.apache.bcel.generic.NOP;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.TargetLostException;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.target.TargetContext;

public final class Initializers {
    static final class Block {
        final InstructionList instructions;
        final int locals;

        Block(InstructionList instructions, int locals) {
            this.instructions = instructions;
            this.locals = locals;
        }
    }

    private Initializers() {
    }

    static void collect(WeaveClass weave, MethodGen constructor, List<Block> out) {
        if (constructor.getExceptionHandlers().length > 0) {
            throw new WeaveException(weave.name() + ": try blocks are not supported in weave initializers");
        }
        InstructionList code = constructor.getInstructionList();
        InstructionHandle[] all = code.getInstructionHandles();
        if (all.length < 3 || !(all[1].getInstruction() instanceof INVOKESPECIAL)) {
            throw new WeaveException(weave.name() + ": unexpected constructor shape");
        }
        replaceReturns(code);
        try {
            detach(all[0]);
            detach(all[1]);
            code.delete(all[0], all[1]);
        } catch (TargetLostException e) {
            throw new WeaveException(weave.name() + ": cannot extract initializers", e);
        }
        if (Arrays.stream(code.getInstructions()).anyMatch(instruction -> !(instruction instanceof NOP))) {
            out.add(new Block(code, constructor.getMaxLocals()));
        }
    }

    static void collectStatic(MethodGen initializer, List<Block> out) {
        if (initializer.getExceptionHandlers().length > 0) {
            throw new WeaveException("try blocks are not supported in weave static initializers");
        }
        InstructionList code = initializer.getInstructionList();
        replaceReturns(code);
        out.add(new Block(code, initializer.getMaxLocals()));
    }

    private static void replaceReturns(InstructionList code) {
        InstructionHandle end = code.append(InstructionConst.NOP);
        for (InstructionHandle handle : code.getInstructionHandles()) {
            if (handle.getInstruction() instanceof ReturnInstruction) {
                if (handle.getNext() == end) {
                    handle.setInstruction(InstructionConst.NOP);
                } else {
                    GOTO jump = new GOTO(end);
                    InstructionHandle added = code.append(handle, jump);
                    code.redirectBranches(handle, added);
                    detach(handle);
                    try {
                        code.delete(handle);
                    } catch (TargetLostException e) {
                        throw new WeaveException("cannot rewrite initializer return", e);
                    }
                }
            }
        }
    }

    private static void detach(InstructionHandle handle) {
        if (handle.hasTargeters()) {
            for (InstructionTargeter targeter : handle.getTargeters().clone()) {
                if (!(targeter instanceof BranchInstruction)) {
                    handle.removeTargeter(targeter);
                }
            }
        }
    }

    public static void apply(TargetContext target, List<Block> instanceBlocks, List<Block> staticBlocks,
                      Set<String> dirty) {
        if (!instanceBlocks.isEmpty()) {
            for (Method method : target.clazz.getMethods()) {
                if (method.getName().equals(Const.CONSTRUCTOR_NAME)) {
                    constructor(target, method, instanceBlocks, dirty);
                }
            }
        }
        if (!staticBlocks.isEmpty()) {
            staticInitializer(target, staticBlocks, dirty);
        }
    }

    private static void constructor(TargetContext target, Method method, List<Block> blocks, Set<String> dirty) {
        MethodGen generated = new MethodGen(method, target.name, target.pool);
        InstructionHandle call = superCall(target, generated.getInstructionList());
        if (call == null) {
            return;
        }
        InstructionList all = new InstructionList();
        for (Block block : blocks) {
            all.append(relocate(generated, block));
        }
        generated.getInstructionList().append(call, all);
        replace(target, method, generated, dirty);
    }

    private static InstructionHandle superCall(TargetContext target, InstructionList code) {
        int pending = 0;
        for (InstructionHandle handle : code) {
            Instruction instruction = handle.getInstruction();
            if (instruction instanceof NEW) {
                pending++;
            } else if (instruction instanceof INVOKESPECIAL
                    && ((INVOKESPECIAL) instruction).getMethodName(target.pool).equals(Const.CONSTRUCTOR_NAME)) {
                if (pending == 0) {
                    String owner = ((INVOKESPECIAL) instruction).getReferenceType(target.pool).toString();
                    return owner.equals(target.name) ? null : handle;
                }
                pending--;
            }
        }
        return null;
    }

    private static void staticInitializer(TargetContext target, List<Block> blocks, Set<String> dirty) {
        Method existing = null;
        for (Method method : target.clazz.getMethods()) {
            if (method.getName().equals(Const.STATIC_INITIALIZER_NAME)) {
                existing = method;
            }
        }
        MethodGen generated;
        if (existing == null) {
            InstructionList code = new InstructionList(InstructionConst.RETURN);
            generated = new MethodGen(Const.ACC_STATIC, Type.VOID, Type.NO_ARGS, new String[0],
                    Const.STATIC_INITIALIZER_NAME, target.name, code, target.pool);
            generated.setMaxLocals(0);
        } else {
            generated = new MethodGen(existing, target.name, target.pool);
        }
        InstructionList code = generated.getInstructionList();
        Code editor = new Code(generated);
        for (Block block : blocks) {
            InstructionList copy = relocate(generated, block);
            InstructionHandle last = null;
            for (InstructionHandle handle : editor.original) {
                if (handle.getInstruction() instanceof ReturnInstruction) {
                    last = handle;
                    editor.insertBefore(handle, copy.copy());
                }
            }
            if (last == null) {
                throw new WeaveException(target.name + ": static initializer never returns normally");
            }
        }
        code.setPositions();
        if (existing == null) {
            generated.setMaxStack();
            Method created = generated.getMethod();
            target.clazz.addMethod(created);
            dirty.add(created.getName() + created.getSignature());
        } else {
            replace(target, existing, generated, dirty);
        }
    }

    private static InstructionList relocate(MethodGen into, Block block) {
        InstructionList copy = block.instructions.copy();
        int base = into.getMaxLocals();
        for (InstructionHandle handle : copy) {
            Instruction instruction = handle.getInstruction();
            if (instruction instanceof LocalVariableInstruction) {
                LocalVariableInstruction local = (LocalVariableInstruction) instruction;
                boolean isThis = !into.isStatic() && local.getIndex() == 0;
                if (!isThis) {
                    int offset = into.isStatic() ? 0 : 1;
                    local.setIndex(base + local.getIndex() - offset);
                }
            }
        }
        into.setMaxLocals(base + block.locals);
        return copy;
    }

    private static void replace(TargetContext target, Method old, MethodGen generated, Set<String> dirty) {
        generated.removeLocalVariables();
        generated.removeCodeAttributes();
        generated.getInstructionList().setPositions();
        generated.setMaxStack();
        target.clazz.replaceMethod(old, generated.getMethod());
        dirty.add(old.getName() + old.getSignature());
    }
}
