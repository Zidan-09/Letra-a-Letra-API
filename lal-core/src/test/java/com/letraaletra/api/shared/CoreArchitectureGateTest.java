package com.letraaletra.api.shared;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Gate arquitetural do núcleo (Fase 1)")
class CoreArchitectureGateTest {

    private static final Path MAIN_ROOT = Paths.get("src/main/java/com/letraaletra/api");
    private static final List<String> FORBIDDEN_IMPORT_PREFIXES = List.of(
            "import org.springframework.",
            "import jakarta.persistence.",
            "import jakarta.servlet.",
            "import jakarta.annotation.",
            "import jakarta.inject.",
            "import jakarta.transaction.",
            "import jakarta.validation.",
            "import jakarta.ws.rs.",
            "import jakarta.websocket."
    );

    @Test
    @DisplayName("domain e application não importam frameworks")
    void coreMustNotImportFrameworks() throws IOException {
        List<Path> coreFiles;
        try (Stream<Path> all = Files.walk(MAIN_ROOT)) {
            coreFiles = all
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> isCore(p))
                    .toList();
        }

        List<String> violations = coreFiles.stream()
                .flatMap(path -> lines(path).stream()
                        .filter(line -> line.trim().startsWith("import "))
                        .filter(line -> FORBIDDEN_IMPORT_PREFIXES.stream().anyMatch(line.trim()::startsWith))
                        .map(line -> path + ": " + line.trim()))
                .toList();

        assertTrue(violations.isEmpty(),
                "domain/application devem ser livres de framework, violações: " + violations);
    }

    @Test
    @DisplayName("domain e application não referenciam WebSocketSession")
    void coreMustNotReferenceWebSocketSession() throws IOException {
        List<Path> coreFiles;
        try (Stream<Path> all = Files.walk(MAIN_ROOT)) {
            coreFiles = all
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> isCore(p))
                    .toList();
        }

        List<String> violations = coreFiles.stream()
                .flatMap(path -> read(path).lines()
                        .filter(line -> line.contains("WebSocketSession"))
                        .map(line -> path + ": " + line.trim()))
                .toList();

        assertTrue(violations.isEmpty(),
                "core não pode referenciar WebSocketSession, violações: " + violations);
    }

    private static boolean isCore(Path path) {
        String value = path.toString().replace('\\', '/');
        return value.contains("/domain/") || value.contains("/application/");
    }

    private static List<String> lines(Path path) {
        return read(path).lines().toList();
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao ler " + path, e);
        }
    }
}
