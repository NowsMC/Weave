package space.nows.weave.core.internal.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ASTORE;
import org.apache.bcel.generic.BranchInstruction;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.GOTO;
import org.apache.bcel.generic.InstructionConst;
import org.apache.bcel.generic.InstructionFactory;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.InstructionTargeter;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.LocalVariableInstruction;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.target.TargetContext;

final class Inliner {
    private Inliner() {
    }

    static void inline(TargetContext target, Set<String> handlers, Set<String> dirty) {
        List<Method> bodies = new ArrayList<>();
        for (Method method : target.clazz.getMethods()) {
            if (handlers.contains(method.getName())) {
                bodies.add(method);
            }
        }
        for (Method method : target.clazz.getMethods()) {
            if (method.getCode() == null || handlers.contains(method.getName())) {
                continue;
            }
            MethodGen generated = new MethodGen(method, target.name, target.pool);
            boolean modified = false;
            for (InstructionHandle handle : generated.getInstructionList().getInstructionHandles()) {
                Method body = called(target, bodies, handle);
                if (body != null) {
                    expand(target, generated, handle, body);
                    modified = true;
                }
            }
            if (modified) {
                generated.removeLocalVariables();
                generated.removeCodeAttributes();
                generated.getInstructionList().setPositions();
                generated.setMaxStack();
                target.clazz.replaceMethod(method, generated.getMethod());
                dirty.add(method.getName() + method.getSignature());
            }
        }
        for (Method body : bodies) {
            target.clazz.removeMethod(body);
            dirty.remove(body.getName() + body.getSignature());
        }
    }

    private static Method called(TargetContext target, List<Method> bodies, InstructionHandle handle) {
        if (!(handle.getInstruction() instanceof InvokeInstruction)) {
            return null;
        }
        InvokeInstruction call = (InvokeInstruction) handle.getInstruction();
        for (Method body : bodies) {
            if (body.getName().equals(call.getMethodName(target.pool))
                    && call.getReferenceType(target.pool).toString().equals(target.name)) {
                return body;
            }
        }
        return null;
    }

    private static void expand(TargetContext target, MethodGen caller, InstructionHandle call, Method method) {
        MethodGen body = new MethodGen(method, target.name, target.pool);
        if (body.getExceptionHandlers().length > 0) {
            throw new WeaveException(target.name + ": a handler with try or synchronized blocks cannot be "
                    + "applied to a loaded class");
        }
        int base = caller.getMaxLocals();
        InstructionList code = body.getInstructionList().copy();
        InstructionHandle end = code.append(InstructionConst.NOP);
        for (InstructionHandle handle : code.getInstructionHandles()) {
            if (handle.getInstruction() instanceof LocalVariableInstruction) {
                LocalVariableInstruction local = (LocalVariableInstruction) handle.getInstruction();
                local.setIndex(local.getIndex() + base);
            } else if (handle.getInstruction() instanceof ReturnInstruction) {
                if (handle.getNext() == end) {
                    handle.setInstruction(InstructionConst.NOP);
                } else {
                    handle.setInstruction(new GOTO(end));
                }
            }
        }
        InstructionList prologue = new InstructionList();
        int slot = base;
        if (!body.isStatic()) {
            prologue.insert(new ASTORE(slot++));
        }
        for (Type type : body.getArgumentTypes()) {
            prologue.insert(InstructionFactory.createStore(type, slot));
            slot += type.getSize();
        }
        code.insert(prologue);
        caller.setMaxLocals(base + body.getMaxLocals());
        InstructionHandle start = caller.getInstructionList().insert(call, code);
        redirect(call, start);
        call.setInstruction(InstructionConst.NOP);
    }

    private static void redirect(InstructionHandle from, InstructionHandle to) {
        if (!from.hasTargeters()) {
            return;
        }
        for (InstructionTargeter targeter : from.getTargeters().clone()) {
            if (targeter instanceof BranchInstruction) {
                targeter.updateTarget(from, to);
            } else if (targeter instanceof CodeExceptionGen) {
                CodeExceptionGen handler = (CodeExceptionGen) targeter;
                if (handler.getStartPC() == from) {
                    handler.setStartPC(to);
                }
                if (handler.getHandlerPC() == from) {
                    handler.setHandlerPC(to);
                }
            }
        }
    }
}
