package space.nows.weave.core.internal.transform;

import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Constant;
import org.apache.bcel.classfile.ConstantClass;
import org.apache.bcel.classfile.ConstantInterfaceMethodref;
import org.apache.bcel.classfile.ConstantMethodHandle;
import org.apache.bcel.classfile.ConstantMethodref;
import org.apache.bcel.classfile.ConstantNameAndType;
import org.apache.bcel.classfile.ConstantUtf8;
import org.apache.bcel.classfile.Field;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.INVOKEINTERFACE;
import org.apache.bcel.generic.INVOKESPECIAL;
import org.apache.bcel.generic.INVOKEVIRTUAL;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.model.WeaveReader;
import space.nows.weave.core.internal.target.TargetContext;

final class InterfaceTargets {
    private InterfaceTargets() {
    }

    static void apply(TargetContext target, Map<String, byte[]> generated, Set<String> dirty) {
        ClassGen clazz = target.clazz;
        for (Field field : clazz.getFields()) {
            if (!field.isPublic()) {
                field.setAccessFlags(field.getAccessFlags() & ~(Const.ACC_PRIVATE | Const.ACC_PROTECTED)
                        | Const.ACC_PUBLIC);
            }
        }
        for (Method method : clazz.getMethods()) {
            if (!method.isPrivate() && !method.getName().startsWith("<")) {
                method.setAccessFlags(method.getAccessFlags() & ~Const.ACC_PROTECTED | Const.ACC_PUBLIC);
            }
        }
        Set<String> privates = privateMethods(clazz);
        dirty.addAll(adapt(clazz, target.name, privates));
        for (Map.Entry<String, byte[]> entry : generated.entrySet()) {
            try {
                ClassGen nested = new ClassGen(WeaveReader.parse(entry.getKey(), entry.getValue()));
                adapt(nested, target.name, privates);
                entry.setValue(nested.getJavaClass().getBytes());
            } catch (IOException e) {
                throw new WeaveException("Cannot adapt " + entry.getKey(), e);
            }
        }
    }

    private static Set<String> privateMethods(ClassGen clazz) {
        Set<String> result = new HashSet<>();
        for (Method method : clazz.getMethods()) {
            if (method.isPrivate()) {
                result.add(method.getName() + method.getSignature());
            }
        }
        return result;
    }

    private static Set<String> adapt(ClassGen clazz, String target, Set<String> privateMethods) {
        ConstantPoolGen pool = clazz.getConstantPool();
        String internal = target.replace('.', '/');
        for (int i = 1; i < pool.getSize(); i++) {
            Constant constant = pool.getConstant(i);
            if (constant instanceof ConstantMethodref) {
                ConstantMethodref reference = (ConstantMethodref) constant;
                ConstantClass owner = (ConstantClass) pool.getConstant(reference.getClassIndex());
                if (((ConstantUtf8) pool.getConstant(owner.getNameIndex())).getBytes().equals(internal)) {
                    pool.setConstant(i, new ConstantInterfaceMethodref(reference.getClassIndex(),
                            reference.getNameAndTypeIndex()));
                }
            }
        }
        adaptHandles(pool, privateMethods);
        Set<String> changed = new HashSet<>();
        for (Method method : clazz.getMethods()) {
            if (method.getCode() == null) {
                continue;
            }
            MethodGen generated = new MethodGen(method, clazz.getClassName(), pool);
            InstructionList code = generated.getInstructionList();
            boolean modified = false;
            for (InstructionHandle handle : code.getInstructionHandles()) {
                if (!(handle.getInstruction() instanceof INVOKEVIRTUAL)) {
                    continue;
                }
                INVOKEVIRTUAL call = (INVOKEVIRTUAL) handle.getInstruction();
                if (!call.getReferenceType(pool).toString().equals(target)) {
                    continue;
                }
                if (privateMethods.contains(call.getMethodName(pool) + call.getSignature(pool))) {
                    handle.setInstruction(new INVOKESPECIAL(call.getIndex()));
                } else {
                    int arguments = 1;
                    for (Type type : call.getArgumentTypes(pool)) {
                        arguments += type.getSize();
                    }
                    handle.setInstruction(new INVOKEINTERFACE(call.getIndex(), arguments));
                }
                modified = true;
            }
            if (modified) {
                code.setPositions();
                clazz.replaceMethod(method, generated.getMethod());
                changed.add(method.getName() + method.getSignature());
            }
        }
        return changed;
    }

    private static void adaptHandles(ConstantPoolGen pool, Set<String> privateMethods) {
        for (int i = 1; i < pool.getSize(); i++) {
            Constant constant = pool.getConstant(i);
            if (!(constant instanceof ConstantMethodHandle)) {
                continue;
            }
            ConstantMethodHandle handle = (ConstantMethodHandle) constant;
            Constant referenced = pool.getConstant(handle.getReferenceIndex());
            if (handle.getReferenceKind() != Const.REF_invokeVirtual
                    || !(referenced instanceof ConstantInterfaceMethodref)) {
                continue;
            }
            ConstantNameAndType type = (ConstantNameAndType) pool.getConstant(
                    ((ConstantInterfaceMethodref) referenced).getNameAndTypeIndex());
            String key = ((ConstantUtf8) pool.getConstant(type.getNameIndex())).getBytes()
                    + ((ConstantUtf8) pool.getConstant(type.getSignatureIndex())).getBytes();
            handle.setReferenceKind(privateMethods.contains(key) ? Const.REF_invokeSpecial
                    : Const.REF_invokeInterface);
        }
    }
}
