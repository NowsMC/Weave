package space.nows.weave;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface ModifyVariable {
    String[] method();

    At at();

    Slice slice() default @Slice;

    String name() default "";

    int index() default -1;

    int ordinal() default -1;

    int require() default 1;

    int allow() default -1;
}
