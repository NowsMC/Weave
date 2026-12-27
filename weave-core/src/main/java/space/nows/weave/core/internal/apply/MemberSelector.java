package space.nows.weave.core.internal.apply;

final class MemberSelector {
    private final String owner;
    private final String name;
    private final String descriptor;

    private MemberSelector(String owner, String name, String descriptor) {
        this.owner = owner;
        this.name = name;
        this.descriptor = descriptor;
    }

    static MemberSelector parse(String text) {
        int paren = text.indexOf('(');
        int colon = text.indexOf(':');
        int end = paren >= 0 ? paren : colon >= 0 ? colon : text.length();
        String descriptor = paren >= 0 ? text.substring(paren) : colon >= 0 ? text.substring(colon + 1) : null;
        String qualified = text.substring(0, end);
        int dot = qualified.lastIndexOf('.');
        String owner = dot < 0 ? null : qualified.substring(0, dot).replace('/', '.');
        return new MemberSelector(owner, qualified.substring(dot + 1), descriptor);
    }

    boolean matches(String actualOwner, String actualName, String actualDescriptor) {
        return (owner == null || owner.equals(actualOwner.replace('/', '.')))
                && name.equals(actualName)
                && (descriptor == null || descriptor.equals(actualDescriptor)

                || descriptor.endsWith(")") && actualDescriptor.startsWith(descriptor));
    }
}
