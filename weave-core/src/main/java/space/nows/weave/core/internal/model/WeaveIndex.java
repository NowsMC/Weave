package space.nows.weave.core.internal.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;
import space.nows.weave.core.WeaveException;

public final class WeaveIndex {
    private WeaveIndex() {
    }

    public static Set<String> read(ClassLoader loader, String resource) {
        Set<String> names = new LinkedHashSet<>();
        try {
            Enumeration<URL> indexes = loader.getResources(resource);
            while (indexes.hasMoreElements()) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        indexes.nextElement().openStream(), StandardCharsets.UTF_8))) {
                    for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                        String name = line.replace("\uFEFF", "").split("#", 2)[0].trim();
                        if (!name.isEmpty()) {
                            names.add(name);
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new WeaveException("Cannot read " + resource, e);
        }
        return names;
    }
}
