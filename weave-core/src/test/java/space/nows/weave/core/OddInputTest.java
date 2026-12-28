package space.nows.weave.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OddInputTest {
    private static final String BOM = "\uFEFF";

    @Test
    void readsAnIndexSavedWithAByteOrderMark(@TempDir Path directory) throws Exception {
        Path index = directory.resolve(Weaver.INDEX_RESOURCE);
        Files.createDirectories(index.getParent());
        Files.write(index, (BOM + Harness.FIXTURES + "player.InjectWeave\r\n").getBytes(StandardCharsets.UTF_8));
        try (URLClassLoader loader = new URLClassLoader(new URL[] {directory.toUri().toURL()}, null)) {
            Weaver weaver = Weaver.builder().source(ClassSource.of(OddInputTest.class.getClassLoader()))
                    .discover(loader).build();
            assertTrue(weaver.targets(Harness.FIXTURES + "player.Player"));
        }
    }

    @Test
    void readsTinyMappingsSavedWithAByteOrderMark(@TempDir Path directory) throws Exception {
        Path file = Files.write(directory.resolve("names.tiny"),
                Arrays.asList(BOM + "tiny\t2\t0\tobf\tnamed", "c\ta\tWallet"), StandardCharsets.UTF_8);
        assertEquals("a", Mappings.load(file, "named", "obf").runtimeClass("Wallet"));
        assertEquals("a", Mappings.tiny(file, "named", "obf").runtimeClass("Wallet"));
    }

    @Test
    void readsProguardMappingsSavedWithAByteOrderMark(@TempDir Path directory) throws Exception {
        Path file = Files.write(directory.resolve("names.txt"),
                Arrays.asList(BOM + "Wallet -> a:"), StandardCharsets.UTF_8);
        assertEquals("a", Mappings.load(file, null, null).runtimeClass("Wallet"));
    }

    @Test
    void rejectsEmptyAndTruncatedTinyFiles() {
        assertThrows(WeaveException.class, () -> Mappings.tiny(Collections.emptyList(), "named", "obf"));
        assertThrows(WeaveException.class, () -> Mappings.tiny(Arrays.asList("tiny\t2"), "named", "obf"));
    }

    @Test
    void namesTheBrokenProguardLine() {
        for (String broken : new String[] {"Wallet => a:", "    int balance", "    balance -> a"}) {
            WeaveException error = assertThrows(WeaveException.class,
                    () -> Mappings.proguard(Arrays.asList("Wallet -> a:", broken)));
            assertTrue(error.getMessage().contains("line 2"), error.getMessage());
        }
    }
}
