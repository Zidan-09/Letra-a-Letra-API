package com.letraaletra.api.shared.infrastructure.presentation.dto.handlers;

import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * Falhas de leitura de corpo (ParameterHandler do RESTEasy Reactive)
 * NAO passam pelos {@code ExceptionMapper} JAX-RS padrao: a falha do
 * Jackson e encapsulada pelo framework como 400 antes do dispatch.
 * O {@code @ServerExceptionMapper} e o mecanismo do Quarkus REST para
 * mapear essas falhas.
 *
 * <p>Equivalencia Spring: {@code JsonProcessingException} ≈
 * {@code HttpMessageNotReadableException} → 400 {@code INVALID_INPUT}
 * "O corpo da requisição é inválido." (mesmo corpo da Fase 0).
 */
public class BodyReadExceptionMappers {

    private static final Logger LOG = Logger.getLogger(BodyReadExceptionMappers.class);

    @ServerExceptionMapper(JsonProcessingException.class)
    public RestResponse<Object> handleUnreadableBody(JsonProcessingException ex) {
        LOG.warnf("Unreadable body (server mapper): %s", ex.getMessage());
        return RestResponse.status(Status.BAD_REQUEST,
                new com.letraaletra.api.shared.infrastructure.presentation.dto.response.ErrorResponse(
                        false,
                        GlobalExceptionMappers.INVALID_INPUT_CODE,
                        GlobalExceptionMappers.INVALID_INPUT_MSG));
    }
}
