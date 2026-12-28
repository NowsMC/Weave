package space.nows.weave.core.internal.mapping;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.bcel.classfile.BootstrapMethod;
import org.apache.bcel.classfile.Constant;
import org.apache.bcel.classfile.ConstantCP;
import org.apache.bcel.classfile.ConstantClass;
import org.apache.bcel.classfile.ConstantFieldref;
import org.apache.bcel.classfile.ConstantInterfaceMethodref;
import org.apache.bcel.classfile.ConstantInvokeDynamic;
import org.apache.bcel.classfile.ConstantMethodType;
import org.apache.bcel.classfile.ConstantMethodref;
import org.apache.bcel.classfile.ConstantNameAndType;
import org.apache.bcel.classfile.ConstantUtf8;
import org.apache.bcel.classfile.Field;
import org.apache.bcel.classfile.FieldOrMethod;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ConstantPoolGen;
import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Mappings;
import space.nows.weave.core.internal.bytecode.BootstrapMethodTable;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.model.WeaveReader;

public final class Remapper {
    private final Mappings mappings;
    private final ClassSource lookup;
    private final String weave;
    private final String target;
    private final Map<String, Map<String, String>> declared = new HashMap<>();

    public Remapper(Mappings mappings, ClassSource lookup, String weave, String target) {
        this.mappings = mappings;
        this.lookup = lookup;
        this.weave = weave.replace('.', '/');
        this.target = mappings.namedClass(target.replace('.', '/'));
    }

    public Mappings mappings() {
        return mappings;
    }

    public String namedTarget() {
        return target;
    }

    public ClassSource family() {
        return name -> {
            byte[] bytes = lookup.find(name);
            return bytes != null && isFamily(name.replace('.', '/')) ? remap(name, bytes) : bytes;
        };
    }

    private boolean isFamily(String name) {
        return name.equals(weave) || name.startsWith(weave + "$");
    }

    public String member(String owner, String name, String descriptor) throws IOException {
        String mapped = mappings.runtimeMember(owner, name, descriptor);
        if (mapped != null) {
            return mapped;
        }
        for (String parent : parents(owner)) {
            String inherited = member(parent, name, descriptor);
            if (!inherited.equals(name)) {
                return inherited;
            }
        }
        return name;
    }

    public Map<String, String> overloads(String owner, String name) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        for (String descriptor : mappings.descriptors(owner, name)) {
            result.put(descriptor, mappings.runtimeMember(owner, name, descriptor));
        }
        for (String parent : parents(owner)) {
            overloads(parent, name).forEach(result::putIfAbsent);
        }
        return result;
    }

    private List<String> parents(String owner) throws IOException {
        boolean family = isFamily(owner);
        String located = family ? owner : mappings.runtimeClass(owner);
        byte[] bytes = lookup.find(located.replace('/', '.'));
        List<String> result = new ArrayList<>();
        if (bytes == null) {
            return result;
        }
        JavaClass parsed = WeaveReader.parse(located, bytes);
        List<String> names = new ArrayList<>(Arrays.asList(parsed.getInterfaceNames()));
        if (parsed.getSuperclassNameIndex() != 0) {
            names.add(0, parsed.getSuperclassName());
        }
        for (String name : names) {
            String internal = name.replace('.', '/');
            if (!internal.equals(owner)) {
                result.add(family ? internal : mappings.namedClass(internal));
            }
        }
        return result;
    }

    private Map<String, String> declared(String owner) throws IOException {
        Map<String, String> result = declared.get(owner);
        if (result != null) {
            return result;
        }
        result = new HashMap<>();
        declared.put(owner, result);
        byte[] bytes = lookup.find(owner.replace('/', '.'));
        if (bytes == null) {
            return result;
        }
        JavaClass parsed = WeaveReader.parse(owner, bytes);
        for (Field field : parsed.getFields()) {
            result.put(field.getName() + field.getSignature(), owner.equals(weave) && has(field, "Shadow")
                    ? member(target, field.getName(), field.getSignature()) : field.getName());
        }
        for (Method method : parsed.getMethods()) {
            result.put(method.getName() + method.getSignature(), declaredName(owner, parsed, method));
        }
        return result;
    }

    private String declaredName(String owner, JavaClass parsed, Method method) throws IOException {
        String name = method.getName();
        String descriptor = method.getSignature();
        if (name.startsWith("<")) {
            return name;
        }
        boolean root = owner.equals(weave);
        if (root && (has(method, "Shadow") || has(method, "Overwrite"))) {
            return member(target, name, descriptor);
        }
        if (method.isPrivate() || method.isStatic() || root && has(method, "Unique")) {
            return name;
        }
        for (Handler.Kind kind : Handler.Kind.values()) {
            if (root && has(method, kind.annotation)) {
                return name;
            }
        }
        List<String> parents = parents(owner);
        if (root) {
            parents.add(target);
        }
        for (String parent : parents) {
            String mapped = member(parent, name, descriptor);
            if (!mapped.equals(name)) {
                return mapped;
            }
        }
        return name;
    }

    private static boolean has(FieldOrMethod member, String annotation) {
        return Annotations.find(member.getAnnotationEntries(), annotation) != null;
    }

    private byte[] remap(String className, byte[] bytes) throws IOException {
        JavaClass clazz = WeaveReader.parse(className, bytes);
        if (clazz.isInterface() && className.replace('.', '/').equals(weave)) {
            return bytes;
        }
        Map<String, String> own = declared(className.replace('.', '/'));
        ConstantPoolGen pool = new ConstantPoolGen(clazz.getConstantPool());
        int size = pool.getSize();
        BootstrapMethod[] bootstraps = BootstrapMethodTable.of(clazz.getAttributes());
        for (int i = 1; i < size; i++) {
            Constant constant = pool.getConstant(i);
            if (constant instanceof ConstantInvokeDynamic) {
                remapCallSite(pool, (ConstantInvokeDynamic) constant, bootstraps);
            } else if (constant instanceof ConstantFieldref || constant instanceof ConstantMethodref
                    || constant instanceof ConstantInterfaceMethodref) {
                remapReference(pool, (ConstantCP) constant);
            }
        }
        for (int i = 1; i < size; i++) {
            Constant constant = pool.getConstant(i);
            if (constant instanceof ConstantClass) {
                ConstantClass type = (ConstantClass) constant;
                String name = utf8(pool, type.getNameIndex());
                String mapped = name.startsWith("[") ? mappings.runtimeDescriptor(name)
                        : mappings.runtimeClass(name);
                if (!mapped.equals(name)) {
                    type.setNameIndex(pool.addUtf8(mapped));
                }
            } else if (constant instanceof ConstantMethodType) {
                ConstantMethodType type = (ConstantMethodType) constant;
                String descriptor = utf8(pool, type.getDescriptorIndex());
                type.setDescriptorIndex(pool.addUtf8(mappings.runtimeDescriptor(descriptor)));
            }
        }
        for (FieldOrMethod[] members : new FieldOrMethod[][] {clazz.getFields(), clazz.getMethods()}) {
            for (FieldOrMethod member : members) {
                String name = member.getName();
                String descriptor = member.getSignature();
                String renamed = own.getOrDefault(name + descriptor, name);
                String mapped = mappings.runtimeDescriptor(descriptor);
                if (!renamed.equals(name)) {
                    member.setNameIndex(pool.addUtf8(renamed));
                }
                if (!mapped.equals(descriptor)) {
                    member.setSignatureIndex(pool.addUtf8(mapped));
                }
            }
        }
        clazz.setConstantPool(pool.getFinalConstantPool());
        return clazz.getBytes();
    }

    private void remapReference(ConstantPoolGen pool, ConstantCP reference) throws IOException {
        ConstantClass type = (ConstantClass) pool.getConstant(reference.getClassIndex());
        String owner = utf8(pool, type.getNameIndex());
        ConstantNameAndType signature = (ConstantNameAndType) pool.getConstant(reference.getNameAndTypeIndex());
        String name = utf8(pool, signature.getNameIndex());
        String descriptor = utf8(pool, signature.getSignatureIndex());
        String renamed = name;
        if (!name.startsWith("<") && !owner.startsWith("[")) {
            String declaredName = isFamily(owner) ? declared(owner).get(name + descriptor) : null;
            if (declaredName != null) {
                renamed = declaredName;
            } else {
                renamed = member(owner.equals(weave) ? target : owner, name, descriptor);
            }
        }
        String mapped = mappings.runtimeDescriptor(descriptor);
        if (!renamed.equals(name) || !mapped.equals(descriptor)) {
            reference.setNameAndTypeIndex(pool.addNameAndType(renamed, mapped));
        }
    }

    private void remapCallSite(ConstantPoolGen pool, ConstantInvokeDynamic site, BootstrapMethod[] bootstraps)
            throws IOException {
        ConstantNameAndType signature = (ConstantNameAndType) pool.getConstant(site.getNameAndTypeIndex());
        String name = utf8(pool, signature.getNameIndex());
        String descriptor = utf8(pool, signature.getSignatureIndex());
        String renamed = name;
        String result = descriptor.substring(descriptor.indexOf(')') + 1);
        int[] arguments = bootstraps[site.getBootstrapMethodAttrIndex()].getBootstrapArguments();
        if (arguments.length > 0 && result.startsWith("L") && pool.getConstant(arguments[0])
                instanceof ConstantMethodType) {
            ConstantMethodType shape = (ConstantMethodType) pool.getConstant(arguments[0]);
            renamed = member(result.substring(1, result.length() - 1), name,
                    utf8(pool, shape.getDescriptorIndex()));
        }
        String mapped = mappings.runtimeDescriptor(descriptor);
        if (!renamed.equals(name) || !mapped.equals(descriptor)) {
            site.setNameAndTypeIndex(pool.addNameAndType(renamed, mapped));
        }
    }

    private static String utf8(ConstantPoolGen pool, int index) {
        return ((ConstantUtf8) pool.getConstant(index)).getBytes();
    }
}
