package space.nows.weave.callback;

public interface Operation<R> {
    R call(Object... arguments);
}
