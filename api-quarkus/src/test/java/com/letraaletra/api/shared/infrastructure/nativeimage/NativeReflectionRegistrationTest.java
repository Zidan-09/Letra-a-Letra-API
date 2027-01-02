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
 *
 * <p>A guarda cobre tambem os snapshots de cache Redis serializados via
 * {@code CacheJson} (hotfix 2.3.2): o {@code PageSnapshot} local de
 * {@code CachedLevelRepository} nao era um DTO de presentation nem o
 * {@code PageSnapshot} compartilhado registrado, entao GET /levels quebrava
 * em Native com "No serializer found for class ...$PageSnapshot".
 * So {@code record}/{@code enum} sob {@code infrastructure/cache} entram:
 * repositorios, mappers e configs do pacote nao sao payload serializado.
 *
 * <p>E as classes do caminho de verificacao do ID token do Google
 * (hotfix 2.3.3): {@code GoogleIdTokenVerifier}/{@code GoogleIdToken}/
 * {@code JsonWebSignature} e o parsing {@code Data}/{@code ClassInfo}/
 * {@code FieldInfo} das libs {@code com.google.*}, que leem/escrevem os
 * campos {@code @Key} do header/payload por reflexao. Sem registro, em
 * Native o header vinha com {@code alg=null} e o
 * {@code JsonWebSignature.Parser} explodia no checkArgument (mensagem
 * vazia) -> 400 em {@code POST /user/auth/google} mesmo para token valido.
 * A lista foi gerada com {@code native-image-agent} exercitando
 * {@code verify()} contra os certs publicos do Google; esta guarda so
 * confere que as entradas continuam registradas.
 *
 * <p>Segunda metade do hotfix 2.3.3 (2.3.3 nao subiu no celular): o parse
 * instancia header/payload via {@code Types.newInstance()}
 * ({@code Class.newInstance()}), que em Native exige o construtor
 * registrado — {@code @RegisterForReflection(methods, fields)} NAO registra
 * construtores. Stack em binario nativo local: {@code
 * NoSuchMethodException: JsonWebSignature$Header.<init>()} ->
 * {@code IllegalArgumentException} sem mensagem em {@code JsonParser.parseValue}.
 * Os construtores/campos ficam em {@code docker/phase12/google-reflect-config.json}
 * ({@code allDeclared*} + {@code allPublicConstructors}/{@code <init>}), passado ao
 * {@code native-image} via {@code -H:ReflectionConfigurationFiles} no Dockerfile —
 * provado em nativo local: so {@code @RegisterForReflection}/metadata NAO basta p/
 * estas classes de biblioteca (o binario saia sem campos/construtor efetivos), e o
 * arquivo explicito faz o parse completo (rejeicao de assinatura -> InvalidToken).
 * Diagnostico nativo (DIAG): {@code getDeclaredFields()} retornava vazio
 * p/ {@code JsonWebSignature$Header} sem {@code allDeclaredFields} —
 * {@code ClassInfo} nao achava o campo {@code @Key("alg")} e o parse
 * explodia no {@code checkArgument(header.algorithm != null)}.
 */
class NativeReflectionRegistrationTest {

    private static final Pattern PACKAGE = Pattern.compile("package\\s+([\\w.]+);");
    private static final Pattern TYPE_DECL = Pattern.compile(
            "(?:public\\s+)?(?:static\\s+)?(?:final\\s+)?(record|class|interface|enum)\\s+(\\w+)");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]+)\"");

    private static final Set<String> EXCLUDED_PREFIXES = Set.of(
            "com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.",
            "com.letraaletra.api.shared.infrastructure.presentation.dto.response.ServerMessages");

    /** Classes do caminho de verify() do ID token (hotfix 2.3.3) que PRECISAM ficar registradas. */
    private static final Set<String> GOOGLE_TOKEN_PATH_CLASSES = Set.of(
            "com.google.api.client.auth.openidconnect.IdToken",
            "com.google.api.client.auth.openidconnect.IdToken$Payload",
            "com.google.api.client.googleapis.auth.oauth2.GoogleIdToken",
            "com.google.api.client.googleapis.auth.oauth2.GoogleIdToken$Payload",
            "com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier",
            "com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager",
            "com.google.api.client.http.GenericUrl",
            "com.google.api.client.http.HttpHeaders",
            "com.google.api.client.http.javanet.NetHttpTransport",
            "com.google.api.client.json.GenericJson",
            "com.google.api.client.json.gson.GsonFactory",
            "com.google.api.client.json.gson.GsonParser",
            "com.google.api.client.jsonwebtoken.JsonWebSignature",
            "com.google.api.client.jsonwebtoken.JsonWebSignature$Header",
            "com.google.api.client.jsonwebtoken.JsonWebSignature$Parser",
            "com.google.api.client.jsonwebtoken.JsonWebToken",
            "com.google.api.client.jsonwebtoken.JsonWebToken$Header",
            "com.google.api.client.jsonwebtoken.JsonWebToken$Payload",
            "com.google.api.client.util.Base64",
            "com.google.api.client.util.ClassInfo",
            "com.google.api.client.util.Data",
            "com.google.api.client.util.DataMap",
            "com.google.api.client.util.FieldInfo",
            "com.google.api.client.util.GenericData",
            "com.google.api.client.util.SecurityUtils",
            "com.google.api.client.util.Types");

    /** Classes instanciadas via Types.newInstance() (Class.newInstance()) no parse do JWS. */
    private static final Set<String> GOOGLE_TOKEN_REFLECTIVE_INSTANTIATED_CLASSES = Set.of(
            "com.google.api.client.json.webtoken.JsonWebSignature$Header",
            "com.google.api.client.json.webtoken.JsonWebToken$Header",
            "com.google.api.client.json.webtoken.JsonWebToken$Payload",
            "com.google.api.client.auth.openidconnect.IdToken$Payload",
            "com.google.api.client.googleapis.auth.oauth2.GoogleIdToken$Payload",
            "com.google.api.client.json.GenericJson",
            "com.google.api.client.util.GenericData");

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
        List<String> missing = missingRegistrations(Set.of("record", "class", "interface", "enum"),
                p -> {
                    String s = p.toString().replace('\\', '/');
                    return s.contains("/presentation/dto/request/")
                            || s.contains("/presentation/dto/response/");
                });
        assertEquals(List.of(), missing,
                "DTOs sem @RegisterForReflection (quebram em Native):\n"
                        + missing.stream().collect(Collectors.joining("\n"))
                        + "\nAdicione-os a NativeReflectionRegistration.");
    }

    @Test
    @DisplayName("todo snapshot record/enum de infraestrutura/cache esta registrado p/ reflexao nativa (hotfix 2.3.2)")
    void allCacheSnapshotsAreRegisteredForReflection() throws Exception {
        List<String> missing = missingRegistrations(Set.of("record", "enum"),
                p -> p.toString().replace('\\', '/').contains("/infrastructure/cache/"));
        assertEquals(List.of(), missing,
                "snapshots de cache sem @RegisterForReflection (quebram em Native):\n"
                        + missing.stream().collect(Collectors.joining("\n"))
                        + "\nAdicione-os a NativeReflectionRegistration.");
    }

    private List<String> missingRegistrations(Set<String> kinds, java.util.function.Predicate<Path> pathFilter)
            throws Exception {
        Path sourceRoot = findProjectRoot().resolve("api-quarkus/src/main/java");
        List<Path> files;
        try (var walk = Files.walk(sourceRoot)) {
            files = walk.filter(p -> p.toString().endsWith(".java"))
                    .filter(pathFilter)
                    .sorted()
                    .toList();
        }
        assertTrue(!files.isEmpty(), "nenhum arquivo encontrado sob " + sourceRoot);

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
                if (!kinds.contains(types.group(1))) {
                    continue;
                }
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
        return missing;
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

    @Test
    @DisplayName("PageSnapshot de niveis serializa/desserializa via CacheJson (regressao do hotfix 2.3.2)")
    void levelPageSnapshotRoundTripsThroughCacheJson() throws Exception {
        // Espelha a chamada que quebrou em producao:
        // CacheJson.write(PageSnapshot.fromDomain(loaded)) em CachedLevelRepository.get().
        // A guarda que falha em JVM quando o registro falta e
        // allCacheSnapshotsAreRegisteredForReflection(); este teste documenta o
        // contrato (round-trip do payload que o binario nativo precisa serializar).
        Class<?> pageSnapshotClass = Class.forName(
                "com.letraaletra.api.features.levels.infrastructure.cache.CachedLevelRepository$PageSnapshot");
        Class<?> levelSnapshotClass = Class.forName(
                "com.letraaletra.api.features.levels.infrastructure.cache.LevelSnapshot");
        Object level = levelSnapshotClass.getConstructor(
                        java.util.UUID.class, int.class, java.util.List.class)
                .newInstance(java.util.UUID.randomUUID(), 5, List.of());
        var snapshotConstructor = pageSnapshotClass.getDeclaredConstructor(
                java.util.List.class, long.class, int.class, int.class);
        snapshotConstructor.setAccessible(true);
        Object snapshot = snapshotConstructor.newInstance(List.of(level), 1L, 0, 20);

        String json = com.letraaletra.api.shared.infrastructure.cache.CacheJson.write(snapshot);
        assertTrue(json.contains("\"content\""), json);
        assertTrue(json.contains("\"totalElements\":1"), json);

        Object restored = com.letraaletra.api.shared.infrastructure.cache.CacheJson.read(json, pageSnapshotClass);
        assertEquals(snapshot, restored);
    }

    @Test
    @DisplayName("eventos de timeout de turno/sala estao registrados p/ reflexao nativa")
    void turnAndRoomTimeoutEventsAreRegisteredForReflection() throws Exception {
        Set<String> registered = registeredClassNames();
        Set<String> required = Set.of(
                "com.letraaletra.api.features.game.domain.turn.TurnExpired",
                "com.letraaletra.api.features.game.domain.turn.TurnExpired$ExpiredData",
                "com.letraaletra.api.features.game.domain.room.RemovedBecauseInactivity",
                "com.letraaletra.api.features.game.domain.room.RoomClosed",
                "com.letraaletra.api.features.game.domain.room.RoomCloseReasons");
        List<String> missing = required.stream()
                .filter(name -> !registered.contains(name))
                .sorted()
                .toList();
        assertEquals(List.of(), missing,
                "eventos WS de timeout sem @RegisterForReflection (quebram em Native):\n"
                        + missing.stream().collect(Collectors.joining("\n"))
                        + "\nAdicione-os a NativeReflectionRegistration.");
    }

    @Test
    @DisplayName("classes do caminho de verificacao do ID token do Google estao registradas (hotfix 2.3.3)")
    void googleTokenPathClassesAreRegisteredForReflection() throws Exception {
        Set<String> registered = registeredClassNames();
        List<String> missing = GOOGLE_TOKEN_PATH_CLASSES.stream()
                .filter(name -> !registered.contains(name))
                .sorted()
                .toList();
        assertEquals(List.of(), missing,
                "classes do caminho GoogleIdTokenVerifier sem @RegisterForReflection (quebram em Native):\n"
                        + missing.stream().collect(Collectors.joining("\n"))
                        + "\nAdicione-as a NativeReflectionRegistration.");
    }

    @Test
    @DisplayName("classes de token instanciadas por reflexao estao no reflect-config explicito (hotfix 2.3.3)")
    void googleTokenPathConstructorsAreRegisteredForReflection() throws Exception {
        Path config = findProjectRoot().resolve("docker/phase12/google-reflect-config.json");
        String content = Files.readString(config, StandardCharsets.UTF_8);
        List<String> missing = GOOGLE_TOKEN_REFLECTIVE_INSTANTIATED_CLASSES.stream()
                .filter(name -> !content.contains("\"" + name + "\"")
                        || !content.contains("\"allDeclaredFields\"")
                        || !content.contains("\"allDeclaredMethods\"")
                        || !content.contains("\"allPublicConstructors\"")
                        || !content.contains("\"<init>\""))
                .sorted()
                .toList();
        assertEquals(List.of(), missing,
                "classes do parse do JWS sem entrada em docker/phase12/google-reflect-config.json "
                        + "(Types.newInstance/Class.newInstance e getDeclaredFields quebram em "
                        + "Native: <init>() ausente / campos @Key invisiveis):\n"
                        + missing.stream().collect(Collectors.joining("\n"))
                        + "\nAdicione allDeclaredFields/Methods + allPublicConstructors/<init> p/ cada uma.");
        Path dockerfile = findProjectRoot().resolve("Dockerfile");
        String dockerContent = Files.readString(dockerfile, StandardCharsets.UTF_8);
        assertTrue(dockerContent.contains("google-reflect-config.json"),
                "Dockerfile sem -H:ReflectionConfigurationFiles apontando p/ google-reflect-config.json");
    }
}
