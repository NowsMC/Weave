package space.nows.weave.tool;

import space.nows.weave.core.ClassSource;
import space.nows.weave.core.Mappings;
import space.nows.weave.core.WeaveException;
import space.nows.weave.core.Weaver;

import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public final class Check {
    private static final String USAGE = "usage: check --weaves <jar|dir> [--weaves ...] "
            + "[--mappings <file> [--namespaces from:to]] <target jar|dir>...";

    private Check() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        List<URL> classpath = new ArrayList<>();
        String mappings = null;
        String[] namespaces = {null, null};
        boolean weaves = false;
        boolean targets = false;
        try {
            int i = args.length > 0 && args[0].equals("check") ? 1 : 0;
            while (i < args.length) {
                String argument = args[i++];
                if (argument.equals("--weaves")) {
                    classpath.add(url(args[i++]));
                    weaves = true;
                } else if (argument.equals("--mappings")) {
                    mappings = args[i++];
                } else if (argument.equals("--namespaces")) {
                    namespaces = args[i++].split(":", 2);
                } else {
                    classpath.add(url(argument));
                    targets = true;
                }
            }
            if (!weaves || !targets || namespaces.length != 2) {
                err.println(USAGE);
                return 2;
            }
            try (URLClassLoader loader = new URLClassLoader(classpath.toArray(new URL[0]),
                    Check.class.getClassLoader())) {
                ClassSource classes = ClassSource.of(loader);
                Weaver.Builder builder = Weaver.builder().source(classes).discover(loader);
                if (mappings != null) {
                    builder.mappings(Mappings.load(Paths.get(mappings), namespaces[0], namespaces[1]));
                }
                Weaver weaver = builder.build();
                List<String> problems = weaver.check(classes);
                problems.forEach(out::println);
                out.println(weaver.targets().size() + " target(s), " + problems.size() + " problem(s)");
                return problems.isEmpty() ? 0 : 1;
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            err.println(USAGE);
            return 2;
        } catch (IOException | WeaveException e) {
            err.println(e.getMessage());
            return 2;
        }
    }

    private static URL url(String path) throws IOException {
        File file = new File(path);
        if (!file.exists()) {
            throw new IOException("No such file: " + path);
        }
        return file.toURI().toURL();
    }
}
