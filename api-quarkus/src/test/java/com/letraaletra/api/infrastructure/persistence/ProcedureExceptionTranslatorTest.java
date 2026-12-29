package com.letraaletra.api.infrastructure.persistence;

import com.letraaletra.api.features.inventory.domain.exception.DuplicateUniqueItemException;
import com.letraaletra.api.features.inventory.domain.exception.InapplicableContextException;
import com.letraaletra.api.features.inventory.domain.exception.InsufficientQuantityException;
import com.letraaletra.api.features.inventory.domain.exception.InvalidQuantityException;
import com.letraaletra.api.features.inventory.domain.exception.ItemNotAvailableException;
import com.letraaletra.api.features.inventory.domain.exception.ItemNotOwnedException;
import com.letraaletra.api.features.inventory.domain.exception.MaxStackExceededException;
import com.letraaletra.api.features.inventory.domain.exception.NonConsumableItemException;
import com.letraaletra.api.features.inventory.domain.exception.NonEquipableItemException;
import com.letraaletra.api.features.items.domain.exception.ItemNotFoundException;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Fase 4: port do {@code ProcedureExceptionTranslatorTest} Spring
 * (DataAccessException -> PersistenceException/SQLException, mesmos SQLStates).
 */
@DisplayName("ProcedureExceptionTranslator (Quarkus)")
class ProcedureExceptionTranslatorTest {

    private RuntimeException translate(String state, String message) {
        SQLException sql = new SQLException(message, state);
        PersistenceException ex = new PersistenceException("task", sql);
        return ProcedureExceptionTranslator.translate(ex);
    }

    @Test
    @DisplayName("deve traduzir os codigos P0015-P0024")
    void shouldTranslateItemCodes() {
        Map<String, Class<? extends RuntimeException>> expected = Map.of(
                "P0015", ItemNotFoundException.class,
                "P0016", DuplicateUniqueItemException.class,
                "P0017", ItemNotAvailableException.class,
                "P0018", MaxStackExceededException.class,
                "P0019", InvalidQuantityException.class,
                "P0020", NonConsumableItemException.class,
                "P0021", NonEquipableItemException.class,
                "P0022", InsufficientQuantityException.class,
                "P0023", InapplicableContextException.class,
                "P0024", ItemNotOwnedException.class
        );

        expected.forEach((state, type) ->
                assertInstanceOf(type, translate(state, "ERROR: " + type.getSimpleName()),
                        "state " + state + " deve mapear para " + type.getSimpleName()));
    }

    @Test
    @DisplayName("deve preservar traducao por mensagem e repassar codigos desconhecidos")
    void shouldPreserveMessageFallbackAndUnknown() {
        assertInstanceOf(ItemNotFoundException.class,
                translate(null, "ERROR: ItemNotFound"));

        PersistenceException unknown = new PersistenceException("task",
                new SQLException("ERROR: SomethingElse", "P9999"));
        assertSame(unknown, ProcedureExceptionTranslator.translate(unknown));
    }
}
