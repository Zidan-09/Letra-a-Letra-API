package com.letraaletra.api.shared.infrastructure.websocket;

public interface WsCommandFailureAuditor {
    void recordCommandFailure(WsSessionContext session, String gameId, Throwable rootCause);
}
