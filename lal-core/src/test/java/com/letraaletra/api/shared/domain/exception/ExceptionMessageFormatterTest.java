package com.letraaletra.api.shared.domain.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("ExceptionMessageFormatter")
class ExceptionMessageFormatterTest {

    @Test
    @DisplayName("retorna a mensagem quando presente")
    void returnsMessageWhenPresent() {
        assertEquals("it is not your turn",
                ExceptionMessageFormatter.format(new IllegalStateException("it is not your turn")));
    }

    @Test
    @DisplayName("retorna o nome simples da classe quando a mensagem é null")
    void returnsSimpleClassNameWhenMessageIsNull() {
        assertEquals("UnsupportedOperationException",
                ExceptionMessageFormatter.format(new UnsupportedOperationException()));
    }

    @Test
    @DisplayName("retorna o nome simples da classe quando a mensagem está em branco")
    void returnsSimpleClassNameWhenMessageIsBlank() {
        assertEquals("IllegalStateException",
                ExceptionMessageFormatter.format(new IllegalStateException("   ")));
    }

    @Test
    @DisplayName("rejeita throwable null")
    void rejectsNullThrowable() {
        assertThrows(NullPointerException.class, () -> ExceptionMessageFormatter.format(null));
    }
}
