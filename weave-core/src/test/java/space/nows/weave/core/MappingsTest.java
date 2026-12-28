package space.nows.weave.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MappingsTest {
    private static final String PACKAGE = "space.nows.weave.core.fixture.mapping.";
    private static final String INTERNAL = PACKAGE.replace('.', '/');

    @Test
    void appliesProguardMappings(@TempDir Path directory) throws Exception {
        check(Mappings.proguard(write(directory,
                PACKAGE + "Wallet -> " + PACKAGE + "a:",
                "    int balance -> a",
                "    4:6:java.lang.String spend(int) -> a",
                "    int fee(int) -> b")));
    }

    @Test
    void appliesTinyMappings(@TempDir Path directory) throws Exception {
        check(Mappings.load(write(directory,
                "tiny\t2\t0\tobf\tnamed",
                "c\t" + INTERNAL + "a\t" + INTERNAL + "Wallet",
                "\tf\tI\ta\tbalance",
                "\tm\t(I)Ljava/lang/String;\ta\tspend",
                "\tm\t(I)I\tb\tfee"), "named", "obf"));
    }

    private static void check(Mappings mappings) throws Exception {
        ClassSource source = ClassSource.of(MappingsTest.class.getClassLoader());
        Weaver weaver = Weaver.builder().source(source).mappings(mappings).add(PACKAGE + "WalletWeave").build();
        Class<?> woven = Harness.load(weaver, source, PACKAGE + "a");
        assertEquals("left 4 then 3", Harness.call(woven.getConstructor().newInstance(), "a", 3));
    }

    private static Path write(Path directory, String... lines) throws IOException {
        return Files.write(directory.resolve("names.txt"), Arrays.asList(lines), StandardCharsets.UTF_8);
    }
}
