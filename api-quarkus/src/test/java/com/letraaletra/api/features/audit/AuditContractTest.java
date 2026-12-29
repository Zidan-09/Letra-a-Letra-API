package com.letraaletra.api.features.audit;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditActorType;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.features.audit.domain.repository.SaveAuditEvent;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Contrato HTTP da onda 2 da Fase 7 (feature audit) contra o Postgres real:
 * semeia {@link AuditEvent} via {@link SaveAuditEvent} e exercita os 3 GETs
 * ({@code /admin/audit} com filtros + direction, {@code /user/{id}},
 * {@code /resource/{type}/{id}}), clamp manual e paridade 401/403.
 */
@QuarkusTest
@DisplayName("Audit contract (onda 2, Fase 7)")
class AuditContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    UserRepository userRepository;

    @Inject
    AdminRepository adminRepository;

    @Inject
    SaveAuditEvent saveAuditEvent;

    @Inject
    PasswordService passwordService;

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private Permissions allPermissions() {
        Permissions permissions = new Permissions();
        for (PermissionKey key : PermissionKey.values()) {
            permissions.set(new Permission(key, Set.of(
                    PermissionAction.VIEW, PermissionAction.CREATE, PermissionAction.EDIT,
                    PermissionAction.DELETE, PermissionAction.TOGGLE)));
        }
        return permissions;
    }

    private Admin persistedSuperAdmin() {
        String s = suffix();
        Admin admin = Admin.restore(UUID.randomUUID(), "adm-" + s,
                "adm-" + s + "@t.local", passwordService.hash("pw-" + s), UUID.randomUUID(), true,
                allPermissions(), LocalDateTime.now());
        adminRepository.save(admin);
        return admin;
    }

    private User persistedUser(String username, String password) {
        User user = User.create(username, username + "@t.local", passwordService.hash(password), null);
        userRepository.save(user);
        return user;
    }

    /** Semeia um evento ECONOMY/WALLET_CREDITED para o usuario dado. */
    private UUID seedCredit(User user, String correlationMark) {
        UUID eventId = UUID.randomUUID();
        AuditEvent event = AuditEvent.builder()
                .eventId(eventId)
                .occurredAt(Instant.now())
                .category(AuditCategory.ECONOMY)
                .eventType(AuditEventType.WALLET_CREDITED)
                .actor(new AuditActor(AuditActorType.USER, user.getUserId(), user.getUsername()))
                .targetUserId(user.getUserId())
                .resourceType(AuditResourceType.WALLET)
                .resourceId(user.getUserId().toString())
                .correlationId(correlationMark)
                .sourceType(AuditSourceType.SYSTEM)
                .sourceDetail("AUDIT_CONTRACT_TEST")
                .build();
        saveAuditEvent.save(event);
        return eventId;
    }

    @Test
    @DisplayName("GET /admin/audit filtra por targetUserId/eventType e devolve o evento semeado")
    void getAuditEventsFiltered() {
        String s = suffix();
        Admin admin = persistedSuperAdmin();
        User user = persistedUser("aud" + s, "pw-" + s);
        UUID eventId = seedCredit(user, "corr-" + s);

        given()
                .header("Authorization", "Bearer " + tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion()))
                .when().get("/admin/audit?targetUserId=" + user.getUserId()
                        + "&eventType=WALLET_CREDITED&category=ECONOMY&page=0&size=20")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.eventId", hasItem(eventId.toString()))
                .body("data.content.category", hasItem("ECONOMY"))
                .body("data.content.eventType", hasItem("WALLET_CREDITED"));

        // correlationId isolado tambem casa (filtro exato)
        given()
                .header("Authorization", "Bearer " + tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion()))
                .when().get("/admin/audit?correlationId=corr-" + s)
                .then()
                .statusCode(200)
                .body("data.content.eventId", hasItem(eventId.toString()));

        // filtro sem casamento -> vazio
        given()
                .header("Authorization", "Bearer " + tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion()))
                .when().get("/admin/audit?targetUserId=" + user.getUserId() + "&eventType=WALLET_DEBITED")
                .then()
                .statusCode(200)
                .body("data.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("GET /admin/audit/user/{id} e /resource/WALLET/{id} devolvem o historico")
    void userAndResourceHistory() {
        String s = suffix();
        Admin admin = persistedSuperAdmin();
        User user = persistedUser("ahr" + s, "pw-" + s);
        UUID eventId = seedCredit(user, "hist-" + s);
        String adm = tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/admin/audit/user/" + user.getUserId() + "?eventType=WALLET_CREDITED&page=0&size=20")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.eventId", hasItem(eventId.toString()));

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/admin/audit/resource/WALLET/" + user.getUserId() + "?page=0&size=20")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.eventId", hasItem(eventId.toString()))
                .body("data.content.resourceType", hasItem("WALLET"));
    }

    @Test
    @DisplayName("paginacao manual: size>50 clampa para 50 no endpoint principal")
    void manualClamp() {
        Admin admin = persistedSuperAdmin();
        String adm = tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/admin/audit?size=999&page=-2")
                .then()
                .statusCode(200)
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(50));
    }

    @Test
    @DisplayName("sem token -> 401 vazio; token de usuario -> 403; resource invalido -> 500 (paridade Spring)")
    void authParity() {
        given()
                .when().get("/admin/audit")
                .then()
                .statusCode(401)
                .body(equalTo(""));

        String s = suffix();
        User user = persistedUser("afb" + s, "pw-" + s);
        given()
                .header("Authorization", "Bearer " + tokenService.generateUserToken(user.getUserId(), user.getTokenVersion()))
                .when().get("/admin/audit")
                .then()
                .statusCode(403);

        // InvalidAuditResourceTypeException e RuntimeException puro (nao
        // DomainException): no Spring cai no @ExceptionHandler(Exception.class)
        // generico -> 500 INTERNAL_ERROR. Paridade, nao 400.
        Admin admin = persistedSuperAdmin();
        given()
                .header("Authorization", "Bearer " + tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion()))
                .when().get("/admin/audit/resource/NAO_EXISTE/x")
                .then()
                .statusCode(500)
                .body("code", equalTo("INTERNAL_ERROR"));
    }

    @Test
    @DisplayName("AuditEventResponse expoe os campos principais do evento")
    void responseShape() {
        String s = suffix();
        Admin admin = persistedSuperAdmin();
        User user = persistedUser("ash" + s, "pw-" + s);
        UUID eventId = seedCredit(user, "shape-" + s);

        Response res = given()
                .header("Authorization", "Bearer " + tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion()))
                .when().get("/admin/audit?correlationId=shape-" + s)
                .then()
                .statusCode(200)
                .extract().response();

        String body = res.asString();
        org.junit.jupiter.api.Assertions.assertTrue(body.contains(eventId.toString()), body);
        org.junit.jupiter.api.Assertions.assertNotNull(res.jsonPath().getString("data.content[0].occurredAt"));
        org.junit.jupiter.api.Assertions.assertNotNull(res.jsonPath().getString("data.content[0].actorType"));
    }
}
