package space.nows.weave.core.internal.apply;

import org.apache.bcel.classfile.Method;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.model.WeaveClass;

final class Handler {
    enum Kind {
        INJECT("Inject"),
        MODIFY_ARG("ModifyArg"),
        MODIFY_CONSTANT("ModifyConstant"),
        MODIFY_RETURN("ModifyReturnValue"),
        MODIFY_VARIABLE("ModifyVariable"),
        REDIRECT("Redirect"),
        WRAP("Wrap");

        final String annotation;

        Kind(String annotation) {
            this.annotation = annotation;
        }
    }

    final Kind kind;
    final Selectors selectors;
    final WeaveClass weave;
    final Method method;
    final String mergedName;
    final Annotations annotation;

    Handler(Kind kind, WeaveClass weave, Method method, String mergedName, Annotations annotation, Selectors selectors) {
        this.selectors = selectors;
        this.kind = kind;
        this.weave = weave;
        this.method = method;
        this.mergedName = mergedName;
        this.annotation = annotation;
    }

    WeaveException error(String problem) {
        return new WeaveException(weave.name() + "." + method.getName() + " -> " + weave.target() + ": " + problem);
    }

    void checkStatic(boolean targetIsStatic) {
        if (method.isStatic() != targetIsStatic) {
            throw error("handler must " + (targetIsStatic ? "" : "not ") + "be static");
        }
    }

    void checkRequired(int matches) {
        checkRequired(matches, "");
    }

    void checkRequired(int matches, String hint) {
        int required = annotation.integer("require", 1);
        if (matches < required) {
            throw error("expected at least " + required + " injection point(s), found " + matches + hint);
        }
    }
}
