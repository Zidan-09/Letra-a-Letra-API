package com.letraaletra.api.features.admin;

import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminPermissionId;
import jakarta.persistence.Column;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Regressão do cutover Fase 13: {@code AdminPermissionId.adminId} sem
 * {@code @Column} virava a coluna literal {@code adminId} (quoted) no
 * Hibernate do Quarkus e quebrava o boot em {@code generation=validate} —
 * o schema físico é {@code admin_id}. Os testes da suíte rodam com
 * {@code generation=none}, então este teste fixa o mapeamento.
 */
class AdminPermissionSchemaTest {

    @Test
    @DisplayName("AdminPermissionId mapeia as colunas físicas do schema (admin_id/permission_key/action)")
    void adminPermissionIdMapsPhysicalColumns() throws Exception {
        assertColumnName("adminId", "admin_id");
        assertColumnName("permissionKey", "permission_key");
        assertColumnName("action", "action");
    }

    private void assertColumnName(String fieldName, String expectedColumn) throws Exception {
        Field field = AdminPermissionId.class.getDeclaredField(fieldName);
        Column column = field.getAnnotation(Column.class);
        assertNotNull(column, "campo " + fieldName + " sem @Column");
        assertEquals(expectedColumn, column.name(), "coluna de " + fieldName);
    }
}
