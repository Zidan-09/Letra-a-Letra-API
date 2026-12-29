package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.features.game.application.input.GetPublicGamesInput;
import com.letraaletra.api.features.game.application.output.GetPublicGamesOutput;
import com.letraaletra.api.features.game.application.port.GameQueryService;
import com.letraaletra.api.features.game.domain.Game;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GetPublicGamesUseCaseTest {

    @Mock
    private GameQueryService gameQueryService;

    @InjectMocks
    private GetPublicGamesUseCase useCase;

    @Test
    void shouldReturnEmptyPageWhenNoPublicGamesExist() {
        GetPublicGamesInput input = new GetPublicGamesInput(0, 10, SortSpec.unsorted());

        PageResult<Game> page = new PageResult<>(List.of(), 0
        , 0, 10, SortSpec.unsorted());

        when(gameQueryService.getPublic(input))
                .thenReturn(page);

        GetPublicGamesOutput output = useCase.execute(input);

        assertNotNull(output);
        assertTrue(output.games().isEmpty());
        assertEquals(0, output.games().getTotalElements());

        verify(gameQueryService).getPublic(input);
    }

    @Test
    void shouldReturnPublicGames() {
        GetPublicGamesInput input = new GetPublicGamesInput(0, 10, SortSpec.unsorted());

        Game game1 = mock(Game.class);
        Game game2 = mock(Game.class);

        PageResult<Game> page = new PageResult<>(List.of(game1, game2), 2
        , 0, 10, SortSpec.unsorted());

        when(gameQueryService.getPublic(input))
                .thenReturn(page);

        GetPublicGamesOutput output = useCase.execute(input);

        assertEquals(2, output.games().getContent().size());
        assertTrue(output.games().getContent().contains(game1));
        assertTrue(output.games().getContent().contains(game2));
        assertEquals(2, output.games().getTotalElements());

        verify(gameQueryService).getPublic(input);
    }
}