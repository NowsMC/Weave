package space.nows.weave.core.internal.inject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.bcel.Const;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.MethodGen;
import space.nows.weave.core.internal.bytecode.BootstrapMethodTable;
import space.nows.weave.core.internal.bytecode.Code;
import space.nows.weave.core.internal.inject.invoke.ConditionApplier;
import space.nows.weave.core.internal.inject.invoke.RedirectApplier;
import space.nows.weave.core.internal.inject.invoke.WrapApplier;
import space.nows.weave.core.internal.inject.modify.ArgumentModifier;
import space.nows.weave.core.internal.inject.modify.ArgumentsModifier;
import space.nows.weave.core.internal.inject.modify.ExpressionModifier;
import space.nows.weave.core.internal.inject.modify.ConstantModifier;
import space.nows.weave.core.internal.inject.modify.ReturnValueModifier;
import space.nows.weave.core.internal.inject.modify.VariableModifier;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.target.MemberSelector;
import space.nows.weave.core.internal.target.Points;
import space.nows.weave.core.internal.target.TargetContext;

public final class HandlerApplier {
    private final TargetContext target;
    private final BootstrapMethodTable bootstraps;
    private final Set<String> dirty;
    private final Set<String> declared;

    public HandlerApplier(TargetContext target, BootstrapMethodTable bootstraps, Set<String> dirty,
                          Set<String> declared) {
        this.target = target;
        this.bootstraps = bootstraps;
        this.dirty = dirty;
        this.declared = declared;
    }

    public void apply(List<Handler> handlers) {
        Map<String, Code> edited = new LinkedHashMap<>();
        Map<String, Method> originals = new HashMap<>();
        Set<InstructionHandle> redirected = new HashSet<>();
        Map<InstructionHandle, List<Handler>> wraps = new LinkedHashMap<>();
        Map<InstructionHandle, Code> wrapped = new HashMap<>();
        Map<String, List<Handler>> methodWraps = new LinkedHashMap<>();
        for (Handler.Kind kind : Handler.Kind.values()) {
            for (Handler handler : handlers) {
                if (handler.kind != kind) {
                    continue;
                }
                target.selectors = handler.selectors;
                int matches = 0;
                StringBuilder hint = new StringBuilder();
                for (Method method : methods(handler)) {
                    String key = method.getName() + method.getSignature();
                    if (kind == Handler.Kind.WRAP_METHOD) {
                        methodWraps.computeIfAbsent(key, k -> new ArrayList<>()).add(handler);
                        matches++;
                        continue;
                    }
                    Code code = edited.get(key);
                    if (code == null) {
                        code = new Code(new MethodGen(method, target.name, target.pool));
                        edited.put(key, code);
                        originals.put(key, method);
                    }
                    Method original = originals.get(key);
                    switch (kind) {
                        case INJECT:
                            matches += InjectApplier.apply(target, handler, code, original);
                            break;
                        case MODIFY_ARG:
                            matches += ArgumentModifier.apply(target, handler, code);
                            break;
                        case MODIFY_ARGS:
                            matches += ArgumentsModifier.apply(target, handler, code);
                            break;
                        case MODIFY_CONSTANT:
                            matches += ConstantModifier.apply(target, handler, code);
                            break;
                        case MODIFY_EXPRESSION:
                            matches += ExpressionModifier.apply(target, handler, code);
                            break;
                        case MODIFY_RETURN:
                            matches += ReturnValueModifier.apply(target, handler, code);
                            break;
                        case MODIFY_VARIABLE:
                            matches += VariableModifier.apply(target, handler, code, original);
                            break;
                        case CONDITION:
                            matches += ConditionApplier.apply(target, handler, code);
                            break;
                        case REDIRECT:
                            matches += RedirectApplier.apply(target, handler, code, redirected);
                            break;
                        default:
                            matches += collectWrap(handler, code, redirected, wraps, wrapped);
                    }
                    if (handler.at() != null) {
                        hint.append(Points.describe(target, code, handler.at()));
                    }
                }
                handler.checkRequired(matches, hint.toString());
            }
        }
        WrapApplier wrapper = new WrapApplier(target, bootstraps, dirty, target::nextId);
        for (Map.Entry<InstructionHandle, List<Handler>> entry : wraps.entrySet()) {
            wrapper.wrap(wrapped.get(entry.getKey()), entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Code> entry : edited.entrySet()) {
            MethodGen method = entry.getValue().method;
            Code.removeDebugTables(method);
            method.getInstructionList().setPositions();
            method.setMaxStack();
            target.clazz.replaceMethod(originals.get(entry.getKey()), method.getMethod());
            dirty.add(entry.getKey());
        }
        for (Map.Entry<String, List<Handler>> entry : methodWraps.entrySet()) {
            for (Method method : target.clazz.getMethods()) {
                if (entry.getKey().equals(method.getName() + method.getSignature())) {
                    wrapper.wrapMethod(method, entry.getValue());
                    break;
                }
            }
        }
    }

    private int collectWrap(Handler handler, Code code, Set<InstructionHandle> redirected,
                            Map<InstructionHandle, List<Handler>> wraps, Map<InstructionHandle, Code> wrapped) {
        Annotations at = handler.at();
        String kind = at.enumName("value", "");
        if (!kind.equals("INVOKE") && !kind.equals("FIELD") && !kind.equals("NEW")) {
            throw handler.error("@Wrap needs @At INVOKE, FIELD or NEW");
        }
        List<InstructionHandle> points = Points.find(target, code, at, handler.slice());
        for (InstructionHandle point : points) {
            if (redirected.contains(point)) {
                throw handler.error("a @Redirect already replaced this instruction");
            }
            wraps.computeIfAbsent(point, key -> new ArrayList<>()).add(handler);
            wrapped.put(point, code);
        }
        return points.size();
    }

    private List<Method> methods(Handler handler) {
        Set<Method> result = new LinkedHashSet<>();
        List<String> selectors = handler.annotation.strings("method");
        for (String selector : selectors) {
            List<MemberSelector> wanted = target.selectors.parse(selector);
            boolean wildcard = wanted.stream().anyMatch(MemberSelector::isWildcard);
            List<Method> found = new ArrayList<>();
            for (Method method : target.clazz.getMethods()) {
                if ((method.getAccessFlags() & Const.ACC_BRIDGE) != 0 || wildcard && !eligible(method)) {
                    continue;
                }
                if (wanted.stream()
                        .anyMatch(member -> member.matches(target.name, method.getName(), method.getSignature()))) {
                    found.add(method);
                }
            }
            if (!wildcard && found.size() > 1) {
                throw handler.error("'" + selector + "' is ambiguous; add the descriptor");
            }
            found.removeIf(method -> method.getCode() == null);
            result.addAll(found);
        }
        if (result.isEmpty() && handler.annotation.integer("require", 1) > 0) {
            String first = selectors.isEmpty() ? "" : selectors.get(0);
            int paren = first.indexOf('(');
            throw handler.error("no method with a body matches '" + String.join("', '", selectors)
                    + "'; candidates: " + candidates(paren < 0 ? first : first.substring(0, paren)));
        }
        return new ArrayList<>(result);
    }

    private boolean eligible(Method method) {
        return !method.getName().startsWith("<") && !method.isSynthetic() && method.getCode() != null
                && declared.contains(method.getName() + method.getSignature());
    }

    private String candidates(String name) {
        List<String> same = new ArrayList<>();
        List<String> all = new ArrayList<>();
        for (Method method : target.clazz.getMethods()) {
            String signature = method.getName() + method.getSignature();
            if (!declared.contains(signature)) {
                continue;
            }
            all.add(signature);
            if (method.getName().equalsIgnoreCase(name)) {
                same.add(signature);
            }
        }
        return String.join(", ", same.isEmpty() ? all : same);
    }
}
