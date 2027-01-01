package com.letraaletra.api.features.admin;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contrato HTTP de {@code GET /admin/info}: informacoes estaticas da API
 * acessiveis somente a administradores autenticados (sem permissao
 * granular adicional). Replica o padrao de {@code AdminContractTest}.
 */
@QuarkusTest
@DisplayName("GET /admin/info contract")
class ApiInfoContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    AdminRepository adminRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private Admin persistedAdmin(String password) {
        String s = suffix();
        Admin admin = Admin.restore(UUID.randomUUID(), "adm-" + s,
                "adm-" + s + "@t.local", passwordService.hash(password), UUID.randomUUID(), false,
                new Permissions(), LocalDateTime.now());
        adminRepository.save(admin);
        return admin;
    }

    private String adminToken(Admin admin) {
        return tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion());
    }

    private User persistedUser(String password) {
        String s = suffix();
        User user = User.create("usr-" + s, "usr-" + s + "@t.local", passwordService.hash(password), null);
        userRepository.save(user);
        return user;
    }

    @Test
    @DisplayName("admin (sem permissoes granulares) recebe as informacoes da API")
    void adminWithoutPermissionsCanAccessInfo() {
        Admin admin = persistedAdmin("pw-" + suffix());

        Response res = given()
                .header("Authorization", "Bearer " + adminToken(admin))
                .when().get("/admin/info")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.name", notNullValue())
                .body("data.version", notNullValue())
                .body("data.environment", equalTo("test"))
                .body("data.framework.name", equalTo("Quarkus"))
                .body("data.framework.version", notNullValue())
                .body("data.javaVersion", notNullValue())
                .body("data.database.engine", equalTo("postgresql"))
                .body("data.database.version", notNullValue())
                .body("data.startedAt", notNullValue())
                .body("data.uptimeSeconds", greaterThanOrEqualTo(0))
                .body("data.operatingSystem", notNullValue())
                .extract().response();

        assertEquals(Boolean.TRUE, res.jsonPath().getBoolean("success"));
        assertTrue(res.jsonPath().getString("data.version").contains("-SNAPSHOT")
                        || res.jsonPath().getString("data.version").matches("\\d+\\.\\d+\\.\\d+.*"),
                "versao deve vir de ${project.version} embutido no build: " + res.jsonPath().getString("data.version"));
    }

    @Test
    @DisplayName("usuario comum autenticado recebe 403")
    void regularUserIsForbidden() {
        User user = persistedUser("pw-" + suffix());
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/admin/info")
                .then()
                .statusCode(403)
                .body("success", equalTo(false));
    }

    @Test
    @DisplayName("sem token recebe 401 com corpo vazio")
    void noTokenIs401Empty() {
        given()
                .when().get("/admin/info")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }
}
