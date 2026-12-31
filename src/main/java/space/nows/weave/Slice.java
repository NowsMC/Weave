package space.nows.weave;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Retention(RetentionPolicy.CLASS)
@Target({})
public @interface Slice {
    At from() default @At(At.Value.HEAD);

    At to() default @At(At.Value.TAIL);
}
