package space.nows.weave.core.internal.inject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
import space.nows.weave.core.internal.inject.invoke.RedirectApplier;
import space.nows.weave.core.internal.inject.invoke.WrapApplier;
import space.nows.weave.core.internal.inject.modify.ArgumentModifier;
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

    public HandlerApplier(TargetContext target, BootstrapMethodTable bootstraps, Set<String> dirty) {
        this.target = target;
        this.bootstraps = bootstraps;
        this.dirty = dirty;
    }

    public void apply(List<Handler> handlers) {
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
                Method original = originals.get(code.method.getName() + code.method.getSignature());
                int matches;
                switch (kind) {
                    case INJECT:
                        matches = InjectApplier.apply(target, handler, code, original);
                        break;
                    case MODIFY_ARG:
                        matches = ArgumentModifier.apply(target, handler, code);
                        break;
                    case MODIFY_CONSTANT:
                        matches = ConstantModifier.apply(target, handler, code);
                        break;
                    case MODIFY_RETURN:
                        matches = ReturnValueModifier.apply(target, handler, code);
                        break;
                    case MODIFY_VARIABLE:
                        matches = VariableModifier.apply(target, handler, code, original);
                        break;
                    case REDIRECT:
                        matches = RedirectApplier.apply(target, handler, code, redirected);
                        break;
                    default:
                        matches = collectWrap(handler, code, redirected, wraps, wrapped);
                }
                String hint = handler.at() == null ? "" : Points.describe(target, code, handler.at());
                handler.checkRequired(matches, hint);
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
    }

    private int collectWrap(Handler handler, Code code, Set<InstructionHandle> redirected,
                            Map<InstructionHandle, List<Handler>> wraps, Map<InstructionHandle, Code> wrapped) {
        Annotations at = handler.at();
        String kind = at.enumName("value", "");
        if (!kind.equals("INVOKE") && !kind.equals("FIELD") && !kind.equals("NEW")) {
            throw handler.error("@Wrap needs @At INVOKE, FIELD or NEW");
        }
        List<InstructionHandle> points = Points.find(target, code, at);
        for (InstructionHandle point : points) {
            if (redirected.contains(point)) {
                throw handler.error("a @Redirect already replaced this instruction");
            }
            wraps.computeIfAbsent(point, key -> new ArrayList<>()).add(handler);
            wrapped.put(point, code);
        }
        return points.size();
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
}
