package space.nows.weave.core.internal.merge;

import org.apache.bcel.classfile.ConstantValue;
import org.apache.bcel.classfile.Field;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.CPInstruction;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.FieldGen;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.internal.target.TargetContext;

final class MemberTransplanter {
    private final TargetContext target;

    MemberTransplanter(TargetContext target) {
        this.target = target;
    }

    MethodGen transplant(JavaClass source, Method method, String name, ConstantImporter importer) {
        ConstantPoolGen sourcePool =
                new ConstantPoolGen(source.getConstantPool());
        MethodGen copy = new MethodGen(method, source.getClassName(), sourcePool);
        copy.removeLocalVariables();
        copy.removeLineNumbers();
        copy.removeCodeAttributes();
        copy.removeAttributes();
        copy.removeAnnotationEntries();
        if (copy.getInstructionList() != null) {
            for (InstructionHandle handle : copy.getInstructionList()) {
                if (handle.getInstruction() instanceof CPInstruction) {
                    CPInstruction instruction = (CPInstruction) handle.getInstruction();
                    instruction.setIndex(importer.copy(instruction.getIndex()));
                }
            }
        }
        for (CodeExceptionGen handler : copy.getExceptionHandlers()) {
            if (handler.getCatchType() != null) {
                String caught = handler.getCatchType().getClassName().replace('.', '/');
                handler.setCatchType(new ObjectType(importer.remapClass(caught).replace('/', '.')));
            }
        }
        String descriptor = importer.remapDescriptor(method.getSignature());
        copy.setArgumentTypes(Type.getArgumentTypes(descriptor));
        copy.setReturnType(Type.getReturnType(descriptor));
        copy.setName(name);
        copy.setClassName(target.name);
        copy.setConstantPool(target.pool);
        return copy;
    }

    void addField(JavaClass source, Field field, String name, ConstantImporter importer) {
        Type type =
                Type.getType(importer.remapDescriptor(field.getSignature()));
        FieldGen copy = new FieldGen(field.getAccessFlags(), type, name, target.pool);
        if (field.getConstantValue() != null) {
            int index = importer.copy(field.getConstantValue().getConstantValueIndex());
            copy.addAttribute(new ConstantValue(
                    target.pool.addUtf8("ConstantValue"), 2, index, target.pool.getConstantPool()));
        }
        target.clazz.addField(copy.getField());
    }
}
