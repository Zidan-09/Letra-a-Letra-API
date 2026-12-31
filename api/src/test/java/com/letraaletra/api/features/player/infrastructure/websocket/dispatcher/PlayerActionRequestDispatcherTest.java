package com.letraaletra.api.features.player.infrastructure.websocket.dispatcher;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.PositionRequest;
import com.letraaletra.api.features.player.domain.HandlerResult;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.UnblockActionRequest;
import com.letraaletra.api.features.player.infrastructure.websocket.handlers.action.InGameActionHandler;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.AuditService;
import com.letraaletra.api.shared.infrastructure.audit.MdcOperationContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.event.Level;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PlayerActionRequestDispatcher - log de falha")
class PlayerActionRequestDispatcherTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private BusinessAuditRecorder auditRecorder;

    @Mock
    private WebSocketSession session;

    private final MdcOperationContext operationContext = new MdcOperationContext();

    @BeforeEach
    void setUp() {
        lenient().when(session.getAttributes())
                .thenReturn(Map.of("userId", UUID.randomUUID().toString()));
        lenient().when(userRepository.find(any(UUID.class)))
                .thenReturn(java.util.Optional.empty());
    }

    private PlayerActionRequestDispatcher dispatcher(RuntimeException failure) {
        InGameActionHandler<UnblockActionRequest> handler = new InGameActionHandler<>() {
            @Override
            public HandlerResult handle(UnblockActionRequest request, WebSocketSession s, String gameId) {
                throw failure;
            }

            @Override
            public Class<UnblockActionRequest> getType() {
                return UnblockActionRequest.class;
            }
        };

        return new PlayerActionRequestDispatcher(
                List.of(handler), userRepository, auditService, auditRecorder, operationContext);
    }

    private UnblockActionRequest unblockRequest() {
        return new UnblockActionRequest("power-1", new PositionRequest(0, 0));
    }

    @Test
    @DisplayName("exceção sem mensagem loga o nome simples da classe em vez de null")
    void nullMessageExceptionLogsSimpleClassName() {
        PlayerActionRequestDispatcher dispatcher = dispatcher(new UnsupportedOperationException());

        assertThrows(UnsupportedOperationException.class,
                () -> dispatcher.dispatch("game-1", unblockRequest(), session));

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(auditService).game(eq("game-1"), eq(null), eq(Level.WARN), any(String.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals("UnsupportedOperationException", args[args.length - 1],
                "Último argumento do log de falha deve ser o nome simples da exceção");
    }

    @Test
    @DisplayName("exceção com mensagem mantém a mensagem no log")
    void exceptionWithMessageKeepsMessage() {
        PlayerActionRequestDispatcher dispatcher = dispatcher(new IllegalStateException("it is not your turn"));

        assertThrows(IllegalStateException.class,
                () -> dispatcher.dispatch("game-1", unblockRequest(), session));

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(auditService).game(eq("game-1"), eq(null), eq(Level.WARN), any(String.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals("it is not your turn", args[args.length - 1]);
    }
}
