package com.letraaletra.api.shared.domain.exception;

import java.util.Objects;

public final class ExceptionMessageFormatter {

    private ExceptionMessageFormatter() {
    }

    public static String format(Throwable throwable) {
        Objects.requireNonNull(throwable, "throwable must not be null");

        String message = throwable.getMessage();

        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }

        return message;
    }
}
