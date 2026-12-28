package space.nows.weave.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import space.nows.weave.core.internal.mapping.MappingTable;
import space.nows.weave.core.internal.mapping.ProguardParser;
import space.nows.weave.core.internal.mapping.TinyParser;

public final class Mappings {
    private final MappingTable table;

    private Mappings(MappingTable table) {
        this.table = table;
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
            if (first == null || !withoutBom(first).startsWith("tiny\t")) {
                return proguard(file);
            }
        }
        if (from == null || to == null) {
            throw new WeaveException("Tiny mappings need a source and a destination namespace");
        }
        return tiny(file, from, to);
    }

    static Mappings proguard(List<String> lines) {
        return new Mappings(ProguardParser.parse(withoutBom(lines)));
    }

    static Mappings tiny(List<String> lines, String from, String to) {
        return new Mappings(TinyParser.parse(withoutBom(lines), from, to));
    }

    private static String withoutBom(String line) {
        return line.startsWith("\uFEFF") ? line.substring(1) : line;
    }

    private static List<String> withoutBom(List<String> lines) {
        if (lines.isEmpty()) {
            return lines;
        }
        List<String> result = new ArrayList<>(lines);
        result.set(0, withoutBom(result.get(0)));
        return result;
    }

    public String runtimeClass(String named) {
        return table.runtimeClass(named);
    }

    public String namedClass(String runtime) {
        return table.namedClass(runtime);
    }

    public String runtimeDescriptor(String descriptor) {
        return table.runtimeDescriptor(descriptor);
    }

    public String runtimeMember(String owner, String name, String descriptor) {
        return table.runtimeMember(owner, name, descriptor);
    }

    public List<String> descriptors(String owner, String name) {
        return table.descriptors(owner, name);
    }
}
