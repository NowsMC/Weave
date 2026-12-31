package space.nows.weave;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Retention(RetentionPolicy.CLASS)
@Target({})
public @interface At {
    enum Value {
        HEAD,

        RETURN,

        TAIL,

        INVOKE,

        FIELD,

        NEW,

        STORE,

        LOAD,

        CONSTANT
    }

    enum Access { ANY, READ, WRITE }

    enum Shift { BEFORE, AFTER, BY }

    Value value();

    String target() default "";

    int ordinal() default -1;

    Access access() default Access.ANY;

    Shift shift() default Shift.BEFORE;

    int by() default 0;
}
