package space.nows.weave.core.internal.merge;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.BootstrapMethod;
import org.apache.bcel.classfile.Field;
import org.apache.bcel.classfile.FieldOrMethod;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.MethodGen;
import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Mappings;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.BootstrapMethodTable;
import space.nows.weave.core.internal.bytecode.ClassNames;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.mapping.Remapper;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.model.WeaveReader;
import space.nows.weave.core.internal.target.Selectors;
import space.nows.weave.core.internal.target.TargetContext;

public final class WeaveMerger {
    private final TargetContext target;
    private final ClassSource lookup;
    private final Mappings mappings;
    private final BootstrapMethodTable bootstraps;
    private final Set<String> dirty;
    private final MemberTransplanter transplanter;

    public final List<Handler> handlers = new ArrayList<>();
    public final List<Initializers.Block> instanceBlocks = new ArrayList<>();
    public final List<Initializers.Block> staticBlocks = new ArrayList<>();
    public final Map<String, byte[]> generated = new LinkedHashMap<>();

    private final Set<String> overwritten = new HashSet<>();

    public WeaveMerger(TargetContext target, ClassSource lookup, Mappings mappings, BootstrapMethodTable bootstraps,
                Set<String> dirty) {
        this.target = target;
        this.lookup = lookup;
        this.mappings = mappings;
        this.bootstraps = bootstraps;
        this.dirty = dirty;
        this.transplanter = new MemberTransplanter(target);
    }

    public void merge(WeaveClass weave) throws IOException {
        Remapper remapper = mappings == null ? null
                : new Remapper(mappings, lookup, weave.name(), target.name);
        ClassSource family = remapper == null ? lookup : remapper.family();
        byte[] bytes = remapper == null ? weave.bytes() : family.find(weave.name());
        JavaClass source = WeaveReader.parse(weave.name(), bytes);
        ClassGen clazz = target.clazz;
        target.selectors = new Selectors(remapper);
        if (source.isInterface()) {
            Accessors.apply(target, weave, source, dirty);
            return;
        }
        checkSuperclass(weave, source);
        if (source.getMajor() > clazz.getMajor()) {
            checkOldTarget(weave, source);
        }

        Map<String, String> renames = new HashMap<>();
        Map<Field, String> fields = new LinkedHashMap<>();
        Map<Method, String> methods = new LinkedHashMap<>();
        List<Method> overwrites = new ArrayList<>();
        List<Method> initializers = new ArrayList<>();
        List<Method> staticInitializers = new ArrayList<>();

        for (Field field : source.getFields()) {
            String key = field.getName() + field.getSignature();
            if (Annotations.find(field.getAnnotationEntries(), "Shadow") != null) {
                Field actual = find(clazz.getFields(), field);
                checkShadow(weave, actual, field);
                if (Annotations.find(field.getAnnotationEntries(), "Mutable") != null) {
                    removeFinal(actual);
                }
                continue;
            }
            if (Annotations.find(field.getAnnotationEntries(), "Mutable") != null) {
                throw new WeaveException(weave.name() + ": @Mutable field '" + field.getName()
                        + "' must also be @Shadow");
            }
            String name = field.getName();
            if (clazz.containsField(name) != null) {
                if (!field.isSynthetic() && Annotations.find(field.getAnnotationEntries(), "Unique") == null) {
                    throw new WeaveException(weave.name() + ": field '" + name + "' already exists in "
                            + target.name + "; use @Shadow or @Unique");
                }
                name = target.uniqueName(name);
                renames.put(key, name);
            }
            if (clazz.isInterface() && (!field.isStatic() || !field.isFinal())) {
                throw new WeaveException(weave.name() + ": field '" + field.getName()
                        + "' must be static final in an interface target");
            }
            fields.put(field, name);
        }

        for (Method method : source.getMethods()) {
            String name = method.getName();
            if (name.equals(Const.CONSTRUCTOR_NAME)) {
                if (!method.getSignature().equals("()V")) {
                    throw new WeaveException(weave.name() + ": only the implicit no-argument constructor is "
                            + "supported; inject into the target's constructor instead");
                }
                initializers.add(method);
                continue;
            }
            if (name.equals(Const.STATIC_INITIALIZER_NAME)) {
                staticInitializers.add(method);
                continue;
            }

            if ((method.getAccessFlags() & Const.ACC_BRIDGE) != 0) {
                continue;
            }
            String key = name + method.getSignature();
            Handler.Kind kind = null;
            Annotations injector = null;
            for (Handler.Kind candidate : Handler.Kind.values()) {
                Annotations found = Annotations.find(method.getAnnotationEntries(), candidate.annotation);
                if (found != null) {
                    if (kind != null) {
                        throw new WeaveException(weave.name() + ": " + key + " has more than one injector annotation");
                    }
                    kind = candidate;
                    injector = found;
                }
            }
            if (Annotations.find(method.getAnnotationEntries(), "Shadow") != null) {
                checkShadow(weave, target.findMethod(name, method.getSignature()), method);
            } else if (Annotations.find(method.getAnnotationEntries(), "Overwrite") != null) {
                overwrites.add(method);
            } else if (kind != null) {
                String merged = target.uniqueName(name);
                renames.put(key, merged);
                methods.put(method, merged);
                handlers.add(new Handler(kind, weave, method, merged, injector, target.selectors));
            } else if (method.isAbstract() || method.isNative()) {
                throw new WeaveException(weave.name() + ": " + key + " has no body; mark it @Shadow");
            } else {
                boolean synthetic = method.isSynthetic();
                if (synthetic || target.findMethod(name, method.getSignature()) != null) {
                    if (!synthetic && Annotations.find(method.getAnnotationEntries(), "Unique") == null) {
                        throw new WeaveException(weave.name() + ": method " + key + " already exists in "
                                + target.name + "; use @Overwrite, @Shadow or @Unique");
                    }
                    String merged = target.uniqueName(name);
                    renames.put(key, merged);
                    methods.put(method, merged);
                } else {
                    methods.put(method, name);
                }
            }
        }

        BootstrapMethod[] sourceBootstraps = BootstrapMethodTable.of(source.getAttributes());
        NestedClasses nested = NestedClasses.find(source, family);
        ClassNames names = new ClassNames();
        names.add(weave.name().replace('.', '/'), target.name.replace('.', '/'));
        nested.declareNames(names, target.name.replace('.', '/'));
        ConstantImporter importer = new ConstantImporter(source.getConstantPool(), target.pool,
                weave.name().replace('.', '/'), names, renames, bootstraps, sourceBootstraps);

        for (Map.Entry<Field, String> entry : fields.entrySet()) {
            transplanter.addField(source, entry.getKey(), entry.getValue(), importer);
        }
        for (Map.Entry<Method, String> entry : methods.entrySet()) {
            MethodGen copy = transplanter.transplant(source, entry.getKey(), entry.getValue(), importer);
            clazz.addMethod(copy.getMethod());
            dirty.add(copy.getName() + copy.getSignature());
        }
        for (Method method : overwrites) {
            overwrite(weave, source, method, importer);
        }
        for (Method method : initializers) {
            Initializers.collect(weave, transplanter.transplant(source, method, method.getName(), importer), instanceBlocks);
        }
        for (Method method : staticInitializers) {
            Initializers.collectStatic(transplanter.transplant(source, method, method.getName(), importer), staticBlocks);
        }
        for (String name : source.getInterfaceNames()) {
            clazz.addInterface(names.internal(name.replace('.', '/')).replace('/', '.'));
        }
        generated.putAll(nested.generate(names, renames, clazz));
    }

    private void overwrite(WeaveClass weave, JavaClass source, Method method, ConstantImporter importer) {
        String descriptor = importer.remapDescriptor(method.getSignature());
        Method existing = target.findMethod(method.getName(), descriptor);
        String key = method.getName() + descriptor;
        if (existing == null || existing.isStatic() != method.isStatic()) {
            throw new WeaveException(weave.name() + ": @Overwrite " + key + " has no matching "
                    + (method.isStatic() ? "static" : "instance") + " method in " + target.name);
        }
        if (!overwritten.add(key)) {
            throw new WeaveException(weave.name() + ": " + target.name + "." + key + " is already overwritten");
        }
        MethodGen copy = transplanter.transplant(source, method, method.getName(), importer);
        copy.setAccessFlags(existing.getAccessFlags());

        MethodGen result = new MethodGen(existing, target.name, target.pool);
        result.setInstructionList(copy.getInstructionList());
        result.removeExceptionHandlers();
        for (CodeExceptionGen handler : copy.getExceptionHandlers()) {
            result.addExceptionHandler(handler.getStartPC(), handler.getEndPC(), handler.getHandlerPC(),
                    handler.getCatchType());
        }
        result.removeLocalVariables();
        result.removeLineNumbers();
        result.removeCodeAttributes();
        result.setMaxLocals(copy.getMaxLocals());
        result.setMaxStack(copy.getMaxStack());
        target.clazz.replaceMethod(existing, result.getMethod());
        dirty.add(key);
    }

    private void checkSuperclass(WeaveClass weave, JavaClass source) {
        String parent = source.getSuperclassName();
        if (!parent.equals("java.lang.Object") && !parent.equals(target.clazz.getSuperclassName())) {
            throw new WeaveException(weave.name() + " extends " + parent + ", but " + target.name
                    + " extends " + target.clazz.getSuperclassName());
        }
    }

    private void checkOldTarget(WeaveClass weave, JavaClass source) {
        boolean dynamic = BootstrapMethodTable.of(source.getAttributes()).length > 0;
        if (dynamic && target.clazz.getMajor() < Const.MAJOR_1_7) {
            throw new WeaveException(weave.name() + " uses invokedynamic but " + target.name
                    + " is older than Java 7");
        }
    }

    private void removeFinal(Field field) {
        field.setAccessFlags(field.getAccessFlags() & ~Const.ACC_FINAL);
    }

    private static Field find(Field[] fields, Field wanted) {
        for (Field field : fields) {
            if (field.getName().equals(wanted.getName()) && field.getSignature().equals(wanted.getSignature())) {
                return field;
            }
        }
        return null;
    }

    private void checkShadow(WeaveClass weave, FieldOrMethod actual,
                             FieldOrMethod declared) {
        if (actual == null || actual.isStatic() != declared.isStatic()) {
            throw new WeaveException(weave.name() + ": @Shadow " + declared.getName() + " " + declared.getSignature()
                    + " does not match any member of " + target.name);
        }
    }
}
