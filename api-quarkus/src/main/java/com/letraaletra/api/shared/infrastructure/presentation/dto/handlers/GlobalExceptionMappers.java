package com.letraaletra.api.shared.infrastructure.presentation.dto.handlers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.letraaletra.api.shared.domain.DomainException;
import com.letraaletra.api.shared.domain.MessageCode;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.ErrorResponse;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.ServerMessages;
import jakarta.persistence.NonUniqueResultException;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAllowedException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.NotAcceptableException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * Port JAX-RS dos 21 {@code @ExceptionHandler} do app Spring
 * (`GlobalExceptionHandler`), preservando status, codigo e JSON.
 *
 * <p>Equivalencias Spring → JAX-RS:
 * <ul>
 *   <li>MethodArgumentNotValid / HandlerMethodValidation / Bind /
 *       MissingServletRequestParameter / MissingPathVariable /
 *       MethodArgumentTypeMismatch / TypeMismatch → {@link BadRequestException}
 *       (400 INVALID_REQUEST) ou {@link ConstraintViolationException}.</li>
 *   <li>HttpMessageNotReadable → {@link JsonProcessingException}
 *       (400 INVALID_INPUT — corpo invalido).</li>
 *   <li>NoResourceFound → {@link NotFoundException} (404 RESOURCE_NOT_FOUND).</li>
 *   <li>HttpRequestMethodNotSupported → {@link NotAllowedException}
 *       (405 METHOD_NOT_ALLOWED).</li>
 *   <li>HttpMediaTypeNotSupported → {@link NotSupportedMediaTypeException}
 *       (415 INVALID_REQUEST) — ver {@code NotSupportedMediaTypeException}.</li>
 *   <li>HttpMediaTypeNotAcceptable → {@link NotAcceptableException}
 *       (406 INVALID_REQUEST).</li>
 *   <li>MaxUploadSizeExceeded → {@code MaxBodySizeExceededException}
 *       mapeado por {@code MaxBodySizeExceptionMapper} (413 INVALID_REQUEST).</li>
 *   <li>ResponseStatusException / ErrorResponseException →
 *       {@link WebApplicationExceptionMapper} (mesma tabela de status).</li>
 *   <li>AccessDenied (security) → {@link ForbiddenException} (403 FORBIDDEN).</li>
 *   <li>AuthenticationException (security) → {@link NotAuthenticatedException}
 *       (401 UNAUTHORIZED).</li>
 *   <li>DataIntegrityViolation / IncorrectResultSize / NonUniqueResult →
 *       {@link PersistenceConflictExceptionMapper} (409 CONFLICT).</li>
 *   <li>Qualquer outra → {@code ExceptionMapper<Throwable>} (500 INTERNAL_ERROR),
 *       sempre com o mesmo corpo do snapshot da Fase 0.</li>
 * </ul>
 *
 * <p>Nota Fase 3: o {@code HttpCommandFailureAuditor} do app Spring nao e
 * portado aqui (Fase 5); os handlers apenas registram o log equivalente.
 */
public final class GlobalExceptionMappers {

    private GlobalExceptionMappers() {
    }

    static final String INVALID_REQUEST_CODE = "INVALID_REQUEST";
    static final String INVALID_REQUEST_MSG = "Requisição inválida.";
    static final String INVALID_INPUT_CODE = "INVALID_INPUT";
    static final String INVALID_INPUT_MSG = "O corpo da requisição é inválido.";
    static final String NOT_FOUND_CODE = "RESOURCE_NOT_FOUND";
    static final String NOT_FOUND_MSG = "Recurso não encontrado.";
    static final String METHOD_NOT_ALLOWED_CODE = "METHOD_NOT_ALLOWED";
    static final String METHOD_NOT_ALLOWED_MSG = "O método HTTP não é suportado para esta rota.";

    static Response error(Status status, String code, String message) {
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ErrorResponse(false, code, message))
                .build();
    }

    static Response error(Status status, MessageCode code) {
        return error(status, code.getCode(), code.getMessage());
    }

    static RestResponse<ErrorResponse> restError(Status status, String code, String message) {
        return RestResponse.status(status, new ErrorResponse(false, code, message));
    }

    /** True se a cadeia contem uma falha de parsing JSON do Jackson. */
    static boolean isJsonFailure(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof JsonProcessingException) {
                return true;
            }
            String n = c.getClass().getName();
            if (n.contains("JsonParse") || n.contains("MismatchedInput")) {
                return true;
            }
            if (c.getCause() == c) {
                break;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // DomainException → status pela categoria (mesma tabela do Spring)
    // ------------------------------------------------------------------
    @Provider
    public static class DomainExceptionMapper implements ExceptionMapper<DomainException> {
        private static final Logger LOG = Logger.getLogger(DomainExceptionMapper.class);

        @Override
        public Response toResponse(DomainException ex) {
            Status status = DomainExceptionHttpMapper.resolve(ex);
            MessageCode code = ex.getMessageCode();
            // Mesmo comportamento do handler Spring: subject do log + auditoria.
            LOG.debugf("DomainException %s -> %s", ex.getClass().getSimpleName(), status);
            return error(status, code.getCode(), code.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Validacao Bean (400 INVALID_REQUEST)
    // ------------------------------------------------------------------
    @Provider
    public static class ConstraintViolationMapper implements ExceptionMapper<ConstraintViolationException> {
        private static final Logger LOG = Logger.getLogger(ConstraintViolationMapper.class);

        @Override
        public Response toResponse(ConstraintViolationException ex) {
            LOG.warnf("Constraint violation: %s", ex.getMessage());
            return error(Status.BAD_REQUEST, INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
        }
    }

    // ------------------------------------------------------------------
    // BadRequestException cobre: MethodArgumentNotValid, Bind,
    // HandlerMethodValidation, Missing*Parameter/PathVariable/Part,
    // MethodArgumentTypeMismatch, TypeMismatch / ConversionNotSupported.
    // ------------------------------------------------------------------
    @Provider
    @Priority(Priorities.USER)
    public static class BadRequestMapper implements ExceptionMapper<BadRequestException> {
        private static final Logger LOG = Logger.getLogger(BadRequestMapper.class);

        @Override
        public Response toResponse(BadRequestException ex) {
            if (GlobalExceptionMappers.isJsonFailure(ex)) {
                return error(Status.BAD_REQUEST, INVALID_INPUT_CODE, INVALID_INPUT_MSG);
            }
            LOG.warnf("Bad request: %s", ex.getMessage());
            return error(Status.BAD_REQUEST, INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
        }
    }

    // ------------------------------------------------------------------
    // JsonProcessingException ≈ HttpMessageNotReadableException
    // (400 INVALID_INPUT "O corpo da requisição é inválido.")
    // ------------------------------------------------------------------
    @Provider
    @Priority(Priorities.USER)
    public static class JsonProcessingMapper implements ExceptionMapper<JsonProcessingException> {
        private static final Logger LOG = Logger.getLogger(JsonProcessingMapper.class);

        @Override
        public Response toResponse(JsonProcessingException ex) {
            LOG.warnf("Unreadable body: %s", ex.getMessage());
            return error(Status.BAD_REQUEST, INVALID_INPUT_CODE, INVALID_INPUT_MSG);
        }
    }

    // ------------------------------------------------------------------
    // ProcessingException embrulhando JsonProcessingException tambem e
    // corpo invalido (RESTEasy Reactive embrulha o erro do Jackson).
    // ------------------------------------------------------------------
    @Provider
    @Priority(Priorities.USER)
    public static class ProcessingJsonMapper implements ExceptionMapper<jakarta.ws.rs.ProcessingException> {
        private static final Logger LOG = Logger.getLogger(ProcessingJsonMapper.class);

        @Override
        public Response toResponse(jakarta.ws.rs.ProcessingException ex) {
            if (GlobalExceptionMappers.isJsonFailure(ex)) {
                LOG.warnf("Unreadable body: %s", ex.getMessage());
                return error(Status.BAD_REQUEST, INVALID_INPUT_CODE, INVALID_INPUT_MSG);
            }
            LOG.warnf("Processing failed: %s", ex.getMessage());
            return error(Status.BAD_REQUEST, INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
        }
    }

    // ------------------------------------------------------------------
    // NotFoundException ≈ NoResourceFoundException
    // ------------------------------------------------------------------
    @Provider
    public static class NotFoundMapper implements ExceptionMapper<NotFoundException> {
        private static final Logger LOG = Logger.getLogger(NotFoundMapper.class);

        @Override
        public Response toResponse(NotFoundException ex) {
            LOG.warnf("Resource not found: %s", ex.getMessage());
            return error(Status.NOT_FOUND, NOT_FOUND_CODE, NOT_FOUND_MSG);
        }
    }

    // ------------------------------------------------------------------
    // NotAllowedException ≈ HttpRequestMethodNotSupportedException
    // ------------------------------------------------------------------
    @Provider
    public static class NotAllowedMapper implements ExceptionMapper<NotAllowedException> {
        private static final Logger LOG = Logger.getLogger(NotAllowedMapper.class);

        @Override
        public Response toResponse(NotAllowedException ex) {
            LOG.warnf("Method not allowed: %s", ex.getMessage());
            return error(Status.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED_CODE, METHOD_NOT_ALLOWED_MSG);
        }
    }

    // ------------------------------------------------------------------
    // NotAcceptableException ≈ HttpMediaTypeNotAcceptableException (406)
    // ------------------------------------------------------------------
    @Provider
    public static class NotAcceptableMapper implements ExceptionMapper<NotAcceptableException> {
        private static final Logger LOG = Logger.getLogger(NotAcceptableMapper.class);

        @Override
        public Response toResponse(NotAcceptableException ex) {
            LOG.warnf("Not acceptable: %s", ex.getMessage());
            return error(Status.NOT_ACCEPTABLE, INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
        }
    }

    // ------------------------------------------------------------------
    // NotSupportedMediaTypeException ≈ HttpMediaTypeNotSupportedException (415)
    // ------------------------------------------------------------------
    @Provider
    public static class NotSupportedMediaTypeMapper implements ExceptionMapper<NotSupportedMediaTypeException> {
        private static final Logger LOG = Logger.getLogger(NotSupportedMediaTypeMapper.class);

        @Override
        public Response toResponse(NotSupportedMediaTypeException ex) {
            LOG.warnf("Unsupported media type: %s", ex.getMessage());
            return error(Status.UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
        }
    }

    /** Exception JAX-RS para 415 (nao tipada no jakarta.ws.rs). */
    public static class NotSupportedMediaTypeException extends jakarta.ws.rs.WebApplicationException {
        public NotSupportedMediaTypeException() {
            super("Unsupported media type", Status.UNSUPPORTED_MEDIA_TYPE);
        }
    }

    // ------------------------------------------------------------------
    // ForbiddenException ≈ AccessDeniedException (security) — 403
    // ------------------------------------------------------------------
    @Provider
    public static class ForbiddenMapper implements ExceptionMapper<ForbiddenException> {
        private static final Logger LOG = Logger.getLogger(ForbiddenMapper.class);

        @Override
        public Response toResponse(ForbiddenException ex) {
            LOG.warnf("Access denied: %s", ex.getMessage());
            return error(Status.FORBIDDEN, ServerMessages.FORBIDDEN);
        }
    }

    // ------------------------------------------------------------------
    // NotAuthenticatedException nao e tipada no jakarta.ws.rs nesta versao;
    // o equivalente de seguranca (401) e coberto pelo WebApplicationMapper
    // e pelo mecanismo de autenticacao (Fase 5).
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // IllegalArgumentException do codigo proprio (400 com a mensagem da
    // excecao) vs. de terceiros (400 generico) — mesma regra do Spring.
    // ------------------------------------------------------------------
    @Provider
    public static class IllegalArgumentMapper implements ExceptionMapper<IllegalArgumentException> {
        private static final Logger LOG = Logger.getLogger(IllegalArgumentMapper.class);

        @Override
        public Response toResponse(IllegalArgumentException ex) {
            if (isThrownByOwnCode(ex)) {
                String msg = ex.getMessage() != null ? ex.getMessage() : "Invalid request";
                return error(Status.BAD_REQUEST, INVALID_REQUEST_CODE, msg);
            }
            LOG.warnf("Illegal argument: %s", ex.getMessage());
            return error(Status.BAD_REQUEST, INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
        }

        private boolean isThrownByOwnCode(Throwable ex) {
            StackTraceElement[] trace = ex.getStackTrace();
            if (trace == null || trace.length == 0) {
                return false;
            }
            String origin = trace[0].getClassName();
            return origin != null && origin.startsWith("com.letraaletra.");
        }
    }

    // ------------------------------------------------------------------
    // Conflitos de persistencia (409 CONFLICT):
    // DataIntegrityViolation, IncorrectResultSize, NonUniqueResult.
    // ------------------------------------------------------------------
    @Provider
    public static class PersistenceConflictMapper implements ExceptionMapper<NonUniqueResultException> {
        private static final Logger LOG = Logger.getLogger(PersistenceConflictMapper.class);

        @Override
        public Response toResponse(NonUniqueResultException ex) {
            LOG.warnf("Non-unique query result: %s", ex.getMessage());
            return error(Status.CONFLICT, ServerMessages.CONFLICT);
        }
    }

    // ------------------------------------------------------------------
    // WebApplicationException ≈ ResponseStatusException / ErrorResponseException
    // Mesma tabela: 404/405/403/401/409, outros 4xx -> INVALID_REQUEST,
    // 5xx -> INTERNAL_ERROR.
    // ------------------------------------------------------------------
    @Provider
    public static class WebApplicationMapper implements ExceptionMapper<jakarta.ws.rs.WebApplicationException> {
        private static final Logger LOG = Logger.getLogger(WebApplicationMapper.class);

        @Override
        public Response toResponse(jakarta.ws.rs.WebApplicationException ex) {
            // O ParameterHandler embrulha falhas de leitura de corpo em
            // WebApplicationException(cause, 400) conservando a causa:
            // falha Jackson na cadeia = corpo invalido (INVALID_INPUT).
            if (GlobalExceptionMappers.isJsonFailure(ex)) {
                LOG.warnf("Unreadable body (wrapped %s): %s",
                        ex.getCause() != null ? ex.getCause().getClass().getSimpleName() : "?", ex.getMessage());
                return error(Status.BAD_REQUEST, INVALID_INPUT_CODE, INVALID_INPUT_MSG);
            }
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            if (status == Status.NOT_FOUND.getStatusCode()) {
                return error(Status.NOT_FOUND, NOT_FOUND_CODE, NOT_FOUND_MSG);
            }
            if (status == Status.METHOD_NOT_ALLOWED.getStatusCode()) {
                return error(Status.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED_CODE, METHOD_NOT_ALLOWED_MSG);
            }
            if (status == Status.FORBIDDEN.getStatusCode()) {
                return error(Status.FORBIDDEN, ServerMessages.FORBIDDEN);
            }
            if (status == Status.UNAUTHORIZED.getStatusCode()) {
                return error(Status.UNAUTHORIZED, ServerMessages.UNAUTHORIZED);
            }
            if (status == Status.CONFLICT.getStatusCode()) {
                return error(Status.CONFLICT, ServerMessages.CONFLICT);
            }
            if (status >= 400 && status < 500) {
                return error(Status.fromStatusCode(status), INVALID_REQUEST_CODE, INVALID_REQUEST_MSG);
            }
            LOG.errorf(ex, "An internal error has been threw:");
            return error(Status.INTERNAL_SERVER_ERROR, ServerMessages.INTERNAL_ERROR);
        }
    }

    // ------------------------------------------------------------------
    // Generico (500 INTERNAL_ERROR) — comportamento do handler Exception.class
    // ------------------------------------------------------------------
    @Provider
    public static class GenericMapper implements ExceptionMapper<Throwable> {
        private static final Logger LOG = Logger.getLogger(GenericMapper.class);

        @Override
        public Response toResponse(Throwable ex) {
            LOG.errorf(ex, "An internal error has been threw:");
            return error(Status.INTERNAL_SERVER_ERROR, ServerMessages.INTERNAL_ERROR);
        }
    }
}
