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
        requestContext.setEntityStream(new ValidatingInputStream(entityStream, objectMapper));
    }

    /** Le tudo na primeira leitura, valida a sintaxe JSON e sinaliza falha de parse. */
    static final class ValidatingInputStream extends FilterInputStream {
        private final ObjectMapper mapper;
        private ByteArrayInputStream validated;
        private boolean initialized;

        ValidatingInputStream(InputStream in, ObjectMapper mapper) {
            super(in);
            this.mapper = mapper;
        }

        private void init() throws IOException {
            if (initialized) {
                return;
            }
            initialized = true;
            byte[] body = in.readAllBytes();
            if (body.length > 0) {
                try {
                    mapper.readTree(new String(body, StandardCharsets.UTF_8));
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
