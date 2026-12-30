package com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity;

import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
@Getter
@Setter
public class AdminPermissionId implements Serializable {

    // @Column explicito: sem ele, o Hibernate do Quarkus usa o nome do
    // campo ("adminId") em vez do snake_case fisico ("admin_id") — o
    // Spring resolvia via naming strategy fisico, o Quarkus nao. Em
    // producao (generation=validate) isso quebrava o boot.
    @Column(name = "admin_id")
    private UUID adminId;

    @Enumerated(EnumType.STRING)
    @Column(name = "permission_key")
    private PermissionKey permissionKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "action")
    private PermissionAction action;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AdminPermissionId that)) return false;
        return Objects.equals(adminId, that.adminId) &&
                Objects.equals(permissionKey, that.permissionKey) &&
                Objects.equals(action, that.action);
    }

    @Override
    public int hashCode() {
        return Objects.hash(adminId, permissionKey, action);
    }
}
