package com.letraaletra.api.shared.infrastructure.presentation;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Recursos de sondagem SOMENTE para os testes de seguranca da Fase 5
 * (`SecurityContractTest`): exercitam permitAll/authenticated sem depender
 * dos endpoints reais (que chegam nas fases seguintes). Remover quando os
 * endpoints reais substituirem estes probes.
 */
@Path("/__security-probe")
public class SecurityProbeResource {

    @PermitAll
    @GET
    @Path("/public")
    @Produces(MediaType.APPLICATION_JSON)
    public String publicPing() {
        return "public";
    }

    @Authenticated
    @POST
    @Path("/user-auth")
    @Produces(MediaType.APPLICATION_JSON)
    public String userAuth() {
        return "authed";
    }

    @Authenticated
    @GET
    @Path("/protected")
    @Produces(MediaType.APPLICATION_JSON)
    public String protectedPing() {
        return "protected";
    }
}
