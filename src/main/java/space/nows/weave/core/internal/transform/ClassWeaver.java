package space.nows.weave.core.internal.transform;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.MethodGen;
import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Mappings;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.bytecode.BootstrapMethodTable;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.frame.FrameComputer;
import space.nows.weave.core.internal.frame.TypeResolver;
import space.nows.weave.core.internal.inject.Handler;
import space.nows.weave.core.internal.inject.HandlerApplier;
import space.nows.weave.core.internal.merge.Initializers;
import space.nows.weave.core.internal.merge.WeaveMerger;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.model.WeaveReader;
import space.nows.weave.core.internal.target.TargetContext;

public final class ClassWeaver {
    private ClassWeaver() {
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
        TargetContext target = new TargetContext(className, new ClassGen(original),
                new TypeResolver(lookup, className, original.getSuperclassName()));
        BootstrapMethodTable bootstraps = new BootstrapMethodTable(target.clazz);
        Set<String> dirty = new HashSet<>();
        Set<String> declared = new HashSet<>();
        for (Method method : original.getMethods()) {
            declared.add(method.getName() + method.getSignature());
        }

        WeaveMerger merger = new WeaveMerger(target, hierarchy, mappings, bootstraps, dirty);
        for (WeaveClass weave : weaves) {
            merger.merge(weave);
        }
        new HandlerApplier(target, bootstraps, dirty, declared).apply(merger.handlers);
        generated.putAll(merger.generated);
        if (target.clazz.isInterface() && !merger.instanceBlocks.isEmpty()) {
            throw new WeaveException(className + ": instance initializers cannot be merged into an interface");
        }
        Initializers.apply(target, merger.instanceBlocks, merger.staticBlocks, dirty);
        if (target.clazz.isInterface()) {
            InterfaceTargets.apply(target, merger.generated, dirty);
        }
        if (loaded) {
            Set<String> names = new HashSet<>();
            for (Handler handler : merger.handlers) {
                names.add(handler.mergedName);
            }
            Inliner.inline(target, names, dirty);
        }
        byte[] result = finish(target, bootstraps, dirty);
        if (loaded) {
            Schema.requireSame(original, WeaveReader.parse(className, result));
        }
        return new WovenClass(result, merger.generated);
    }

    private static byte[] finish(TargetContext target, BootstrapMethodTable bootstraps, Set<String> dirty) throws IOException {
        bootstraps.writeTo(target.clazz);
        for (Method method : target.clazz.getMethods()) {
            if (dirty.contains(method.getName() + method.getSignature()) && method.getCode() != null) {
                MethodGen generated = new MethodGen(method, target.name, target.pool);
                Code.removeDebugTables(generated);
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
}
