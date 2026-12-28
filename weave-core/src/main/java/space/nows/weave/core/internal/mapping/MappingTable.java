package space.nows.weave.core.internal.mapping;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MappingTable {
    private final Map<String, String> classes = new LinkedHashMap<>();
    private final Map<String, String> reverse = new HashMap<>();
    private final Map<String, String> members = new HashMap<>();
    private final Map<String, Set<String>> overloads = new HashMap<>();

    public void addClass(String named, String runtime) {
        classes.put(named, runtime);
        reverse.put(runtime, named);
    }

    public void addMember(String owner, String name, String descriptor, String runtime) {
        members.put(owner + ' ' + name + ' ' + descriptor, runtime);
        overloads.computeIfAbsent(owner + ' ' + name, key -> new LinkedHashSet<>()).add(descriptor);
    }

    public String runtimeClass(String named) {
        return classes.getOrDefault(named, named);
    }

    public String namedClass(String runtime) {
        return reverse.getOrDefault(runtime, runtime);
    }

    public String runtimeDescriptor(String descriptor) {
        StringBuilder result = new StringBuilder();
        int position = 0;
        while (position < descriptor.length()) {
            char current = descriptor.charAt(position++);
            result.append(current);
            if (current == 'L') {
                int end = descriptor.indexOf(';', position);
                result.append(runtimeClass(descriptor.substring(position, end))).append(';');
                position = end + 1;
            }
        }
        return result.toString();
    }

    public String runtimeMember(String owner, String name, String descriptor) {
        return members.get(owner + ' ' + name + ' ' + descriptor);
    }

    public List<String> descriptors(String owner, String name) {
        return new ArrayList<>(overloads.getOrDefault(owner + ' ' + name, new LinkedHashSet<>()));
    }
}
