package space.nows.weave.core.internal.merge;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.classfile.Constant;
import org.apache.bcel.classfile.ConstantCP;
import org.apache.bcel.classfile.ConstantClass;
import org.apache.bcel.classfile.ConstantFieldref;
import org.apache.bcel.classfile.ConstantInterfaceMethodref;
import org.apache.bcel.classfile.ConstantMethodref;
import org.apache.bcel.classfile.ConstantNameAndType;
import org.apache.bcel.classfile.ConstantUtf8;
import org.apache.bcel.classfile.EnclosingMethod;
import org.apache.bcel.classfile.FieldOrMethod;
import org.apache.bcel.classfile.InnerClasses;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.NestHost;
import org.apache.bcel.classfile.NestMembers;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.ConstantPoolGen;
import space.nows.weave.core.ClassSource;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.ClassNames;
import space.nows.weave.core.internal.model.WeaveReader;

final class NestedClasses {
    private final Map<String, JavaClass> classes = new LinkedHashMap<>();
    private final String weave;

    private NestedClasses(String weave) {
        this.weave = weave;
    }

    static NestedClasses find(JavaClass source, ClassSource lookup) throws IOException {
        String weave = source.getClassName().replace('.', '/');
        NestedClasses nested = new NestedClasses(weave);
        Deque<JavaClass> queue = new ArrayDeque<>();
        queue.add(source);
        while (!queue.isEmpty()) {
            for (String name : referenced(queue.remove(), weave + "$")) {
                if (nested.classes.containsKey(name)) {
                    continue;
                }
                byte[] bytes = lookup.find(name.replace('/', '.'));
                if (bytes == null) {
                    throw new WeaveException("Nested weave class not found: " + name.replace('/', '.'));
                }
                JavaClass parsed = WeaveReader.parse(name, bytes);
                nested.classes.put(name, parsed);
                queue.add(parsed);
            }
        }
        return nested;
    }

    private static Set<String> referenced(JavaClass clazz, String prefix) {
        Set<String> result = new LinkedHashSet<>();
        for (Constant constant : clazz.getConstantPool().getConstantPool()) {
            if (constant instanceof ConstantClass) {
                String name = ((ConstantClass) constant).getBytes(clazz.getConstantPool());
                if (name.startsWith(prefix)) {
                    result.add(name);
                }
            }
        }
        return result;
    }

    void declareNames(ClassNames names, String target) {
        String marker = target + "$weave$" + Integer.toHexString(weave.hashCode()) + "$";
        for (String name : classes.keySet()) {
            names.add(name, marker + name.substring(weave.length() + 1));
        }
    }

    Map<String, byte[]> generate(ClassNames names, Map<String, String> renames, ClassGen target) {
        Map<String, byte[]> result = new LinkedHashMap<>();
        boolean nestmates = target.getMajor() >= Const.MAJOR_11 && !hasNestHost(target);
        List<String> members = new ArrayList<>();
        String targetName = target.getClassName().replace('.', '/');
        for (Map.Entry<String, JavaClass> entry : classes.entrySet()) {
            JavaClass source = entry.getValue().copy();
            ConstantPoolGen pool = new ConstantPoolGen(source.getConstantPool());
            renameMembers(pool, renames);
            renameClasses(pool, names);
            source.setConstantPool(pool.getFinalConstantPool());
            source.setClassNameIndex(source.getClassNameIndex());
            boolean member = strip(source, nestmates);
            if (member) {
                members.add(names.internal(entry.getKey()));
            }
            if (!nestmates) {
                widen(source.getFields());
                widen(source.getMethods());
                widenReferenced(target, source, targetName);
            }
            result.put(names.internal(entry.getKey()).replace('/', '.'), source.getBytes());
        }
        if (!members.isEmpty()) {
            addNestMembers(target, members);
        }
        return result;
    }

    private static boolean isMemberReference(Constant constant) {
        return constant instanceof ConstantFieldref || constant instanceof ConstantMethodref
                || constant instanceof ConstantInterfaceMethodref;
    }

    private void renameMembers(ConstantPoolGen pool, Map<String, String> renames) {
        int size = pool.getSize();
        for (int i = 1; i < size; i++) {
            Constant constant = pool.getConstant(i);
            if (!isMemberReference(constant)) {
                continue;
            }
            ConstantCP ref = (ConstantCP) constant;
            ConstantClass owner = (ConstantClass) pool.getConstant(ref.getClassIndex());
            if (!utf8(pool, owner.getNameIndex()).equals(weave)) {
                continue;
            }
            ConstantNameAndType type = (ConstantNameAndType) pool.getConstant(ref.getNameAndTypeIndex());
            String descriptor = utf8(pool, type.getSignatureIndex());
            String renamed = renames.get(utf8(pool, type.getNameIndex()) + descriptor);
            if (renamed != null) {
                ref.setNameAndTypeIndex(pool.addNameAndType(renamed, descriptor));
            }
        }
    }

    private static void renameClasses(ConstantPoolGen pool, ClassNames names) {
        for (int i = 1; i < pool.getSize(); i++) {
            Constant constant = pool.getConstant(i);
            if (constant instanceof ConstantUtf8) {
                String text = ((ConstantUtf8) constant).getBytes();
                String renamed = names.internal(text);
                if (!renamed.equals(text)) {
                    pool.setConstant(i, new ConstantUtf8(renamed));
                }
            }
        }
    }

    private static String utf8(ConstantPoolGen pool, int index) {
        return ((ConstantUtf8) pool.getConstant(index)).getBytes();
    }

    private static boolean strip(JavaClass clazz, boolean nestmates) {
        List<Attribute> kept = new ArrayList<>();
        boolean member = false;
        for (Attribute attribute : clazz.getAttributes()) {
            if (attribute instanceof InnerClasses || attribute instanceof EnclosingMethod
                    || attribute instanceof NestMembers || attribute instanceof NestHost && !nestmates) {
                continue;
            }
            member |= attribute instanceof NestHost;
            kept.add(attribute);
        }
        clazz.setAttributes(kept.toArray(new Attribute[0]));
        return member;
    }

    private static void widen(FieldOrMethod[] members) {
        for (FieldOrMethod member : members) {
            member.setAccessFlags(member.getAccessFlags() & ~Const.ACC_PRIVATE);
        }
    }

    private static void widenReferenced(ClassGen target, JavaClass source, String targetName) {
        Set<String> used = new LinkedHashSet<>();
        for (Constant constant : source.getConstantPool().getConstantPool()) {
            if (isMemberReference(constant)) {
                ConstantCP ref = (ConstantCP) constant;
                if (ref.getClass(source.getConstantPool()).replace('.', '/').equals(targetName)) {
                    ConstantNameAndType type = source.getConstantPool().getConstant(ref.getNameAndTypeIndex());
                    used.add(type.getName(source.getConstantPool()) + " " + type.getSignature(source.getConstantPool()));
                }
            }
        }
        for (FieldOrMethod[] members : new FieldOrMethod[][] {target.getFields(), target.getMethods()}) {
            for (FieldOrMethod member : members) {
                if (used.contains(member.getName() + " " + member.getSignature())) {
                    member.setAccessFlags(member.getAccessFlags() & ~Const.ACC_PRIVATE);
                }
            }
        }
    }

    private static boolean hasNestHost(ClassGen target) {
        for (Attribute attribute : target.getAttributes()) {
            if (attribute instanceof NestHost) {
                return true;
            }
        }
        return false;
    }

    private static void addNestMembers(ClassGen target, List<String> added) {
        ConstantPoolGen pool = target.getConstantPool();
        Set<Integer> indexes = new LinkedHashSet<>();
        for (Attribute attribute : target.getAttributes()) {
            if (attribute instanceof NestMembers) {
                for (int index : ((NestMembers) attribute).getClasses()) {
                    indexes.add(index);
                }
                target.removeAttribute(attribute);
            }
        }
        for (String name : added) {
            indexes.add(pool.addClass(name));
        }
        int[] classes = indexes.stream().mapToInt(Integer::intValue).toArray();
        target.addAttribute(new NestMembers(pool.addUtf8("NestMembers"), 2 + classes.length * 2, classes,
                pool.getConstantPool()));
    }
}
