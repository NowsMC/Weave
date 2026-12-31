package space.nows.weave.core.internal.target;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.internal.mapping.Remapper;

public final class Selectors {
    private final Remapper remapper;

    public Selectors(Remapper remapper) {
        this.remapper = remapper;
    }

    public List<MemberSelector> parse(String text) {
        MemberSelector selector = MemberSelector.parse(text);
        if (remapper == null) {
            return Collections.singletonList(selector);
        }
        if (selector.isWildcard()) {
            if (!selector.name.equals("*") || selector.owner != null) {
                throw new WeaveException("Only a bare '*' wildcard works with mappings: " + text);
            }
            return Collections.singletonList(new MemberSelector(null, "*", selector.descriptor == null ? null
                    : remapper.mappings().runtimeDescriptor(selector.descriptor)));
        }
        try {
            return remap(selector);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private List<MemberSelector> remap(MemberSelector selector) throws IOException {
        String owner = selector.owner == null ? remapper.namedTarget() : selector.owner.replace('.', '/');
        String runtimeOwner = selector.owner == null ? null
                : remapper.mappings().runtimeClass(owner).replace('/', '.');
        String descriptor = selector.descriptor;
        List<MemberSelector> result = new ArrayList<>();
        if (descriptor == null || descriptor.endsWith(")")) {
            for (Map.Entry<String, String> entry : remapper.overloads(owner, selector.name).entrySet()) {
                if (descriptor == null || entry.getKey().startsWith(descriptor)) {
                    result.add(new MemberSelector(runtimeOwner, entry.getValue(),
                            remapper.mappings().runtimeDescriptor(entry.getKey())));
                }
            }
        }
        if (result.isEmpty()) {
            String name = descriptor == null || descriptor.endsWith(")") ? selector.name
                    : remapper.member(owner, selector.name, descriptor);
            result.add(new MemberSelector(runtimeOwner, name,
                    descriptor == null ? null : remapper.mappings().runtimeDescriptor(descriptor)));
        }
        return result;
    }

    String descriptor(String text) {
        return remapper == null ? text : remapper.mappings().runtimeDescriptor(text);
    }

    public String className(String name) {
        String internal = name.replace('.', '/');
        return (remapper == null ? internal : remapper.mappings().runtimeClass(internal)).replace('/', '.');
    }

    public String memberName(String name, String descriptor) {
        if (remapper == null) {
            return name;
        }
        try {
            String named = remapper.mappings().namedClass(descriptor);
            return remapper.member(remapper.namedTarget(), name, named);
        } catch (IOException e) {
            throw new WeaveException("Cannot resolve mapping for " + name, e);
        }
    }
}
