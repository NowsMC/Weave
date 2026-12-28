package space.nows.weave.core.internal.mapping;



final class InternalNames {
    private InternalNames() {
    }

    static String internal(String name) {
        return name.trim().replace('.', '/');
    }
}
