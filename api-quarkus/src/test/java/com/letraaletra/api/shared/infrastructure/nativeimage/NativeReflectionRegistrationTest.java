package com.letraaletra.api.shared.infrastructure.nativeimage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guarda de regressao (hotfix 2.3.1): todo DTO de apresentacao serializado
 * (record/interface/enum em presentation/dto/request|response) precisa estar
 * em {@link NativeReflectionRegistration}. Sem isso, em GraalVM Native o
 * Jackson nao descobre serializer e GET /admin/info (e afins) falha com
 * InvalidDefinitionException ("No serializer found ... FAIL_ON_EMPTY_BEANS")
 * mesmo passando em JVM (@QuarkusTest).
 *
 * <p>Exclui intencionalmente handlers/filtros (classes de infra, nao DTOs) e
 * enums de mensagem (ServerMessages), que nao sao payload serializado.
 * BoardView/CellView/EffectView/BlockView/TrapView sao custo de oportunidade:
 * hoje nao sao serializados diretamente (BoardViewResponseMapper converte
 * BoardView -> BoardResponse), mas entram na guarda por estarem no pacote
 * dto/response/board e serem record/interface de presentation.
 */
class NativeReflectionRegistrationTest {

    private static final Pattern PACKAGE = Pattern.compile("package\\s+([\\w.]+);");
    private static final Pattern TYPE_DECL = Pattern.compile(
            "(?:public\\s+)?(?:static\\s+)?(?:final\\s+)?(record|class|interface|enum)\\s+(\\w+)");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]+)\"");

    private static final Set<String> EXCLUDED_PREFIXES = Set.of(
            "com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.",
            "com.letraaletra.api.shared.infrastructure.presentation.dto.response.ServerMessages");

    private Path findProjectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null) {
            if (Files.isDirectory(dir.resolve("api-quarkus/src/main/java"))) {
                return dir;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException("raiz do projeto nao encontrada a partir de " + Path.of("").toAbsolutePath());
    }

    private Set<String> registeredClassNames() throws Exception {
        Path file = findProjectRoot().resolve(
                "api-quarkus/src/main/java/com/letraaletra/api/shared/infrastructure/nativeimage/NativeReflectionRegistration.java");
        String source = Files.readString(file, StandardCharsets.UTF_8);
        Matcher m = QUOTED.matcher(source);
        Set<String> names = new LinkedHashSet<>();
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    @Test
    @DisplayName("todo DTO record/interface/enum de presentation esta registrado p/ reflexao nativa")
    void allPresentationDtosAreRegisteredForReflection() throws Exception {
        Path dtoRoot = findProjectRoot().resolve("api-quarkus/src/main/java");
        List<Path> files;
        try (var walk = Files.walk(dtoRoot)) {
            files = walk.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> {
                        String s = p.toString().replace('\\', '/');
                        return s.contains("/presentation/dto/request/")
                                || s.contains("/presentation/dto/response/");
                    })
                    .sorted()
                    .toList();
        }
        assertTrue(!files.isEmpty(), "nenhum DTO encontrado sob " + dtoRoot);

        Set<String> registered = registeredClassNames();
        List<String> missing = new ArrayList<>();

        for (Path file : files) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            Matcher pkg = PACKAGE.matcher(source);
            assertTrue(pkg.find(), "package nao encontrado em " + file);
            String packageName = pkg.group(1);

            String fileName = file.getFileName().toString();
            String topLevel = fileName.substring(0, fileName.length() - ".java".length());

            Matcher types = TYPE_DECL.matcher(source);
            while (types.find()) {
                String typeName = types.group(2);
                String fqcn = typeName.equals(topLevel)
                        ? packageName + "." + typeName
                        : packageName + "." + topLevel + "$" + typeName;
                if (EXCLUDED_PREFIXES.stream().anyMatch(fqcn::startsWith)) {
                    continue;
                }
                if (!registered.contains(fqcn)) {
                    missing.add(fqcn + "  (" + file.getFileName() + ")");
                }
            }
        }

        assertEquals(List.of(), missing,
                "DTOs sem @RegisterForReflection (quebram em Native):\n"
                        + missing.stream().collect(Collectors.joining("\n"))
                        + "\nAdicione-os a NativeReflectionRegistration.");
    }

    @Test
    @DisplayName("GetApiInfoResponse e seus nested sao serializaveis (regressao do hotfix 2.3.1)")
    void getApiInfoResponseIsSerializable() throws Exception {
        // Espelha o payload de producao: SuccessResponse<GetApiInfoResponse>
        // com FrameworkResponse/DatabaseResponse aninhados + Instant.
        // Em JVM serializa sempre; o valor do teste e documentar o contrato
        // que o registro nativo habilita (a guarda acima e a que falha em JVM
        // quando um DTO novo nao e registrado).
        Class<?> responseClass = Class.forName(
                "com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.GetApiInfoResponse");
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

        assertTrue(responseClass.isRecord(), "GetApiInfoResponse deve ser record");

        // constroi via mapper de teste simples: instancia com valores ficticios
        Object framework = Class.forName(responseClass.getName() + "$FrameworkResponse")
                .getConstructor(String.class, String.class).newInstance("Quarkus", "3.20.3");
        Object database = Class.forName(responseClass.getName() + "$DatabaseResponse")
                .getConstructor(String.class, String.class).newInstance("postgresql", "16.4");
        Object info = responseClass.getConstructor(
                        String.class, String.class, String.class, framework.getClass(),
                        String.class, database.getClass(), java.time.Instant.class, long.class, String.class)
                .newInstance("api", "2.3.1", "prod", framework, "21", database,
                        java.time.Instant.now(), 42L, "Linux");

        Class<?> successClass = Class.forName(
                "com.letraaletra.api.shared.infrastructure.presentation.dto.response.SuccessResponse");
        Object envelope = successClass.getConstructor(boolean.class, Object.class).newInstance(true, info);

        String json = mapper.writeValueAsString(envelope);
        assertTrue(json.contains("\"name\":\"api\""), json);
        assertTrue(json.contains("\"framework\""), json);
        assertTrue(json.contains("\"Quarkus\""), json);
        assertTrue(json.contains("\"database\""), json);
        assertTrue(json.contains("\"postgresql\""), json);
        assertTrue(json.contains("\"uptimeSeconds\":42"), json);
    }
}
