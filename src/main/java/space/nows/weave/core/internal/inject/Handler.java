package space.nows.weave.core.internal.inject;

import org.apache.bcel.classfile.Method;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.model.Annotations;
import space.nows.weave.core.internal.model.WeaveClass;
import space.nows.weave.core.internal.target.Selectors;

public final class Handler {
    public enum Kind {
        INJECT("Inject"),
        MODIFY_ARG("ModifyArg"),
        MODIFY_ARGS("ModifyArgs"),
        MODIFY_CONSTANT("ModifyConstant"),
        MODIFY_EXPRESSION("ModifyExpressionValue"),
        MODIFY_RETURN("ModifyReturnValue"),
        MODIFY_VARIABLE("ModifyVariable"),
        CONDITION("WrapWithCondition"),
        REDIRECT("Redirect"),
        WRAP("Wrap"),
        WRAP_METHOD("WrapMethod");

        public final String annotation;

        Kind(String annotation) {
            this.annotation = annotation;
        }
    }

    final Kind kind;
    final Selectors selectors;
    final WeaveClass weave;
    public final Method method;
    public final String mergedName;
    public final Annotations annotation;

    public Handler(Kind kind, WeaveClass weave, Method method, String mergedName, Annotations annotation, Selectors selectors) {
        this.selectors = selectors;
        this.kind = kind;
        this.weave = weave;
        this.method = method;
        this.mergedName = mergedName;
        this.annotation = annotation;
    }

    public WeaveException error(String problem) {
        return new WeaveException(weave.name() + "." + method.getName() + " -> " + weave.target() + ": " + problem);
    }

    public Annotations at() {
        return annotation.nested("at");
    }

    public Annotations slice() {
        return annotation.nested("slice");
    }

    void checkStatic(boolean targetIsStatic) {
        if (method.isStatic() != targetIsStatic) {
            throw error("handler must " + (targetIsStatic ? "" : "not ") + "be static");
        }
    }

    public void checkRequired(int matches, String hint) {
        int required = annotation.integer("require", 1);
        if (matches < required) {
            throw error("expected at least " + required + " injection point(s), found " + matches + hint);
        }
        int allowed = annotation.integer("allow", -1);
        if (allowed >= 0 && matches > allowed) {
            throw error("expected at most " + allowed + " injection point(s), found " + matches);
        }
    }
}
