import { waitForEvent } from "./waitForEvent.js";
import { send } from "./websocket.js";
import { sleep } from "./sleep.js";

// Timeout da preparação no servidor (Preparation.TIMEOUT_SECONDS = 30s).
export const PREPARATION_TIMEOUT_MS = 30000;

export function assert(condition, message) {
    if (!condition) {
        throw new Error(message);
    }
}

// Envia READY de um participante para a partida em preparação.
export function sendReady(ws, gameId) {
    send(ws, { type: "READY", gameId });
}

// Eventos acumulados no array (per-user ou shared) desde uma marca capturada
// com `mark(events)`. Útil para afirmar ausência de eventos.
export function mark(events) {
    return events.length;
}

export function eventsSince(events, sinceId) {
    return events.slice(sinceId);
}

export function countEvents(events, predicate) {
    return events.filter(predicate).length;
}

// Conta STARTs de uma partida específica no array de eventos.
export function countStarts(events, gameId) {
    return countEvents(events, e =>
        e.event === "START" &&
        (gameId == null || e.gameId === gameId || e.data?.gameId === gameId)
    );
}

// Aguarda o FOUNDED de um matchmaking/ranking e valida o payload da preparação.
export async function waitFounded(events, { eventName = "MATCHMAKING_GAME", timeoutMs } = {}) {
    const started = await waitForEvent(
        eventName,
        e => e.event === eventName && e.status === "FOUNDED",
        events,
        timeoutMs
    );

    const gameId = started.gameId ?? started.data?.gameId;
    assert(gameId, `${eventName}: gameId ausente em ${JSON.stringify(started)}`);

    assert(
        started.turnEndsAt === null || started.turnEndsAt === undefined,
        `${eventName}: turnEndsAt deveria ser null em PREPARING, veio ${started.turnEndsAt}`
    );

    assert(
        !!started.preparationDeadline,
        `${eventName}: preparationDeadline ausente em ${JSON.stringify(started)}`
    );

    const deadline = Date.parse(started.preparationDeadline);
    assert(
        Number.isFinite(deadline),
        `${eventName}: preparationDeadline inválido: ${started.preparationDeadline}`
    );

    const inMs = deadline - Date.now();
    assert(
        inMs > 0 && inMs <= PREPARATION_TIMEOUT_MS + 5000,
        `${eventName}: preparationDeadline fora da janela esperada (${inMs}ms)`
    );

    return { started, gameId };
}

export async function waitStarted(events, gameId, name = "START") {
    const started = await waitForEvent(
        name,
        e => e.event === "START" && e.gameId === gameId,
        events
    );

    assert(
        !!started.startAt && Number.isFinite(Date.parse(started.startAt)),
        `START: startAt inválido em ${JSON.stringify(started)}`
    );

    return started;
}

export async function waitPreparationExpired(events, gameId, name = "PREPARATION_EXPIRED") {
    const expired = await waitForEvent(
        name,
        e => e.event === "PREPARATION_EXPIRED" && e.gameId === gameId,
        events,
        PREPARATION_TIMEOUT_MS + 20000
    );

    assert(
        expired.reason === "TIMEOUT",
        `PREPARATION_EXPIRED: reason inesperado ${JSON.stringify(expired)}`
    );

    return expired;
}

export async function discardEventsAfter(events, event, settleMs = 500) {
    const idx = events.indexOf(event);
    if (idx !== -1) {
        events.splice(idx, 1);
    }
    await sleep(settleMs);
}
