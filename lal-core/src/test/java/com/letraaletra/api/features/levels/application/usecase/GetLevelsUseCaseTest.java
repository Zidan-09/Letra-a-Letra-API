package com.letraaletra.api.features.levels.application.usecase;

import com.letraaletra.api.features.levels.application.input.GetLevelsInput;
import com.letraaletra.api.features.levels.application.output.GetLevelsOutput;
import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GetLevelsUseCaseTest {

    @Mock
    private LevelRepository levelRepository;

    @InjectMocks
    private GetLevelsUseCase useCase;

    private GetLevelsInput mockInput;
    private LevelsPage mockPage;
    private Level mockLevel1;
    private Level mockLevel2;

    @BeforeEach
    void setUp() {
        mockInput = mock(GetLevelsInput.class);
        mockPage = new LevelsPage(mockInput.page(), mockInput.size(), mockInput.sort());
        mockLevel1 = mock(Level.class);
        mockLevel2 = mock(Level.class);
    }

    @Test
    @DisplayName("Should successfully return GetLevelsOutput containing a populated list of levels when repository finds records")
    void shouldReturnPopulatedLevelsOutputSuccessfully() {
        PageResult<Level> expectedLevels = new PageResult<>(List.of(mockLevel1, mockLevel2), 2, 0, 2, SortSpec.unsorted());
        when(levelRepository.get(mockPage)).thenReturn(expectedLevels);

        GetLevelsOutput output = useCase.execute(mockInput);

        assertNotNull(output);
        assertEquals(expectedLevels, output.levels());
        assertEquals(2, output.levels().getTotalElements());
        verify(levelRepository, times(1)).get(mockPage);
    }

    @Test
    @DisplayName("Should successfully return GetLevelsOutput containing an empty list when no levels match the input criteria")
    void shouldReturnEmptyLevelsOutputSuccessfully() {
        PageResult<Level> expectedPage = PageResult.of(List.of(), 0, 0, 20);

        when(levelRepository.get(mockPage)).thenReturn(expectedPage);

        GetLevelsOutput output = useCase.execute(mockInput);

        assertNotNull(output);
        assertTrue(output.levels().isEmpty());
        verify(levelRepository, times(1)).get(mockPage);
    }

    @Test
    @DisplayName("Should propagate any runtime exception thrown by the repository layer execution context")
    void shouldPropagateRepositoryExceptions() {
        when(levelRepository.get(mockPage)).thenThrow(new RuntimeException("Database timeout or connection lost"));

        assertThrows(RuntimeException.class, () -> useCase.execute(mockInput));
    }
}