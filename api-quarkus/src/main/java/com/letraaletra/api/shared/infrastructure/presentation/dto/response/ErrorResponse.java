package com.letraaletra.api.shared.infrastructure.presentation.dto.response;

/**
 * Envelope de erro padrao da API — byte-identico ao do app Spring
 * (`com.letraaletra.api.shared.infrastructure.presentation.dto.response.ErrorResponse`).
 * Campos: success, code, message (ordem de serializacao preservada).
 */
public record ErrorResponse(
        boolean success,
        String code,
        String message
) {
}
