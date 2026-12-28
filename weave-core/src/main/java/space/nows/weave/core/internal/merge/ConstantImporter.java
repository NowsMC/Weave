package space.nows.weave.core.internal.merge;

import java.util.HashMap;
import java.util.Map;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.BootstrapMethod;
import org.apache.bcel.classfile.Constant;
import org.apache.bcel.classfile.ConstantCP;
import org.apache.bcel.classfile.ConstantClass;
import org.apache.bcel.classfile.ConstantDouble;
import org.apache.bcel.classfile.ConstantFloat;
import org.apache.bcel.classfile.ConstantInteger;
import org.apache.bcel.classfile.ConstantInvokeDynamic;
import org.apache.bcel.classfile.ConstantLong;
import org.apache.bcel.classfile.ConstantMethodHandle;
import org.apache.bcel.classfile.ConstantMethodType;
import org.apache.bcel.classfile.ConstantNameAndType;
import org.apache.bcel.classfile.ConstantPool;
import org.apache.bcel.classfile.ConstantString;
import org.apache.bcel.classfile.ConstantUtf8;
import org.apache.bcel.generic.ConstantPoolGen;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.BootstrapMethodTable;
import space.nows.weave.core.internal.bytecode.ClassNames;
import space.nows.weave.core.internal.bytecode.Pool;

final class ConstantImporter {
    private final ConstantPool from;
    private final ConstantPoolGen to;
    private final String weaveName;
    private final ClassNames names;
    private final Map<String, String> renames;
    private final BootstrapMethodTable bootstraps;
    private final BootstrapMethod[] sourceBootstraps;
    private final Map<Integer, Integer> imported = new HashMap<>();

    ConstantImporter(ConstantPool from, ConstantPoolGen to, String weaveName, ClassNames names,
                     Map<String, String> renames, BootstrapMethodTable bootstraps, BootstrapMethod[] sourceBootstraps) {
        this.from = from;
        this.to = to;
        this.weaveName = weaveName;
        this.names = names;
        this.renames = renames;
        this.bootstraps = bootstraps;
        this.sourceBootstraps = sourceBootstraps;
    }

    int copy(int index) {
        Integer known = imported.get(index);
        if (known == null) {
            known = create(from.getConstant(index));
            imported.put(index, known);
        }
        return known;
    }

    private int create(Constant constant) {
        switch (constant.getTag()) {
            case Const.CONSTANT_Utf8:
                return to.addUtf8(remapDescriptor(((ConstantUtf8) constant).getBytes()));
            case Const.CONSTANT_Integer:
                return to.addInteger(((ConstantInteger) constant).getBytes());
            case Const.CONSTANT_Float:
                return to.addFloat(((ConstantFloat) constant).getBytes());
            case Const.CONSTANT_Long:
                return to.addLong(((ConstantLong) constant).getBytes());
            case Const.CONSTANT_Double:
                return to.addDouble(((ConstantDouble) constant).getBytes());
            case Const.CONSTANT_String:
                return to.addString(utf8(((ConstantString) constant).getStringIndex()));
            case Const.CONSTANT_Class:
                return to.addClass(remapClass(utf8(((ConstantClass) constant).getNameIndex())));
            case Const.CONSTANT_Fieldref:
            case Const.CONSTANT_Methodref:
            case Const.CONSTANT_InterfaceMethodref:
                return member((ConstantCP) constant);
            case Const.CONSTANT_MethodType:
                return Pool.methodType(to, to.addUtf8(remapDescriptor(
                        utf8(((ConstantMethodType) constant).getDescriptorIndex()))));
            case Const.CONSTANT_MethodHandle: {
                ConstantMethodHandle handle = (ConstantMethodHandle) constant;
                return Pool.methodHandle(to, handle.getReferenceKind(), copy(handle.getReferenceIndex()));
            }
            case Const.CONSTANT_InvokeDynamic: {
                ConstantInvokeDynamic dynamic = (ConstantInvokeDynamic) constant;
                BootstrapMethod source = sourceBootstraps[dynamic.getBootstrapMethodAttrIndex()];
                int[] arguments = source.getBootstrapArguments().clone();
                for (int i = 0; i < arguments.length; i++) {
                    arguments[i] = copy(arguments[i]);
                }
                int bootstrap = bootstraps.add(copy(source.getBootstrapMethodRef()), arguments);
                ConstantNameAndType type = from.getConstant(dynamic.getNameAndTypeIndex());
                int nameAndType = to.addNameAndType(utf8(type.getNameIndex()),
                        remapDescriptor(utf8(type.getSignatureIndex())));
                return Pool.invokeDynamic(to, bootstrap, nameAndType);
            }
            default:
                throw new WeaveException("Unsupported constant (tag " + constant.getTag() + ") in weave " + weaveName);
        }
    }

    private int member(ConstantCP ref) {
        String owner = utf8(((ConstantClass) from.getConstant(ref.getClassIndex())).getNameIndex());
        ConstantNameAndType type = from.getConstant(ref.getNameAndTypeIndex());
        String name = utf8(type.getNameIndex());
        String descriptor = utf8(type.getSignatureIndex());
        if (owner.equals(weaveName)) {
            name = renames.getOrDefault(name + descriptor, name);
        }
        owner = remapClass(owner);
        descriptor = remapDescriptor(descriptor);
        switch (ref.getTag()) {
            case Const.CONSTANT_Fieldref:
                return to.addFieldref(owner, name, descriptor);
            case Const.CONSTANT_Methodref:
                return to.addMethodref(owner, name, descriptor);
            default:
                return to.addInterfaceMethodref(owner, name, descriptor);
        }
    }

    private String utf8(int index) {
        return ((ConstantUtf8) from.getConstant(index)).getBytes();
    }

    String remapClass(String name) {
        return names.internal(name);
    }

    String remapDescriptor(String descriptor) {
        return names.descriptor(descriptor);
    }
}
