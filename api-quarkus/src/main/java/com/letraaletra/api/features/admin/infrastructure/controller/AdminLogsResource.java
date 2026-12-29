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
 * Port Quarkus do {@code FindAdminLogsController} Spring (onda 2): listagem e
 * download crus (sem envelope), raiz fixa {@code logs/admin} relativa ao CWD.
 */
@jakarta.ws.rs.Path("/admin/logs/admin")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class AdminLogsResource {

    private final Path root = Paths.get("logs", "admin");

    @Inject
    AdminChecker adminChecker;

    @Blocking
    @GET
    public List<String> findLogs(@Context RoutingContext context) throws IOException {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        if (!Files.exists(root)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(root)) {
            return stream
                    .filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .sorted(Comparator.naturalOrder())
                    .toList();
        }
    }

    @Blocking
    @GET
    @jakarta.ws.rs.Path("/{file}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response download(@Context RoutingContext context,
                             @PathParam("file") @NotBlank String file) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        adminChecker.check(principal, PermissionKey.LOGS, PermissionAction.VIEW);

        Path filePath = root.resolve(file).normalize();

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
