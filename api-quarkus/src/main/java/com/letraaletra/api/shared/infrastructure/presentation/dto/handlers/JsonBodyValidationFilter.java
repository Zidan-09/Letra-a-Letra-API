package com.letraaletra.api.shared.infrastructure.presentation.dto.handlers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Valida o corpo JSON quando ele e lido pelo framework.
 *
 * <p>Motivo: no RESTEasy Reactive, falhas de leitura do corpo sao
 * embrulhadas pelo {@code ParameterHandler} em
 * {@code WebApplicationException(cause, 400)} sem conservar acessivel
 * a causa Jackson — nenhum {@code ExceptionMapper} enxerga o erro de
 * parsing. O app Spring mapeia {@code HttpMessageNotReadableException}
 * → 400 {@code INVALID_INPUT}.
 *
 * <p>Estrategia: filtro {@code @PreMatching} embrulha o stream em um
 * {@link ValidatingInputStream} que, na primeira leitura, faz o parse
 * do JSON completo; em falha de sintaxe, lanca
 * {@link JsonProcessingException}, que cai no nosso
 * {@code ExceptionMapper<JsonProcessingException>} (400 {@code INVALID_INPUT}).
 * Em sucesso, serve os bytes originais ao framework. A leitura do
 * stream nao e forçada no filtro (o canal e reativo).
 */
@Provider
@PreMatching
@Priority(Priorities.USER)
public class JsonBodyValidationFilter implements ContainerRequestFilter {

    private static final Logger LOG = Logger.getLogger(JsonBodyValidationFilter.class);

    @Inject
    ObjectMapper objectMapper;

    @Override
    public void filter(ContainerRequestContext requestContext) {
        String contentType = requestContext.getHeaderString("Content-Type");
        if (contentType == null || !contentType.toLowerCase().contains("application/json")) {
            return;
        }
        InputStream entityStream = requestContext.getEntityStream();
        if (entityStream == null) {
            return;
        }
        requestContext.setEntityStream(new ValidatingInputStream(entityStream, objectMapper, requestDto(requestContext)));
    }

    private Class<?> requestDto(ContainerRequestContext requestContext) {
        // Em @PreMatching, getPath() retorna com barra inicial ("/offer").
        String path = requestContext.getUriInfo().getPath();
        if (path != null && path.startsWith("/")) {
            path = path.substring(1);
        }
        String method = requestContext.getMethod();
        // DTOs com primitivos obrigatórios (boolean/long/int) cuja
        // ausência o Spring classifica como INVALID_INPUT. Mantido
        // explícito para não var strong o classpath em runtime.
        if ("POST".equals(method) && "offer".equals(path)) {
            return com.letraaletra.api.features.offers.infrastructure.presentation.dto.request.RegisterOfferRequest.class;
        }
        return null;
    }

    /** Le tudo na primeira leitura, valida a sintaxe JSON e sinaliza falha de parse. */
    static final class ValidatingInputStream extends FilterInputStream {
        private final ObjectMapper mapper;
        private final Class<?> dtoType;
        private ByteArrayInputStream validated;
        private boolean initialized;

        ValidatingInputStream(InputStream in, ObjectMapper mapper, Class<?> dtoType) {
            super(in);
            this.mapper = mapper;
            this.dtoType = dtoType;
        }

        private void init() throws IOException {
            if (initialized) {
                return;
            }
            initialized = true;
            byte[] body = in.readAllBytes();
            if (body.length > 0) {
                try {
                    com.fasterxml.jackson.databind.JsonNode root =
                            mapper.readTree(new String(body, StandardCharsets.UTF_8));
                    // Paridade com o Jackson do Spring: DTO com campo
                    // primitivo obrigatorio ausente (ex.: boolean
                    // `repeatable` em RegisterOfferRequest) falha na
                    // desserializacao (HttpMessageNotReadable -> 400
                    // INVALID_INPUT) antes da Bean Validation. O
                    // RESTEasy desserializa com defaults e a validacao
                    // dispararia depois (INVALID_REQUEST).
                    if (dtoType != null && root != null && root.isObject()) {
                        for (java.lang.reflect.Field field : dtoType.getDeclaredFields()) {
                            if (!field.isSynthetic() && field.getType().isPrimitive()
                                    && !root.has(field.getName())) {
                                throw new com.fasterxml.jackson.core.JsonParseException(null,
                                        "Missing required primitive field '" + field.getName()
                                                + "' for " + dtoType.getSimpleName());
                            }
                        }
                    }
                } catch (JsonProcessingException ex) {
                    JsonBodyValidationFilter.LOG.warnf("Unreadable body (stream validation): %s", ex.getMessage());
                    // JsonProcessingException e IOException: propaga direto.
                    // O ParameterHandler embrulha em WebApplicationException(cause,400)
                    // conservando a causa na cadeia — ver GlobalExceptionMappers.
                    throw ex;
                }
            }
            validated = new ByteArrayInputStream(body);
        }

        @Override
        public int read() throws IOException {
            init();
            return validated.read();
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            init();
            return validated.read(b, off, len);
        }

        @Override
        public long skip(long n) throws IOException {
            init();
            return validated.skip(n);
        }

        @Override
        public int available() throws IOException {
            init();
            return validated.available();
        }
    }
}
