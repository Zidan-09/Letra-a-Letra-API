package com.letraaletra.api.features.user;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@DisplayName("Guest user contract")
class GuestUserContractTest {

    @Inject
    UserRepository userRepository;

    @Test
    @DisplayName("emails sao normalizados (trim+lowercase) em create, login, link email e link google")
    void emailsAreNormalized() {
        String s = suffix();
        String password = "pw-" + s;

        String createdEmail = "Norm-" + s + "@T.Local";
        Response created = given()
                .contentType("application/json")
                .body(Map.of("email", createdEmail, "password", password))
                .when().post("/user")
                .then()
                .statusCode(201)
                .extract().response();
        String createdId = created.jsonPath().getString("data.id");

        Response login = given()
                .contentType("application/json")
                .body(Map.of("email", createdEmail.toUpperCase(), "password", password))
                .when().post("/user/auth")
                .then()
                .statusCode(200)
                .body("data.id", equalTo(createdId))
                .extract().response();
        String loginToken = login.jsonPath().getString("data.token");

        getMyProfile(loginToken).then()
                .body("data.user.email", equalTo("norm-" + s + "@t.local"));

        Response guest = createGuest();
        String guestId = guest.jsonPath().getString("data.id");
        String guestToken = guest.jsonPath().getString("data.token");
        String linkMedia = "LinkNorm-" + s + "@T.Local";

        Response linked = linkEmail(guestToken, linkMedia, password);
        linked.then()
                .statusCode(200)
                .body("data.email", equalTo("linknorm-" + s + "@t.local"));

        Response relogin = given()
                .contentType("application/json")
                .body(Map.of("email", linkMedia.toUpperCase(), "password", password))
                .when().post("/user/auth")
                .then()
                .statusCode(200)
                .body("data.id", equalTo(guestId))
                .extract().response();
        assertSuccessEnvelope(relogin);

        Response guest2 = createGuest();
        String guest2Token = guest2.jsonPath().getString("data.token");
        String googleId = "gsub-norm-" + s;

        Response linkedGoogle = linkGoogle(guest2Token, googleToken("Gnorm-" + s + "@T.Local", googleId));
        linkedGoogle.then()
                .statusCode(200)
                .body("data.email", equalTo("gnorm-" + s + "@t.local"));
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private void assertSuccessEnvelope(Response response) {
        assertEquals(Boolean.TRUE, response.jsonPath().getBoolean("success"));
    }

    private Response createGuest() {
        return given()
                .contentType("application/json")
                .when().post("/user/auth/guest")
                .then()
                .statusCode(201)
                .body("success", equalTo(true))
                .body("data.id", notNullValue())
                .body("data.token", notNullValue())
                .body("data.refreshToken", notNullValue())
                .extract().response();
    }

    private Response getMyProfile(String token) {
        return given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user/me")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .extract().response();
    }

    private Response linkEmail(String token, String email, String password) {
        return given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(Map.of("email", email, "password", password))
                .when().post("/user/link/email");
    }

    private Response linkGoogle(String token, String googleToken) {
        return given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(Map.of("token", googleToken))
                .when().post("/user/link/google");
    }

    private String googleToken(String email, String googleId) {
        return TestGoogleTokenService.VALID_PREFIX + email + ";" + googleId + ";true";
    }

    @Test
    @DisplayName("POST /user/auth/guest cria convidado; GET /user/me mostra GUEST e email nulo")
    void createGuestAndProfile() {
        Response guest = createGuest();
        assertSuccessEnvelope(guest);

        String id = guest.jsonPath().getString("data.id");
        String token = guest.jsonPath().getString("data.token");

        Response profile = getMyProfile(token);
        profile.then()
                .body("data.user.userId", equalTo(id))
                .body("data.user.email", nullValue())
                .body("data.user.accountType", equalTo("GUEST"));

        Response profileAgain = getMyProfile(token);
        profileAgain.then()
                .body("data.user.accountType", equalTo("GUEST"));
    }

    @Test
    @DisplayName("refresh do convidado rotaciona e mantem o id; reuso apos rotacao -> 401")
    void guestRefreshRotatesAndRejectsReuse() {
        Response guest = createGuest();
        String id = guest.jsonPath().getString("data.id");
        String refreshToken = guest.jsonPath().getString("data.refreshToken");

        Response refreshed = given()
                .contentType("application/json")
                .body(Map.of("refreshToken", refreshToken))
                .when().post("/user/auth/refresh")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.id", equalTo(id))
                .body("data.token", notNullValue())
                .body("data.refreshToken", notNullValue())
                .extract().response();

        String newRefreshToken = refreshed.jsonPath().getString("data.refreshToken");
        assertTrue(newRefreshToken != null && !newRefreshToken.isBlank());
        assertTrue(!newRefreshToken.equals(refreshToken));

        Response profile = getMyProfile(refreshed.jsonPath().getString("data.token"));
        profile.then()
                .body("data.user.userId", equalTo(id))
                .body("data.user.accountType", equalTo("GUEST"));
    }

    @Test
    @DisplayName("link email preserva id e carteira; login com email+senha cai no mesmo id")
    void linkEmailPreservesIdAndWalletThenLoginSameId() {
        Response guest = createGuest();
        String id = guest.jsonPath().getString("data.id");
        String token = guest.jsonPath().getString("data.token");

        User user = userRepository.find(UUID.fromString(id)).orElseThrow();
        long coinsBefore = user.getWallet().getBalance().coins();
        long gemsBefore = user.getWallet().getBalance().gems();
        int matchesBefore = user.getStats().getTotalMatches();

        String s = suffix();
        String email = "glink-" + s + "@t.local";
        String password = "pw-" + s;

        Response linked = linkEmail(token, email, password);
        linked.then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.accountType", equalTo("EMAIL_PASSWORD"))
                .body("data.email", equalTo(email));
        assertSuccessEnvelope(linked);

        Response profile = getMyProfile(token);
        profile.then()
                .body("data.user.userId", equalTo(id))
                .body("data.user.email", equalTo(email))
                .body("data.user.accountType", equalTo("EMAIL_PASSWORD"))
                .body("data.user.wallet.coins", equalTo(Math.toIntExact(coinsBefore)))
                .body("data.user.stats.totalMatches", equalTo(matchesBefore));

        Response login = given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", password))
                .when().post("/user/auth")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.id", equalTo(id))
                .extract().response();
        assertSuccessEnvelope(login);

        User after = userRepository.find(UUID.fromString(id)).orElseThrow();
        assertEquals(coinsBefore, after.getWallet().getBalance().coins());
        assertEquals(gemsBefore, after.getWallet().getBalance().gems());
        assertEquals(matchesBefore, after.getStats().getTotalMatches());
    }

    @Test
    @DisplayName("link email em conta permanente -> 409 ACCOUNT_NOT_GUEST (email e google)")
    void linkEmailOnPermanentReturns409() {
        String s = suffix();
        String email = "perm-" + s + "@t.local";
        String password = "pw-" + s;

        Response created = given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", password))
                .when().post("/user")
                .then()
                .statusCode(201)
                .extract().response();

        String token = given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", password))
                .when().post("/user/auth")
                .then()
                .statusCode(200)
                .extract().response()
                .jsonPath().getString("data.token");

        Response denied = linkEmail(token, "other-" + s + "@t.local", "pw-" + s);
        denied.then()
                .statusCode(409)
                .body("success", equalTo(false))
                .body("code", equalTo("ACCOUNT_NOT_GUEST"));

        Response deniedGoogle = linkGoogle(token, googleToken("g-" + s + "@t.local", "gsub-perm-" + s));
        deniedGoogle.then()
                .statusCode(409)
                .body("success", equalTo(false))
                .body("code", equalTo("ACCOUNT_NOT_GUEST"));

        Response profile = getMyProfile(token);
        profile.then()
                .body("data.user.accountType", equalTo("EMAIL_PASSWORD"));
    }

    @Test
    @DisplayName("userId forjado no body e ignorado: vincula somente a conta do principal")
    void forgedUserIdInBodyIsIgnored() {
        Response guestA = createGuest();
        Response guestB = createGuest();
        String idA = guestA.jsonPath().getString("data.id");
        String idB = guestB.jsonPath().getString("data.id");
        String tokenA = guestA.jsonPath().getString("data.token");
        String tokenB = guestB.jsonPath().getString("data.token");

        String s = suffix();
        String email = "forge-" + s + "@t.local";

        Response linked = given()
                .header("Authorization", "Bearer " + tokenA)
                .contentType("application/json")
                .body(Map.of("email", email, "password", "pw-" + s, "userId", idB))
                .when().post("/user/link/email")
                .then()
                .statusCode(400)
                .extract().response();

        Response profileB = getMyProfile(tokenB);
        profileB.then()
                .body("data.user.userId", equalTo(idB))
                .body("data.user.email", nullValue())
                .body("data.user.accountType", equalTo("GUEST"));

        Response linkedClean = linkEmail(tokenA, email, "pw-" + s);
        linkedClean.then()
                .statusCode(200)
                .body("data.accountType", equalTo("EMAIL_PASSWORD"));

        Response profileA = getMyProfile(tokenA);
        profileA.then()
                .body("data.user.userId", equalTo(idA))
                .body("data.user.accountType", equalTo("EMAIL_PASSWORD"));
    }

    @Test
    @DisplayName("email ja cadastrado -> 409; senha curta -> 400; sem token -> 401")
    void emailTakenShortPasswordAndMissingToken() {
        String s = suffix();
        String takenEmail = "taken-" + s + "@t.local";

        given()
                .contentType("application/json")
                .body(Map.of("email", takenEmail, "password", "pw-" + s))
                .when().post("/user")
                .then()
                .statusCode(201);

        Response guest = createGuest();
        String token = guest.jsonPath().getString("data.token");

        Response conflict = linkEmail(token, takenEmail, "pw-" + s);
        conflict.then()
                .statusCode(409)
                .body("success", equalTo(false))
                .body("code", equalTo("EMAIL_ALREADY_IN_USE"));

        Response invalid = linkEmail(token, "ok-" + s + "@t.local", "short");
        invalid.then()
                .statusCode(400)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_REQUEST"));

        given()
                .contentType("application/json")
                .body(Map.of("email", "nobody-" + s + "@t.local", "password", "pw-" + s))
                .when().post("/user/link/email")
                .then()
                .statusCode(401);
    }

    @Test
    @DisplayName("repetir qualquer link apos vincular -> 409")
    void secondLinkReturns409() {
        Response guest = createGuest();
        String token = guest.jsonPath().getString("data.token");

        String s = suffix();
        Response linked = linkEmail(token, "twice-" + s + "@t.local", "pw-" + s);
        linked.then()
                .statusCode(200)
                .body("data.accountType", equalTo("EMAIL_PASSWORD"));

        Response secondEmail = linkEmail(token, "twice2-" + s + "@t.local", "pw-" + s);
        secondEmail.then()
                .statusCode(409)
                .body("success", equalTo(false))
                .body("code", equalTo("ACCOUNT_NOT_GUEST"));

        Response secondGoogle = linkGoogle(token, googleToken("g2-" + s + "@t.local", "gsub-twice-" + s));
        secondGoogle.then()
                .statusCode(409)
                .body("success", equalTo(false))
                .body("code", equalTo("ACCOUNT_NOT_GUEST"));
    }

    @Test
    @DisplayName("link google valido -> 200 GOOGLE; login google subsequente cai no mesmo id")
    void linkGoogleSuccessAndLoginSameId() {
        Response guest = createGuest();
        String id = guest.jsonPath().getString("data.id");
        String token = guest.jsonPath().getString("data.token");

        String s = suffix();
        String email = "gg-" + s + "@t.local";
        String googleId = "gsub-ok-" + s;

        Response linked = linkGoogle(token, googleToken(email, googleId));
        linked.then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.accountType", equalTo("GOOGLE"))
                .body("data.email", equalTo(email));
        assertSuccessEnvelope(linked);

        Response login = given()
                .contentType("application/json")
                .body(Map.of("token", googleToken(email, googleId)))
                .when().post("/user/auth/google")
                .then()
                .statusCode(200)
                .body("data.id", equalTo(id))
                .extract().response();
        assertSuccessEnvelope(login);

        Response profile = getMyProfile(token);
        profile.then()
                .body("data.user.accountType", equalTo("GOOGLE"))
                .body("data.user.email", equalTo(email));
    }

    @Test
    @DisplayName("googleId de outro usuario -> 409 GOOGLE_ALREADY_IN_USE; idToken invalido -> 401; nao verificado -> 401")
    void linkGoogleConflictsAndInvalidToken() {
        String s = suffix();
        String email = "gdup-" + s + "@t.local";
        String googleId = "gsub-dup-" + s;

        Response existingGuest = createGuest();
        String existingToken = existingGuest.jsonPath().getString("data.token");
        Response linkedExisting = linkGoogle(existingToken, googleToken(email, googleId));
        linkedExisting.then()
                .statusCode(200)
                .body("data.accountType", equalTo("GOOGLE"));

        Response otherGuest = createGuest();
        String otherToken = otherGuest.jsonPath().getString("data.token");

        Response conflict = linkGoogle(otherToken, googleToken("other-" + s + "@t.local", googleId));
        conflict.then()
                .statusCode(409)
                .body("success", equalTo(false))
                .body("code", equalTo("GOOGLE_ALREADY_IN_USE"));

        Response invalid = linkGoogle(otherToken, "invalid-token");
        invalid.then()
                .statusCode(401)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_TOKEN"));

        String unverifiedToken = TestGoogleTokenService.VALID_PREFIX + "nv-" + s + "@t.local;gsub-nv-" + s + ";false";
        Response unverified = linkGoogle(otherToken, unverifiedToken);
        unverified.then()
                .statusCode(401)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("apos logout, access token stateless segue valido (paridade Spring); refresh morre")
    void statelessAccessTokenStillLinksAfterLogout() {
        Response guest = createGuest();
        String token = guest.jsonPath().getString("data.token");
        String refreshToken = guest.jsonPath().getString("data.refreshToken");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .when().post("/user/auth/logout")
                .then()
                .statusCode(204);

        Response linked = linkEmail(token, "rev-" + suffix() + "@t.local", "pw-" + suffix());
        linked.then()
                .statusCode(200)
                .body("data.accountType", equalTo("EMAIL_PASSWORD"));

        given()
                .contentType("application/json")
                .body(Map.of("refreshToken", refreshToken))
                .when().post("/user/auth/refresh")
                .then()
                .statusCode(401);
    }

    @Test
    @DisplayName("dois links simultaneos para o mesmo convidado: exatamente um 200 e um 409")
    void concurrentLinkOnlyOneWins() throws Exception {
        Response guest = createGuest();
        String id = guest.jsonPath().getString("data.id");
        String token = guest.jsonPath().getString("data.token");

        String s = suffix();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return linkEmail(token, "race1-" + s + "@t.local", "pw-" + s).statusCode();
            });
            var second = executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return linkGoogle(token, googleToken("race2-" + s + "@t.local", "gsub-race-" + s)).statusCode();
            });

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int firstStatus = first.get(30, TimeUnit.SECONDS);
            int secondStatus = second.get(30, TimeUnit.SECONDS);

            int successes = (firstStatus == 200 ? 1 : 0) + (secondStatus == 200 ? 1 : 0);
            int conflicts = (firstStatus == 409 ? 1 : 0) + (secondStatus == 409 ? 1 : 0);
            assertEquals(1, successes, "first=" + firstStatus + " second=" + secondStatus);
            assertEquals(1, conflicts, "first=" + firstStatus + " second=" + secondStatus);
        } finally {
            executor.shutdownNow();
        }

        Response profile = getMyProfile(token);
        String accountType = profile.jsonPath().getString("data.user.accountType");
        assertTrue("EMAIL_PASSWORD".equals(accountType) || "GOOGLE".equals(accountType),
                "accountType=" + accountType);

        User stored = userRepository.find(UUID.fromString(id)).orElseThrow();
        assertTrue(!stored.isGuest());
    }
}
