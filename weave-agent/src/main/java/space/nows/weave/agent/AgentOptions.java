package space.nows.weave.agent;

import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Mappings;
import space.nows.weave.core.Weaver;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

final class AgentOptions {
    final List<String> weaves = new ArrayList<>();
    boolean strict;
    private String export;
    private String mappings;
    private String[] namespaces = {null, null};

    static AgentOptions parse(String arguments) {
        AgentOptions options = new AgentOptions();
        for (String option : (arguments == null ? "" : arguments).split(",")) {
            if (option.equals("strict")) {
                options.strict = true;
            } else if (option.startsWith("weaves=")) {
                options.weaves.add(option.substring("weaves=".length()));
            } else if (option.startsWith("export=")) {
                options.export = option.substring("export=".length());
            } else if (option.startsWith("mappings=")) {
                options.mappings = option.substring("mappings=".length());
            } else if (option.startsWith("namespaces=")) {
                options.namespaces = option.substring("namespaces=".length()).split(":", 2);
                if (options.namespaces.length != 2) {
                    throw new IllegalArgumentException("Use namespaces=from:to");
                }
            } else if (!option.isEmpty()) {
                throw new IllegalArgumentException("Unknown Weave agent option: " + option);
            }
        }
        return options;
    }

    Weaver weaver(ClassLoader loader) {
        Weaver.Builder builder = Weaver.builder().source(ClassSource.of(loader)).discover(loader);
        if (export != null) {
            builder.exportTo(Paths.get(export));
        }
        if (mappings != null) {
            try {
                builder.mappings(Mappings.load(Paths.get(mappings), namespaces[0], namespaces[1]));
            } catch (IOException e) {
                throw new IllegalArgumentException("Cannot read mappings " + mappings, e);
            }
        }
        return builder.build();
    }
}
