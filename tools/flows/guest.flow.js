import { http } from "../core/http.js";
import { connect, send } from "../core/websocket.js";

function ensureStatus(response, expected, operation) {
    const expectedStatus = Array.isArray(expected)
        ? expected
        : [expected];

    if (!expectedStatus.includes(response.status)) {
        throw new Error(
            `${operation}: expected ${expectedStatus.join(" or ")}, received ${response.status} =-=-= ${JSON.stringify(response.body)}`
        );
    }
}

function ensureCode(response, expectedCode, operation) {
    if (response.body?.code !== expectedCode) {
        throw new Error(
            `${operation}: expected ${expectedCode}, received ${JSON.stringify(response.body)}`
        );
    }
}

export async function runFlow() {
    const stamp = Date.now();

    // Fluxo 1: Criar convidado e conferir perfil GUEST com email nulo
    let res = await http("POST", "/user/auth/guest");

    ensureStatus(res, 201, "Create guest");

    const guestId = res.body?.data?.id;
    let guestToken = res.body?.data?.token;
    let guestRefreshToken = res.body?.data?.refreshToken;

    if (!guestId || !guestToken || !guestRefreshToken) {
        throw new Error(
            `Create guest: missing id/token/refreshToken body=${JSON.stringify(res.body)}`
        );
    }

    res = await http("GET", "/user/me", undefined, guestToken);

    ensureStatus(res, 200, "Get guest profile");

    if (res.body.data.user.userId !== guestId) {
        throw new Error("Get guest profile: userId mismatch");
    }

    if (res.body.data.user.email !== null) {
        throw new Error(
            `Get guest profile: expected null email, received ${res.body.data.user.email}`
        );
    }

    if (res.body.data.user.accountType !== "GUEST") {
        throw new Error(
            `Get guest profile: expected GUEST, received ${res.body.data.user.accountType}`
        );
    }

    // Fluxo 2: Abrir WebSocket como convidado (autenticacao WS nao depende de credencial)
    const events = [];
    const guestUser = {
        nickname: res.body.data.user.nickname,
        token: guestToken
    };

    let ws = await connect(guestUser, events);

    // Mantem a conexao aberta ate o fim; guest nao usa filas de jogo aqui.
    send(ws, { type: "PING" });

    // Fluxo 3: Fechar/reabrir sessao somente com refresh (sem novo login)
    res = await http(
        "POST",
        "/user/auth/refresh",
        { refreshToken: guestRefreshToken }
    );

    ensureStatus(res, 200, "Refresh guest session");

    if (res.body?.data?.id !== guestId) {
        throw new Error("Refresh guest session: id mismatch");
    }

    if (!res.body?.data?.token || !res.body?.data?.refreshToken) {
        throw new Error("Refresh guest session: missing rotated tokens");
    }

    if (res.body.data.refreshToken === guestRefreshToken) {
        throw new Error("Refresh guest session: refresh token was not rotated");
    }

    guestToken = res.body.data.token;
    guestRefreshToken = res.body.data.refreshToken;

    res = await http("GET", "/user/me", undefined, guestToken);

    ensureStatus(res, 200, "Get guest profile after refresh");

    if (res.body.data.user.accountType !== "GUEST") {
        throw new Error(
            `Get guest profile after refresh: expected GUEST, received ${res.body.data.user.accountType}`
        );
    }

    const coinsBeforeLink = res.body.data.user.wallet.coins;

    // Fluxo 4: Vincular email+senha sem trocar de conta nem de sessao
    const guestEmail = `guest.${stamp}@email.com`;
    const guestPassword = "guestpass123";

    res = await http(
        "POST",
        "/user/link/email",
        {
            email: guestEmail,
            password: guestPassword
        },
        guestToken
    );

    ensureStatus(res, 200, "Link guest email");

    if (res.body?.data?.accountType !== "EMAIL_PASSWORD") {
        throw new Error(
            `Link guest email: expected EMAIL_PASSWORD, received ${JSON.stringify(res.body)}`
        );
    }

    if (res.body?.data?.email !== guestEmail) {
        throw new Error("Link guest email: email mismatch");
    }

    // Fluxo 5: Segunda vinculacao e negada (conta ja permanente)
    res = await http(
        "POST",
        "/user/link/email",
        {
            email: `guest2.${stamp}@email.com`,
            password: guestPassword
        },
        guestToken
    );

    ensureStatus(res, 409, "Link guest email twice");

    ensureCode(res, "ACCOUNT_NOT_GUEST", "Link guest email twice");

    // Fluxo 6: Perfil reflete a vinculacao e preserva a carteira, sem novo login
    res = await http("GET", "/user/me", undefined, guestToken);

    ensureStatus(res, 200, "Get linked profile");

    if (res.body.data.user.accountType !== "EMAIL_PASSWORD") {
        throw new Error(
            `Get linked profile: expected EMAIL_PASSWORD, received ${res.body.data.user.accountType}`
        );
    }

    if (res.body.data.user.email !== guestEmail) {
        throw new Error("Get linked profile: email mismatch");
    }

    if (res.body.data.user.wallet.coins !== coinsBeforeLink) {
        throw new Error(
            `Get linked profile: wallet changed, expected ${coinsBeforeLink}, received ${res.body.data.user.wallet.coins}`
        );
    }

    // Fluxo 7: Login email+senha cai na mesma conta convidada vinculada
    res = await http(
        "POST",
        "/user/auth",
        {
            email: guestEmail,
            password: guestPassword
        }
    );

    ensureStatus(res, 200, "Login with linked email");

    if (res.body?.data?.id !== guestId) {
        throw new Error(
            `Login with linked email: expected ${guestId}, received ${res.body?.data?.id}`
        );
    }

    // Fluxo 8: WebSocket original continua utilizavel apos a vinculacao
    if (ws.readyState !== ws.OPEN) {
        throw new Error("Guest WebSocket: connection closed during linking");
    }

    ws.close();
}
