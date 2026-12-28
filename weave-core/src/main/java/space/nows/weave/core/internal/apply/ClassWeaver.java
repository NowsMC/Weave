package space.nows.weave.core.internal.apply;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Attribute;
import org.apache.bcel.classfile.BootstrapMethod;
import org.apache.bcel.classfile.ConstantValue;
import org.apache.bcel.classfile.Field;
import org.apache.bcel.classfile.FieldOrMethod;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.CPInstruction;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.FieldGen;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Mappings;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.frame.FrameComputer;
import space.nows.weave.core.internal.frame.TypeResolver;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.model.WeaveReader;

public final class ClassWeaver {
    private final TargetContext target;
    private final BootstrapMethodTable bootstraps;
    private final List<Handler> handlers = new ArrayList<>();

    private final List<Initializers.Block> instanceBlocks = new ArrayList<>();
    private final List<Initializers.Block> staticBlocks = new ArrayList<>();

    private final Map<String, byte[]> generated = new LinkedHashMap<>();
    private final ClassSource lookup;
    private final Mappings mappings;

    private final Set<String> dirty = new HashSet<>();
    private final Set<String> overwritten = new HashSet<>();
    private int counter;

    private ClassWeaver(TargetContext target, ClassSource lookup, Mappings mappings) {
        this.mappings = mappings;
        this.lookup = lookup;
        this.target = target;
        this.bootstraps = new BootstrapMethodTable(target.clazz);
    }

    public static WovenClass weave(String className, byte[] classBytes, List<WeaveClass> weaves,
                               ClassSource hierarchy, Mappings mappings,
                                   boolean loaded) throws IOException {
        JavaClass original = WeaveReader.parse(className, classBytes);
        if (original.isInterface() && original.getMajor() < Const.MAJOR_1_8) {
            throw new WeaveException(className + ": interface targets must be compiled for Java 8 or newer");
        }
        Map<String, byte[]> generated = new LinkedHashMap<>();
        ClassSource lookup = name -> generated.containsKey(name) ? generated.get(name) : hierarchy.find(name);
        ClassWeaver weaver = new ClassWeaver(new TargetContext(className, new ClassGen(original),
                new TypeResolver(lookup, className, original.getSuperclassName())), hierarchy, mappings);
        for (WeaveClass weave : weaves) {
            weaver.merge(weave);
        }
        weaver.applyHandlers();
        generated.putAll(weaver.generated);
        if (weaver.target.clazz.isInterface() && !weaver.instanceBlocks.isEmpty()) {
            throw new WeaveException(className + ": instance initializers cannot be merged into an interface");
        }
        Initializers.apply(weaver.target, weaver.instanceBlocks, weaver.staticBlocks, weaver.dirty);
        if (weaver.target.clazz.isInterface()) {
            weaver.adaptToInterface();
        }
        if (loaded) {
            Set<String> names = new HashSet<>();
            for (Handler handler : weaver.handlers) {
                names.add(handler.mergedName);
            }
            Inliner.inline(weaver.target, names, weaver.dirty);
        }
        byte[] result = weaver.finish();
        if (loaded) {
            Schema.requireSame(original, WeaveReader.parse(className, result));
        }
        return new WovenClass(result, weaver.generated);
    }

    private void adaptToInterface() {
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
        Set<String> privates = InterfaceTargets.privateMethods(clazz);
        dirty.addAll(InterfaceTargets.adapt(clazz, target.name, privates));
        for (Map.Entry<String, byte[]> entry : generated.entrySet()) {
            try {
                ClassGen nested = new ClassGen(WeaveReader.parse(entry.getKey(), entry.getValue()));
                InterfaceTargets.adapt(nested, target.name, privates);
                entry.setValue(nested.getJavaClass().getBytes());
            } catch (IOException e) {
                throw new WeaveException("Cannot adapt " + entry.getKey(), e);
            }
        }
    }

    private void merge(WeaveClass weave) throws IOException {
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
                checkShadow(weave, find(clazz.getFields(), field), field);
                continue;
            }
            String name = field.getName();
            if (clazz.containsField(name) != null) {
                if (!field.isSynthetic() && Annotations.find(field.getAnnotationEntries(), "Unique") == null) {
                    throw new WeaveException(weave.name() + ": field '" + name + "' already exists in "
                            + target.name + "; use @Shadow or @Unique");
                }
                name = uniqueName(name);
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
                checkShadow(weave, findMethod(name, method.getSignature()), method);
            } else if (Annotations.find(method.getAnnotationEntries(), "Overwrite") != null) {
                overwrites.add(method);
            } else if (kind != null) {
                String merged = uniqueName(name);
                renames.put(key, merged);
                methods.put(method, merged);
                handlers.add(new Handler(kind, weave, method, merged, injector, target.selectors));
            } else if (method.isAbstract() || method.isNative()) {
                throw new WeaveException(weave.name() + ": " + key + " has no body; mark it @Shadow");
            } else {
                boolean synthetic = method.isSynthetic();
                if (synthetic || findMethod(name, method.getSignature()) != null) {
                    if (!synthetic && Annotations.find(method.getAnnotationEntries(), "Unique") == null) {
                        throw new WeaveException(weave.name() + ": method " + key + " already exists in "
                                + target.name + "; use @Overwrite, @Shadow or @Unique");
                    }
                    String merged = uniqueName(name);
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
            addField(source, entry.getKey(), entry.getValue(), importer);
        }
        for (Map.Entry<Method, String> entry : methods.entrySet()) {
            MethodGen copy = transplant(source, entry.getKey(), entry.getValue(), importer);
            clazz.addMethod(copy.getMethod());
            dirty.add(copy.getName() + copy.getSignature());
        }
        for (Method method : overwrites) {
            overwrite(weave, source, method, importer);
        }
        for (Method method : initializers) {
            Initializers.collect(weave, transplant(source, method, method.getName(), importer), instanceBlocks);
        }
        for (Method method : staticInitializers) {
            Initializers.collectStatic(transplant(source, method, method.getName(), importer), staticBlocks);
        }
        for (String name : source.getInterfaceNames()) {
            clazz.addInterface(names.internal(name.replace('.', '/')).replace('/', '.'));
        }
        generated.putAll(nested.generate(names, renames, clazz));
    }

    private void overwrite(WeaveClass weave, JavaClass source, Method method, ConstantImporter importer) {
        String descriptor = importer.remapDescriptor(method.getSignature());
        Method existing = findMethod(method.getName(), descriptor);
        String key = method.getName() + descriptor;
        if (existing == null || existing.isStatic() != method.isStatic()) {
            throw new WeaveException(weave.name() + ": @Overwrite " + key + " has no matching "
                    + (method.isStatic() ? "static" : "instance") + " method in " + target.name);
        }
        if (!overwritten.add(key)) {
            throw new WeaveException(weave.name() + ": " + target.name + "." + key + " is already overwritten");
        }
        MethodGen copy = transplant(source, method, method.getName(), importer);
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

    private MethodGen transplant(JavaClass source, Method method, String name, ConstantImporter importer) {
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

    private void addField(JavaClass source, Field field, String name, ConstantImporter importer) {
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

    private void applyHandlers() {
        Map<String, Code> edited = new LinkedHashMap<>();
        Map<String, Method> originals = new HashMap<>();
        Set<InstructionHandle> redirected = new HashSet<>();
        Map<InstructionHandle, List<Handler>> wraps = new LinkedHashMap<>();
        Map<InstructionHandle, Code> wrapped = new HashMap<>();
        for (Handler.Kind kind : Handler.Kind.values()) {
            for (Handler handler : handlers) {
                if (handler.kind != kind) {
                    continue;
                }
                target.selectors = handler.selectors;
                Code code = edit(handler, edited, originals);
                switch (kind) {
                    case INJECT:
                        InjectApplier.apply(target, handler, code,
                                originals.get(code.method.getName() + code.method.getSignature()));
                        break;
                    case MODIFY_ARG:
                        ArgumentModifier.apply(target, handler, code);
                        break;
                    case MODIFY_CONSTANT:
                        ConstantModifier.apply(target, handler, code);
                        break;
                    case MODIFY_RETURN:
                        ReturnValueModifier.apply(target, handler, code);
                        break;
                    case MODIFY_VARIABLE:
                        VariableModifier.apply(target, handler, code,
                                originals.get(code.method.getName() + code.method.getSignature()));
                        break;
                    case WRAP:
                        collectWrap(handler, code, redirected, wraps, wrapped);
                        break;
                    default:
                        RedirectApplier.apply(target, handler, code, redirected);
                }
            }
        }
        WrapApplier wrapper = new WrapApplier(target, bootstraps, dirty, () -> counter++);
        for (Map.Entry<InstructionHandle, List<Handler>> entry : wraps.entrySet()) {
            wrapper.wrap(wrapped.get(entry.getKey()), entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Code> entry : edited.entrySet()) {
            MethodGen method = entry.getValue().method;
            removeDebugTables(method);
            method.getInstructionList().setPositions();
            method.setMaxStack();
            target.clazz.replaceMethod(originals.get(entry.getKey()), method.getMethod());
            dirty.add(entry.getKey());
        }
    }

    private void collectWrap(Handler handler, Code code, Set<InstructionHandle> redirected,
                             Map<InstructionHandle, List<Handler>> wraps, Map<InstructionHandle, Code> wrapped) {
        Annotations at = handler.annotation.nested("at");
        String kind = at.enumName("value", "");
        if (!kind.equals("INVOKE") && !kind.equals("FIELD") && !kind.equals("NEW")) {
            throw handler.error("@Wrap needs @At INVOKE, FIELD or NEW");
        }
        List<InstructionHandle> points = Points.find(target, code, at);
        handler.checkRequired(points.size(), Points.describe(code, at, target.pool));
        for (InstructionHandle point : points) {
            if (redirected.contains(point)) {
                throw handler.error("a @Redirect already replaced this instruction");
            }
            wraps.computeIfAbsent(point, key -> new ArrayList<>()).add(handler);
            wrapped.put(point, code);
        }
    }

    private Code edit(Handler handler, Map<String, Code> edited, Map<String, Method> originals) {
        String selector = handler.annotation.string("method", "");
        int paren = selector.indexOf('(');
        String name = paren < 0 ? selector : selector.substring(0, paren);
        List<MemberSelector> wanted = target.selectors.parse(selector);
        Method found = null;
        for (Method method : target.clazz.getMethods()) {
            boolean matches = wanted.stream()
                    .anyMatch(member -> member.matches(target.name, method.getName(), method.getSignature()))
                    && (method.getAccessFlags() & Const.ACC_BRIDGE) == 0;
            if (matches) {
                if (found != null) {
                    throw handler.error("'" + selector + "' is ambiguous; add the descriptor");
                }
                found = method;
            }
        }
        if (found == null || found.getCode() == null) {
            throw handler.error("no method with a body matches '" + selector + "'; candidates: " + candidates(name));
        }
        String key = found.getName() + found.getSignature();
        Code code = edited.get(key);
        if (code == null) {
            code = new Code(new MethodGen(found, target.name, target.pool));
            edited.put(key, code);
            originals.put(key, found);
        }
        return code;
    }

    private String candidates(String name) {
        List<String> same = new ArrayList<>();
        List<String> all = new ArrayList<>();
        for (Method method : target.clazz.getMethods()) {
            String signature = method.getName() + method.getSignature();
            all.add(signature);
            if (method.getName().equalsIgnoreCase(name)) {
                same.add(signature);
            }
        }
        return String.join(", ", same.isEmpty() ? all : same);
    }

    private static void removeDebugTables(MethodGen method) {
        method.removeLocalVariables();
        for (Attribute attribute : method.getCodeAttributes()) {
            method.removeCodeAttribute(attribute);
        }
    }

    private byte[] finish() throws IOException {
        bootstraps.writeTo(target.clazz);
        for (Method method : target.clazz.getMethods()) {
            if (dirty.contains(method.getName() + method.getSignature()) && method.getCode() != null) {
                MethodGen generated = new MethodGen(method, target.name, target.pool);
                removeDebugTables(generated);
                if (target.clazz.getMajor() >= Const.MAJOR_1_6) {
                    target.clazz.replaceMethod(method, FrameComputer.compute(generated, target.clazz, target.types));
                } else {
                    generated.setMaxStack();
                    target.clazz.replaceMethod(method, generated.getMethod());
                }
            }
        }
        return target.clazz.getJavaClass().getBytes();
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

    private String uniqueName(String name) {
        String candidate;
        do {
            candidate = "weave$" + counter++ + "$" + name.replace("weave$", "");
        } while (target.clazz.containsField(candidate) != null || hasMethodNamed(candidate));
        return candidate;
    }

    private boolean hasMethodNamed(String name) {
        for (Method method : target.clazz.getMethods()) {
            if (method.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private Method findMethod(String name, String descriptor) {
        for (Method method : target.clazz.getMethods()) {
            if (method.getName().equals(name) && method.getSignature().equals(descriptor)) {
                return method;
            }
        }
        return null;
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
