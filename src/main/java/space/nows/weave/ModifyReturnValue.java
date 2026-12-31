package space.nows.weave;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface ModifyReturnValue {
    String[] method();

    int ordinal() default -1;

    Slice slice() default @Slice;

    int require() default 1;

    int allow() default -1;
}
