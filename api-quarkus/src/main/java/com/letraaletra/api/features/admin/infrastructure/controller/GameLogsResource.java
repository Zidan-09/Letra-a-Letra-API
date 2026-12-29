package com.letraaletra.api.features.admin.infrastructure.controller;

import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Port Quarkus do {@code FindGameLogsController} Spring (onda 2): datas/games/
 * arquivos crus (sem envelope) + download manual 404, raiz {@code logs/game}.
 * O literal {@code /untracked} vence {@code /{date}} por especificidade JAX-RS.
 */
@jakarta.ws.rs.Path("/admin/logs/game")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class GameLogsResource {

    private final Path root = Paths.get("logs", "game");

    @Inject
    AdminChecker adminChecker;

    @Blocking
    @GET
    public List<String> findDates(@Context RoutingContext context) throws IOException {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        if (!Files.exists(root)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(root)) {
            return stream
                    .filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> !name.equals("untracked"))
                    .sorted(Comparator.reverseOrder())
                    .toList();
        }
    }

    @Blocking
    @GET
    @jakarta.ws.rs.Path("/{date}")
    public List<String> findGames(@Context RoutingContext context,
                                  @PathParam("date") @NotBlank String date) throws IOException {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        Path directory = root.resolve(date).normalize();

        validatePath(directory);

        if (!Files.exists(directory)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(directory)) {
            return stream
                    .filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .sorted()
                    .toList();
        }
    }

    @Blocking
    @GET
    @jakarta.ws.rs.Path("/{date}/{gameId}")
    public List<String> findFiles(@Context RoutingContext context,
                                  @PathParam("date") @NotBlank String date,
                                  @PathParam("gameId") @NotBlank String gameId) throws IOException {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        Path directory = root.resolve(date).resolve(gameId).normalize();

        validatePath(directory);

        if (!Files.exists(directory)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(directory)) {
            return stream
                    .filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .sorted()
                    .toList();
        }
    }

    @Blocking
    @GET
    @jakarta.ws.rs.Path("/{date}/{gameId}/{file}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response download(@Context RoutingContext context,
                             @PathParam("date") @NotBlank String date,
                             @PathParam("gameId") @NotBlank String gameId,
                             @PathParam("file") @NotBlank String file) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        Path filePath = root.resolve(date).resolve(gameId).resolve(file).normalize();

        validatePath(filePath);

        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        return Response.ok(filePath.toFile())
                .header("Content-Disposition", "attachment; filename=\"" + file + "\"")
                .build();
    }

    @Blocking
    @GET
    @jakarta.ws.rs.Path("/untracked")
    public List<String> findLogs(@Context RoutingContext context) throws IOException {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        if (!Files.exists(root.resolve("untracked"))) {
            return List.of();
        }

        Path directory = root.resolve("untracked").normalize();

        validatePath(directory);

        if (!Files.exists(directory)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(directory)) {
            return stream
                    .filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .sorted()
                    .toList();
        }
    }

    @Blocking
    @GET
    @jakarta.ws.rs.Path("/untracked/{file}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response downloadUntracked(@Context RoutingContext context,
                                      @PathParam("file") @NotBlank String file) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        Path filePath = root.resolve("untracked").resolve(file).normalize();

        validatePath(filePath);

        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        return Response.ok(filePath.toFile())
                .header("Content-Disposition", "attachment; filename=\"" + file + "\"")
                .build();
    }

    private void validatePath(Path path) {
        Path normalizedRoot = root.toAbsolutePath().normalize();

        if (!path.toAbsolutePath().normalize().startsWith(normalizedRoot)) {
            throw new IllegalArgumentException("Invalid path.");
        }
    }
}
