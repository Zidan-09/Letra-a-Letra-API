package com.letraaletra.api.shared.infrastructure.cache;

/** Falha de transporte/serializacao do cache. Nunca escapa do adapter. */
class CacheUnavailableException extends RuntimeException {

    CacheUnavailableException(String message) {
        super(message);
    }

    CacheUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
