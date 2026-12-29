package com.letraaletra.api.shared.infrastructure.presentation;

import com.letraaletra.api.shared.domain.MessageCode;
import com.letraaletra.api.shared.domain.exception.NotFoundDomainException;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.ServerMessages;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Recursos de sondagem SOMENTE para o teste de contrato de erro da
 * Fase 3 (`ErrorContractTest`): disparam os caminhos dos mappers
 * (DomainException, validacao, JSON invalido, 404, 405) sem depender
 * dos endpoints reais (que chegam nas fases seguintes).
 *
 * <p>Remover quando os endpoints reais substituirem estes probes.
 */
@Path("/__error-probe")
public class ErrorProbeResource {

    enum ProbeNotFound implements MessageCode {
        GAME_NOT_FOUND("game not found");

        private final String message;

        ProbeNotFound(String message) {
            this.message = message;
        }

        @Override
        public String getCode() {
            return name();
        }

        @Override
        public String getMessage() {
            return message;
        }
    }

    static class NotFoundProbe extends NotFoundDomainException {
        NotFoundProbe() {
            super(ProbeNotFound.GAME_NOT_FOUND);
        }
    }

    public record ProbeBody(@NotBlank String name) {
    }

    @GET
    @Path("/domain-not-found")
    @Produces(MediaType.APPLICATION_JSON)
    public String domainNotFound() {
        throw new NotFoundProbe();
    }

    @POST
    @Path("/validate")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public String validate(@Valid ProbeBody body) {
        return body.name();
    }

    @GET
    @Path("/illegal-own")
    @Produces(MediaType.APPLICATION_JSON)
    public String illegalOwn() {
        throw new IllegalArgumentException("probe illegal argument");
    }
}
