package space.nows.weave.core.internal.mapping;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import space.nows.weave.core.WeaveException;

public final class TinyParser {
    private TinyParser() {
    }

    public static MappingTable parse(List<String> lines, String from, String to) {
        List<String> header = lines.isEmpty() ? Collections.emptyList() : Arrays.asList(lines.get(0).split("\t"));
        if (header.size() < 3 || !header.get(0).equals("tiny")) {
            throw new WeaveException("Missing or truncated Tiny header");
        }
        List<String> namespaces = header.subList(3, header.size());
        int source = namespaces.indexOf(from);
        int destination = namespaces.indexOf(to);
        if (source < 0 || destination < 0) {
            throw new WeaveException("Namespaces " + from + " and " + to + " must be among " + namespaces);
        }
        MappingTable result = new MappingTable();
        MappingTable base = new MappingTable();
        for (String line : lines) {
            String[] parts = line.split("\t", -1);
            if (parts[0].equals("c")) {
                base.addClass(parts[1], column(parts, 1, source));
                result.addClass(column(parts, 1, source), column(parts, 1, destination));
            }
        }
        String owner = null;
        for (String line : lines.subList(1, lines.size())) {
            String[] parts = line.split("\t", -1);
            if (parts[0].equals("c")) {
                owner = column(parts, 1, source);
            } else if (parts.length > 3 && parts[0].isEmpty() && (parts[1].equals("f") || parts[1].equals("m"))) {
                result.addMember(owner, column(parts, 3, source), base.runtimeDescriptor(parts[2]),
                        column(parts, 3, destination));
            }
        }
        return result;
    }

    private static String column(String[] parts, int first, int namespace) {
        int index = first + namespace;
        return index < parts.length && !parts[index].isEmpty() ? parts[index] : parts[first];
    }
}
