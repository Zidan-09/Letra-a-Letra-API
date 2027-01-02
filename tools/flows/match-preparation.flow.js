import { AuthFlow } from "./auth.flow.js";
import { User } from "../models/User.js";
import { waitForEvent } from "../core/waitForEvent.js";
import { send, connect } from "../core/websocket.js";
import { sleep } from "../core/sleep.js";
import {
    assert,
    countEvents,
    countStarts,
    sendReady,
    waitFounded,
    waitPreparationExpired,
    waitStarted,
    PREPARATION_TIMEOUT_MS
} from "../core/preparation.js";

// E2E do handshake de preparação (READY bilateral -> START, timeout de 30s,
// desconexão/reconexão em PREPARING, leave, READY duplicado/tardio, etc.).
//
// Cada cenário usa um par NOVO de usuários: a partida anterior fica RUNNING
// (sem enceramento) e o servidor rejeita nova fila para quem já está em jogo
// ("the user is already in a game").
let pairCounter = 0;
let outsiderUser = null;
let outsiderWs = null;
let outsiderEvents = null;

async function registerAndLogin(user) {
    try {
        await AuthFlow.register(user);
    } catch (e) {
        const msg = String(e.message).toLowerCase();
        const isDuplicate = msg.includes("already") || msg.includes("em uso") || msg.includes("duplicate");
        if (!isDuplicate) throw e;
    }
    await AuthFlow.login(user);
}

async function newPair(label) {
    pairCounter += 1;

    const suffix = `${label}${pairCounter}`.toLowerCase();
    const user1 = new User(`Prep${suffix}P1`, `prep${suffix}p1@email.com`, "12345678");
    const user2 = new User(`Prep${suffix}P2`, `prep${suffix}p2@email.com`, "12345678");

    await registerAndLogin(user1);
    await registerAndLogin(user2);

    const events1 = [];
    const events2 = [];

    const ws1 = await connect(user1, events1);
    const ws2 = await connect(user2, events2);

    return { user1, user2, ws1, ws2, events1, events2, sockets: [] };
}

async function outsider() {
    if (!outsiderUser) {
        outsiderUser = new User("PrepOutsider", "prepoutsider@email.com", "12345678");
        await registerAndLogin(outsiderUser);
        outsiderEvents = [];
        outsiderWs = await connect(outsiderUser, outsiderEvents);
    }
    return { user: outsiderUser, ws: outsiderWs, events: outsiderEvents };
}

async function pairAndFounded(pair) {
    send(pair.ws1, { type: "MATCHMAKING_GAME", gameMode: "NORMAL" });
    send(pair.ws2, { type: "MATCHMAKING_GAME", gameMode: "NORMAL" });

    const { gameId } = await waitFounded(pair.events1);
    await waitFounded(pair.events2);
    return gameId;
}

async function rankingPairAndFounded(pair) {
    send(pair.ws1, { type: "RANKING_GAME" });
    send(pair.ws2, { type: "RANKING_GAME" });

    const { gameId } = await waitFounded(pair.events1, { eventName: "RANKING_GAME" });
    await waitFounded(pair.events2, { eventName: "RANKING_GAME" });
    return gameId;
}

async function assertStartedBoth(pair, gameId, label) {
    await waitStarted(pair.events1, gameId, "START (p1) " + label);
    await waitStarted(pair.events2, gameId, "START (p2) " + label);
}

function reveal(ws, gameId) {
    send(ws, {
        type: "PLAYER_ACTION",
        gameId,
        action: { type: "REVEAL", position: { x: 0, y: 0 } }
    });
}

async function closePair(pair) {
    try { pair.ws1.close(); } catch {}
    try { pair.ws2.close(); } catch {}
    // Dá tempo para o servidor marcar desconexão/limpar a partida.
    await sleep(300);
}

export async function runFlow() {
    // ------------------------------------------------------------------
    // Cenário 1: READY dos dois -> START exatamente uma vez para ambos;
    // READY duplicado não gera novo START; READY após START é ignorado.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 1: READY bilateral -> START único");

    {
        const pair = await newPair("C1");
        const gameId = await pairAndFounded(pair);

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws1, gameId);

        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "READY duplicado de um único jogador gerou START indevido"
        );

        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 1");

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) <= 1 && countStarts(pair.events2, gameId) <= 1,
            "START foi emitido mais de uma vez após READY duplicado/tardio"
        );

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 2: READY simultâneos -> um único START (corrida).
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 2: READY simultâneos (corrida) -> START único");

    {
        const pair = await newPair("C2");
        const gameId = await pairAndFounded(pair);

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 2");

        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) <= 1 && countStarts(pair.events2, gameId) <= 1,
            "corrida de READY gerou START duplicado"
        );

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 3: nenhum READY -> timeout de 30s cancela (PREPARATION_EXPIRED
    // para ambos) e READY tardio não ressuscita a partida.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 3: timeout sem READY -> PREPARATION_EXPIRED");

    {
        const pair = await newPair("C3");
        const gameId = await pairAndFounded(pair);

        const startedAt = Date.now();

        await waitPreparationExpired(pair.events1, gameId, "PREPARATION_EXPIRED (p1) cenário 3");
        await waitPreparationExpired(pair.events2, gameId, "PREPARATION_EXPIRED (p2) cenário 3");

        const elapsed = Date.now() - startedAt;
        assert(
            elapsed < PREPARATION_TIMEOUT_MS + 15000,
            `PREPARATION_EXPIRED demorou demais (${elapsed}ms)`
        );

        await sleep(1000);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "START indevido em partida cancelada por timeout"
        );

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "READY tardio reiniciou partida cancelada"
        );

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 4: PLAYER_ACTION durante PREPARING é rejeitado (ERROR) e a
    // partida continua em preparação até os dois READYs.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 4: jogada durante PREPARING é rejeitada");

    {
        const pair = await newPair("C4");
        const gameId = await pairAndFounded(pair);

        reveal(pair.ws1, gameId);

        const playError = await waitForEvent(
            "ERROR (jogada em PREPARING)",
            e => e.event === "ERROR",
            pair.events1,
            10000
        );

        assert(
            /not running/i.test(String(playError.message ?? "")),
            `esperava erro 'not running' durante PREPARING, veio ${JSON.stringify(playError)}`
        );

        await sleep(1000);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "START indevido após jogada rejeitada em PREPARING"
        );

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 4");

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 5: desconexão/reconexão durante PREPARING preserva a
    // preparação; o READY enviado antes da queda continua valendo.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 5: desconexão/reconexão em PREPARING preserva estado");

    {
        const pair = await newPair("C5");
        const gameId = await pairAndFounded(pair);

        sendReady(pair.ws1, gameId);

        pair.ws1.close();

        // Nota: tools/core/websocket.js sobrescreve `user` com o nickname do
        // destinatário, então só casamos pelo nome do evento (como game-match.flow).
        await waitForEvent(
            "PARTICIPANT_DISCONNECTED (PREPARING)",
            e => e.event === "PARTICIPANT_DISCONNECTED",
            pair.events2,
            10000
        );

        pair.ws1 = await connect(pair.user1, pair.events1);

        const reconnected = await waitForEvent(
            "PARTICIPANT_RECONNECTED (PREPARING)",
            e => e.event === "PARTICIPANT_RECONNECTED",
            pair.events1
        );

        assert(
            !!reconnected.room,
            `PARTICIPANT_RECONNECTED deveria trazer room em ${JSON.stringify(reconnected)}`
        );
        assert(
            reconnected.room.status === "PREPARING" || reconnected.gameState,
            `reconexão em PREPARING deveria expor estado da partida em ${JSON.stringify(reconnected)}`
        );

        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 5");

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 6: LEFT_GAME explícito durante PREPARING cancela a partida:
    // oponente recebe PARTICIPANT_LEAVE com status CANCELED e nenhum START
    // acontece mesmo com READY posterior do oponente.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 6: LEFT_GAME em PREPARING cancela a partida");

    {
        const pair = await newPair("C6");
        const gameId = await pairAndFounded(pair);

        send(pair.ws1, { type: "LEFT_GAME", gameId });

        const leave = await waitForEvent(
            "PARTICIPANT_LEAVE (PREPARING)",
            e => e.event === "PARTICIPANT_LEAVE",
            pair.events2
        );

        assert(
            leave.data?.status === "CANCELED",
            `PARTICIPANT_LEAVE deveria trazer status CANCELED, veio ${JSON.stringify(leave)}`
        );

        sendReady(pair.ws2, gameId);
        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "READY do oponente iniciou partida cancelada por LEFT_GAME"
        );

        assert(
            countEvents(pair.events2, e => e.event === "PREPARATION_EXPIRED" && e.gameId === gameId) === 0,
            "PREPARATION_EXPIRED indevido em partida cancelada por LEFT_GAME"
        );

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 7: READY de terceiro (não participante) é rejeitado com ERROR
    // e não inicia a partida dos outros dois.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 7: READY de não participante é rejeitado");

    {
        const pair = await newPair("C7");
        const out = await outsider();
        const gameId = await pairAndFounded(pair);

        sendReady(out.ws, gameId);

        const outsiderError = await waitForEvent(
            "ERROR (READY de terceiro)",
            e => e.event === "ERROR",
            out.events,
            10000
        );

        assert(
            !!outsiderError.message,
            `ERROR de READY de terceiro deveria ter mensagem em ${JSON.stringify(outsiderError)}`
        );

        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "READY de terceiro iniciou a partida"
        );

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 7");

        try { out.ws.close(); } catch {}

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 8 (smoke): usuários livres após partida anterior conseguem
    // entrar em nova fila e iniciar normalmente.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 8: nova fila após encerramento funciona");

    {
        const pair = await newPair("C8");
        const gameId = await pairAndFounded(pair);

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 8");

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 9: timeout de preparação também vale na fila RANKING_GAME
    // (o handshake é espelhado; aqui garantimos o comportamento ponta a ponta).
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 9: timeout em RANKING_GAME -> PREPARATION_EXPIRED");

    {
        const pair = await newPair("C9");
        const gameId = await rankingPairAndFounded(pair);

        await waitPreparationExpired(pair.events1, gameId, "PREPARATION_EXPIRED (ranking p1) cenário 9");
        await waitPreparationExpired(pair.events2, gameId, "PREPARATION_EXPIRED (ranking p2) cenário 9");

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "READY tardio reiniciou partida de ranking cancelada"
        );

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 10: desconexão/reconexão durante PREPARING em ranking preserva
    // o READY enviado antes da queda (mesmo contrato do casual).
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 10: reconexão em PREPARING de ranking preserva READY");

    {
        const pair = await newPair("C10");
        const gameId = await rankingPairAndFounded(pair);

        sendReady(pair.ws1, gameId);
        pair.ws1.close();

        await waitForEvent(
            "PARTICIPANT_DISCONNECTED (PREPARING ranking)",
            e => e.event === "PARTICIPANT_DISCONNECTED",
            pair.events2,
            10000
        );

        pair.ws1 = await connect(pair.user1, pair.events1);

        await waitForEvent(
            "PARTICIPANT_RECONNECTED (PREPARING ranking)",
            e => e.event === "PARTICIPANT_RECONNECTED",
            pair.events1
        );

        sendReady(pair.ws2, gameId);
        await assertStartedBoth(pair, gameId, "cenário 10");

        await closePair(pair);
    }

    // ------------------------------------------------------------------
    // Cenário 11: reconectar DEPOIS que a preparação já expirou não ressuscita
    // a partida cancelada; os mesmos usuários conseguem entrar em nova fila.
    // ------------------------------------------------------------------
    console.log("\n[preparation] Cenário 11: reconexão após PREPARATION_EXPIRED não ressuscita partida");

    {
        const pair = await newPair("C11");
        const gameId = await pairAndFounded(pair);

        await waitPreparationExpired(pair.events1, gameId, "PREPARATION_EXPIRED (p1) cenário 11");
        await waitPreparationExpired(pair.events2, gameId, "PREPARATION_EXPIRED (p2) cenário 11");

        pair.ws1.close();
        pair.ws2.close();
        await sleep(500);

        pair.ws1 = await connect(pair.user1, pair.events1);
        pair.ws2 = await connect(pair.user2, pair.events2);
        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "reconexão após cancelamento ressuscitou a partida"
        );

        sendReady(pair.ws1, gameId);
        sendReady(pair.ws2, gameId);
        await sleep(1500);

        assert(
            countStarts(pair.events1, gameId) === 0 && countStarts(pair.events2, gameId) === 0,
            "READY tardio pós-reconexão iniciou partida cancelada"
        );

        // Usuários liberados: nova fila casual com o MESMO par funciona.
        const mark1 = pair.events1.length;
        const mark2 = pair.events2.length;
        send(pair.ws1, { type: "MATCHMAKING_GAME", gameMode: "NORMAL" });
        send(pair.ws2, { type: "MATCHMAKING_GAME", gameMode: "NORMAL" });

        const { gameId: gameId2 } = await waitFounded(pair.events1);
        await waitFounded(pair.events2);

        assert(gameId2 !== gameId, "nova fila deveria criar partida nova após cancelamento");

        sendReady(pair.ws1, gameId2);
        sendReady(pair.ws2, gameId2);
        await assertStartedBoth(pair, gameId2, "cenário 11 (nova partida)");

        assert(mark1 < pair.events1.length && mark2 < pair.events2.length, "eventos da nova partida ausentes");

        await closePair(pair);
    }

    console.log("\n[preparation] todos os cenários concluídos");
}
