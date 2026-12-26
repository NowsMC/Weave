package space.nows.weave.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

@FunctionalInterface
public interface ClassSource {
    byte[] find(String className) throws IOException;

    static ClassSource of(ClassLoader loader) {
        return className -> {
            String path = className.replace('.', '/') + ".class";
            InputStream stream = loader == null ? null : loader.getResourceAsStream(path);
            if (stream == null) {
                stream = ClassLoader.getSystemResourceAsStream(path);
            }
            if (stream == null) {
                return null;
            }
            try (InputStream input = stream) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
                    output.write(buffer, 0, read);
                }
                return output.toByteArray();
            }
        };
    }
}
