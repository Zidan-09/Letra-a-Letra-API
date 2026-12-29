package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.features.game.application.input.FindActiveGameByRoomNameInput;
import com.letraaletra.api.features.game.application.output.FindActiveGameByRoomNameOutput;
import com.letraaletra.api.features.game.application.port.GameQueryService;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import org.springframework.data.domain.PageRequest;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FindActiveGameByRoomNameUseCaseTest {

    @Mock
    private GameQueryService gameQueryService;

    @InjectMocks
    private FindActiveGameByRoomNameUseCase useCase;

    private AuthenticatedUser principal;

    @BeforeEach
    void setUp() {
        principal = new AuthenticatedUser(UUID.randomUUID(), "Jogador Teste", false, false);
    }

    @Test
    void shouldDelegateToQueryServiceAndReturnPage() {
        FindActiveGameByRoomNameInput input =
                new FindActiveGameByRoomNameInput(principal, "sala", 0, 10, SortSpec.unsorted());

        Game game = mock(Game.class);
        PageResult<Game> page = new PageResult<>(List.of(game), 1, 0, 10, SortSpec.unsorted());

        when(gameQueryService.searchActiveByRoomName(input)).thenReturn(page);

        FindActiveGameByRoomNameOutput output = useCase.execute(input);

        assertNotNull(output);
        assertEquals(1, output.games().getTotalElements());
        assertTrue(output.games().getContent().contains(game));
        verify(gameQueryService).searchActiveByRoomName(input);
    }

    @Test
    void shouldReturnEmptyPageWhenNoRoomMatches() {
        FindActiveGameByRoomNameInput input =
                new FindActiveGameByRoomNameInput(principal, "inexistente", 0, 10, SortSpec.unsorted());

        PageResult<Game> page = new PageResult<>(List.of(), 0, 0, 10, SortSpec.unsorted());

        when(gameQueryService.searchActiveByRoomName(input)).thenReturn(page);

        FindActiveGameByRoomNameOutput output = useCase.execute(input);

        assertNotNull(output);
        assertTrue(output.games().isEmpty());
        verify(gameQueryService).searchActiveByRoomName(input);
    }
}
