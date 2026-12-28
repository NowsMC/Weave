package space.nows.weave.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Mappings {
    private final Map<String, String> classes = new LinkedHashMap<>();
    private final Map<String, String> reverse = new HashMap<>();
    private final Map<String, String> members = new HashMap<>();
    private final Map<String, Set<String>> overloads = new HashMap<>();

    private Mappings() {
    }

    public static Mappings proguard(Path file) throws IOException {
        return proguard(Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    public static Mappings tiny(Path file, String from, String to) throws IOException {
        return tiny(Files.readAllLines(file, StandardCharsets.UTF_8), from, to);
    }

    public static Mappings load(Path file, String from, String to) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String first = reader.readLine();
            if (first == null || !first.startsWith("tiny\t")) {
                return proguard(file);
            }
        }
        if (from == null || to == null) {
            throw new WeaveException("Tiny mappings need a source and a destination namespace");
        }
        return tiny(file, from, to);
    }

    static Mappings proguard(List<String> lines) {
        Mappings result = new Mappings();
        for (String line : lines) {
            if (!line.startsWith(" ") && !line.startsWith("#") && line.endsWith(":")) {
                int arrow = line.indexOf(" -> ");
                result.addClass(internal(line.substring(0, arrow)), internal(line.substring(arrow + 4,
                        line.length() - 1)));
            }
        }
        String owner = null;
        for (String line : lines) {
            if (line.trim().isEmpty() || line.trim().startsWith("#")) {
                continue;
            }
            int arrow = line.indexOf(" -> ");
            if (!line.startsWith(" ")) {
                owner = internal(line.substring(0, arrow));
                continue;
            }
            String left = line.substring(0, arrow).trim();
            String runtime = line.substring(arrow + 4).trim();
            left = left.replaceFirst("^(\\d+:)+", "");
            int space = left.indexOf(' ');
            String type = left.substring(0, space);
            String member = left.substring(space + 1);
            int paren = member.indexOf('(');
            String name = paren < 0 ? member : member.substring(0, paren);
            if (name.indexOf('.') >= 0 || name.startsWith("<")) {
                continue;
            }
            String descriptor = javaType(type);
            if (paren >= 0) {
                StringBuilder parameters = new StringBuilder("(");
                String list = member.substring(paren + 1, member.indexOf(')'));
                if (!list.isEmpty()) {
                    for (String parameter : list.split(",")) {
                        parameters.append(javaType(parameter));
                    }
                }
                descriptor = parameters.append(')').append(descriptor).toString();
            }
            result.addMember(owner, name, descriptor, runtime);
        }
        return result;
    }

    static Mappings tiny(List<String> lines, String from, String to) {
        List<String> header = Arrays.asList(lines.get(0).split("\t"));
        List<String> namespaces = header.subList(3, header.size());
        int source = namespaces.indexOf(from);
        int destination = namespaces.indexOf(to);
        if (source < 0 || destination < 0) {
            throw new WeaveException("Namespaces " + from + " and " + to + " must be among " + namespaces);
        }
        Mappings result = new Mappings();
        Mappings base = new Mappings();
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
                result.addMember(owner, column(parts, 3, source), base.descriptor(parts[2]),
                        column(parts, 3, destination));
            }
        }
        return result;
    }

    private static String column(String[] parts, int first, int namespace) {
        int index = first + namespace;
        return index < parts.length && !parts[index].isEmpty() ? parts[index] : parts[first];
    }

    private static String internal(String name) {
        return name.trim().replace('.', '/');
    }

    private static String javaType(String type) {
        String element = type.trim();
        StringBuilder result = new StringBuilder();
        while (element.endsWith("[]")) {
            result.append('[');
            element = element.substring(0, element.length() - 2);
        }
        int primitive = Arrays.asList("boolean", "byte", "char", "short", "int", "long", "float", "double", "void")
                .indexOf(element);
        if (primitive >= 0) {
            return result.append("ZBCSIJFDV".charAt(primitive)).toString();
        }
        return result.append('L').append(internal(element)).append(';').toString();
    }

    private void addClass(String named, String runtime) {
        classes.put(named, runtime);
        reverse.put(runtime, named);
    }

    private void addMember(String owner, String name, String descriptor, String runtime) {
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
        return descriptor(descriptor);
    }

    private String descriptor(String descriptor) {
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
