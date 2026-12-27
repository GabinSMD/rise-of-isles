package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PurityTest {

    private static final List<String> FORBIDDEN = List.of(
        "net.minecraft", "net.minecraftforge", "org.valkyrienskies", "org.joml");

    @Test
    void coreSourcesImportNothingFromMinecraft() throws IOException {
        Path src = Paths.get("src/main/java");
        if (!Files.exists(src)) {
            return; // aucune source encore : rien à vérifier
        }
        try (Stream<Path> files = Files.walk(src)) {
            List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
            for (Path file : javaFiles) {
                String content = Files.readString(file);
                for (String forbidden : FORBIDDEN) {
                    assertTrue(!content.contains("import " + forbidden),
                        file + " importe " + forbidden + " : naval-core doit rester pur");
                }
            }
        }
    }
}
