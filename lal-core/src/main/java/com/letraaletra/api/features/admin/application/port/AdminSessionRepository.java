package com.letraaletra.api.features.admin.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminSessionRepository {
    void save(AdminSessionHandle session);
    Optional<AdminSessionHandle> findByAdminId(UUID adminId);
    Optional<AdminSessionHandle> find(String sessionId);
    void remove(AdminSessionHandle session);
    List<AdminSessionHandle> get();
}
