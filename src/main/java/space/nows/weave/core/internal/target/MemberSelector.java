package space.nows.weave.core.internal.target;



public final class MemberSelector {
    final String owner;
    final String name;
    final String descriptor;

    MemberSelector(String owner, String name, String descriptor) {
        this.owner = owner;
        this.name = name;
        this.descriptor = descriptor;
    }

    public boolean isWildcard() {
        return name.endsWith("*");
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

    public boolean matches(String actualOwner, String actualName, String actualDescriptor) {
        return (owner == null || owner.equals(actualOwner.replace('/', '.')))
                && (isWildcard() ? actualName.startsWith(name.substring(0, name.length() - 1)) : name.equals(actualName))
                && (descriptor == null || descriptor.equals(actualDescriptor)

                || descriptor.endsWith(")") && actualDescriptor.startsWith(descriptor));
    }
}
